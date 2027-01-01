/*
 * pc-procd: the process table for Task Manager (PcTaskManager). Android keeps apps away from other processes' /proc
 * files (SELinux, and MLS between users), so Task Manager asks this service instead: it reads
 * /proc/<pid>/{stat,statm,status,cmdline} of every process and sends them back. It reads nothing else, writes nothing
 * in /proc and signals nobody; ending an app stays with Task Manager (ActivityManager.forceStopPackage).
 *
 *   pc-procd                                serve on init's socket (/dev/socket/pc_procd)
 *   pc-procd --socket PATH [--trust-self]   serve on PATH (host trials); --trust-self also serves the daemon's own uid
 *
 * Only Task Manager, in any user, is served: the caller's uid (SO_PEERCRED) must have Task Manager's app id
 * (/data/system/packages.list). One request per connection, one child per client:
 *
 *   request  "LIST\n"
 *   reply    for every process "pid <pid>\n", then for each of its files that could be read "<name> <length>\n" and
 *            <length> bytes of the file; "end\n" after the last process. Of cmdline only argv[0] is sent.
 *            "ERR refused\n", "ERR request\n" or "ERR proc\n" instead when the caller, the request or /proc fails.
 */
#define _GNU_SOURCE
#include <ctype.h>
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/time.h>
#include <sys/types.h>
#include <sys/un.h>
#include <unistd.h>

#define SOCKET_NAME "pc_procd"
#define ANDROID_SOCKET_ENV "ANDROID_SOCKET_" SOCKET_NAME
#define PACKAGES_LIST "/data/system/packages.list"
#define TASK_MANAGER_PACKAGE "org.lineageos.pctaskmanager"
#define AID_USER_OFFSET 100000u
#define PROC_DIR "/proc"
/* status is about 1.5 KiB, stat and statm far less. */
#define FILE_CAP 16384
#define REQUEST_CAP 64
#define CLIENT_TIMEOUT_S 5
#define OUT_BUFFER 65536

struct env {
	int trust_self; /* host trials */
};

/* What of a file is sent: its first len bytes, cut by keep. */
struct process_file {
	const char *name;
	size_t (*keep)(const char *data, size_t len);
};

static size_t keep_all(const char *data, size_t len)
{
	(void)data;
	return len;
}

/* argv[0] only: the name Task Manager shows. The arguments can carry what is nobody else's business. */
static size_t keep_argv0(const char *data, size_t len)
{
	return strnlen(data, len);
}

static const struct process_file PROCESS_FILES[] = {
	{ "stat", keep_all },
	{ "statm", keep_all },
	{ "status", keep_all },
	{ "cmdline", keep_argv0 },
};

/* ---- who may ask ---------------------------------------------------------------------- */

static unsigned find_task_manager_app_id(void)
{
	FILE *f = fopen(PACKAGES_LIST, "re");
	char line[1024];
	unsigned app_id = 0;
	size_t n = strlen(TASK_MANAGER_PACKAGE);
	while (f && !app_id && fgets(line, sizeof line, f))
		if (!strncmp(line, TASK_MANAGER_PACKAGE, n) && line[n] == ' ')
			app_id = (unsigned)strtoul(line + n + 1, NULL, 10);
	if (f)
		fclose(f);
	return app_id;
}

/* Task Manager of any user (HSUM: user 10's copy has another uid than user 0's), and the host trial's own uid. */
static int is_trusted(unsigned uid, const struct env *env)
{
	if (env->trust_self && uid == (unsigned)getuid())
		return 1;
	unsigned app_id = find_task_manager_app_id();
	return app_id && uid % AID_USER_OFFSET == app_id % AID_USER_OFFSET;
}

/* ---- the process table ---------------------------------------------------------------- */

/* The file's first cap bytes, or -1 when it cannot be read (the process ended). */
static ssize_t read_file(const char *path, char *data, size_t cap)
{
	int fd = open(path, O_RDONLY | O_CLOEXEC);
	if (fd < 0)
		return -1;
	size_t len = 0;
	ssize_t n = 1;
	while (len < cap && (n = read(fd, data + len, cap - len)) > 0)
		len += (size_t)n;
	close(fd);
	return n < 0 ? -1 : (ssize_t)len;
}

static void send_file(FILE *out, int pid, const struct process_file *file)
{
	char path[64];
	char data[FILE_CAP];
	snprintf(path, sizeof path, PROC_DIR "/%d/%s", pid, file->name);
	ssize_t len = read_file(path, data, sizeof data);
	if (len < 0)
		return;
	size_t kept = file->keep(data, (size_t)len);
	fprintf(out, "%s %zu\n", file->name, kept);
	fwrite(data, 1, kept, out);
}

/* A /proc entry's pid, or 0 for the entries that are no process (self, meminfo...). */
static int parse_pid(const char *name)
{
	char *end;
	long pid = strtol(name, &end, 10);
	return isdigit((unsigned char)name[0]) && !*end && pid > 0 && pid <= INT_MAX ? (int)pid : 0;
}

static void send_process(FILE *out, int pid)
{
	if (!pid)
		return;
	fprintf(out, "pid %d\n", pid);
	for (size_t i = 0; i < sizeof PROCESS_FILES / sizeof *PROCESS_FILES; i++)
		send_file(out, pid, &PROCESS_FILES[i]);
}

static void send_table(FILE *out)
{
	DIR *dir = opendir(PROC_DIR);
	if (!dir) {
		fputs("ERR proc\n", out);
		return;
	}
	struct dirent *entry;
	while (!ferror(out) && (entry = readdir(dir)))
		send_process(out, parse_pid(entry->d_name));
	closedir(dir);
	fputs("end\n", out);
}

/* ---- one client ----------------------------------------------------------------------- */

/* The request line without its newline, or -1 (too long, cut short, timed out). */
static int read_request(int fd, char *out, size_t cap)
{
	for (size_t len = 0; len + 1 < cap; len++) {
		if (read(fd, out + len, 1) != 1)
			return -1;
		if (out[len] == '\n') {
			out[len] = 0;
			return 0;
		}
	}
	return -1;
}

static void answer(FILE *out, int client, unsigned uid, const struct env *env)
{
	char request[REQUEST_CAP];
	if (!is_trusted(uid, env)) {
		fputs("ERR refused\n", out);
		return;
	}
	if (read_request(client, request, sizeof request) || strcmp(request, "LIST")) {
		fputs("ERR request\n", out);
		return;
	}
	send_table(out);
}

static void serve_client(int client, unsigned uid, const struct env *env)
{
	/* A client that stops reading or never asks does not keep its child forever. */
	struct timeval timeout = { .tv_sec = CLIENT_TIMEOUT_S };
	setsockopt(client, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof timeout);
	setsockopt(client, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof timeout);
	FILE *out = fdopen(client, "w");
	if (!out)
		return;
	setvbuf(out, NULL, _IOFBF, OUT_BUFFER);
	answer(out, client, uid, env);
	fclose(out);
}

/* ---- the socket ----------------------------------------------------------------------- */

static int listen_on(const char *path)
{
	const char *inherited = getenv(ANDROID_SOCKET_ENV);
	/* init only binds a service's socket: listen() is the daemon's. */
	if (inherited && !path)
		return listen(atoi(inherited), 8) ? -1 : atoi(inherited);
	struct sockaddr_un addr = { .sun_family = AF_UNIX };
	int fd = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
	if (fd < 0 || !path || strlen(path) >= sizeof addr.sun_path)
		return -1;
	strcpy(addr.sun_path, path);
	unlink(path);
	if (bind(fd, (struct sockaddr *)&addr, sizeof addr) || listen(fd, 8))
		return -1;
	return fd;
}

static void serve_next(int server, const struct env *env)
{
	int client = accept4(server, NULL, NULL, SOCK_CLOEXEC);
	if (client < 0) {
		/* A socket that keeps failing waits instead of spinning. */
		if (errno != EINTR && errno != ECONNABORTED)
			sleep(1);
		return;
	}
	struct ucred cred = { 0 };
	socklen_t len = sizeof cred;
	pid_t pid = getsockopt(client, SOL_SOCKET, SO_PEERCRED, &cred, &len) ? -1 : fork();
	if (pid == 0) {
		close(server);
		serve_client(client, (unsigned)cred.uid, env);
		_exit(0);
	}
	close(client);
}

int main(int argc, char **argv)
{
	struct env env = { 0 };
	const char *socket_path = NULL;
	for (int i = 1; i < argc; i++) {
		if (!strcmp(argv[i], "--socket") && i + 1 < argc)
			socket_path = argv[++i];
		else if (!strcmp(argv[i], "--trust-self"))
			env.trust_self = 1;
	}
	/* Children need no wait; a client that goes away mid-reply must not kill its child with SIGPIPE. */
	signal(SIGCHLD, SIG_IGN);
	signal(SIGPIPE, SIG_IGN);
	int server = listen_on(socket_path);
	if (server < 0) {
		perror("pc-procd: socket");
		return 1;
	}
	for (;;)
		serve_next(server, &env);
}
