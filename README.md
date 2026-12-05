# PcTaskManager

Task manager for LineageOS for PCs: what is running, how much CPU and memory it uses, and a way to end an
app. It follows the layout of the task manager on ChromeOS-style Android desktops, written from scratch in
Kotlin and Jetpack Compose (Material 3, wallpaper colors).

## What it shows

The window follows the system's wallpaper colors, light or dark. On top, the processor model and four
summary cards: CPU usage (with a small trend line), memory and swap used of the total (with bars) and the
number of tasks. Below them, in rounded cards:

- **CPU & memory**: a chart of the last 60 samples (user and system CPU as smooth filled curves over a grid
  with percent and time labels, refreshed every 2 seconds) beside the memory card (used of total, a stacked
  bar of used, buffers, cached and free, and the same for swap). They stack on a narrow window.
- **Wakelocks**: what keeps the PC awake right now, under the CPU & memory panel: the framework's
  partial wakelocks (name, owner app or uid, time held) and the kernel's active wakeup sources. Refreshed
  every 2 seconds. Empty when nothing holds the system awake.
- **Processes**: one row per app with all its processes added up (`package` and `package:suffix`), and one
  row per process that belongs to no app (native daemons). Columns: CPU usage (share of the whole machine
  since the last sample), memory (resident set) and CPU time. Every header sorts; clicking it again flips
  the direction. Numbers follow the user's language ("3,14 %" in Portuguese, "3.14 %" in
  English).
  Each row has the app's icon (or the first letter of its name) and a small bar under the CPU share; the
  column titles stay on top while the list scrolls.
- **App page**: the app's icon and name, summary cards with its totals (CPU usage, memory, CPU time,
  processes), each of its processes as `name (pid)`, and **End task**
  (`ActivityManager.forceStopPackage`, like Settings' "Force stop"). Native processes and the packages the
  system needs running (`android`, SystemUI, Phone, the task manager itself) cannot be ended.
- A **Settings > Apps** tile ("Task Manager").

## Where the numbers come from

`/proc/stat` (machine CPU), `/proc/meminfo`, `/proc/cpuinfo` and, per process, `/proc/<pid>/stat`
(utime + stime), `status` (Uid, VmRSS) and `cmdline` (app processes are named in argv[0]).

Android mounts `/proc` with `hidepid=2,gid=readproc`, so an app only sees its own processes. The app
declares the signature permission `org.lineageos.pctaskmanager.permission.READ_PROCESSES`, and
`etc/pctaskmanager-readproc.xml` (system_ext `etc/permissions`) maps it to the `readproc` group, so its
process starts with that group.

The wakelocks come from `dumpsys power` (the app dumps the `power` service itself with the privileged
`android.permission.DUMP`, listed in `etc/privapp-permissions-pctaskmanager.xml`) and from
`/sys/kernel/debug/wakeup_sources` (or `/d/wakeup_sources`); the kernel part stays empty where debugfs is
not readable by the app.

## Code

- `core/`: plain Kotlin, no Android. `ProcessReader` (reads a `ProcSource`), `CpuTimes`/`CpuUsage`,
  `MemInfo`/`MemoryBar`, `CpuModel`, `TaskManagerEngine` (samples to screen state, app grouping, per
  process CPU share, history), `SortOrder`, `EndTaskPolicy`, `ChartScale`, `Formats` (number formats
  for a locale; the UI passes the current configuration's, `ui/UserFormats.kt`).
- `core/` also has `WakelockParser` (the power dump and the wakeup_sources table).
- `src/`: `WakelockReader`, `TaskManagerViewModel` (samples while the screen is visible), `ProcFileSource`,
  `PackageAppCatalog` (labels and icons), `AppEnder`, and the Compose UI in `ui/`.

## Tests

```sh
core/run_tests.sh                        # JUnit tests of core/, with external/kotlinc and JUnit from prebuilts
python3 -m unittest discover -s tests    # UI strings: both languages, same placeholders, no em dash
tools/typecheck.sh                       # compiles core + Compose UI against the prebuilts (needs a previous build's out/)
```

In Soong: `PcTaskManagerCoreTests` (`java_test_host`, `atest`-able).

## Build integration

- local manifest: `<project path="packages/apps/PcTaskManager" name="android_packages_apps_PcTaskManager" remote="pc" revision="lineage-24.0" />`
- `device.mk`: `PRODUCT_PACKAGES += PcTaskManager` (pulls `privapp-permissions-pctaskmanager.xml` and
  `pctaskmanager-readproc.xml` through `required`)

## Not done yet

- Not built or run on a device yet: only the host tests and the Compose typecheck have run.
- SELinux: the device is permissive. Enforcing needs read access from `platform_app` (or a dedicated
  domain) to `/proc/<pid>` of other domains; the rules are not written.
- Network and disk columns, and GPU usage, are not shown.
- Processes of other users (work profile) are grouped like any other process; there is no per user split.
- Search and multiple selection in the table.

## Screenshots

Taken in QEMU/KVM at 1920x1080 from the live ISO.

![Task Manager in a desktop window.](docs/screenshots/10-task-manager.png)

Task Manager in a desktop window.

## License

Apache License 2.0, see [LICENSE](LICENSE). Copyright 2026 Mateus Seiboth. Third-party code keeps its own
license (see Credits).

## Credits

- [LineageOS](https://lineageos.org) ([GitHub](https://github.com/LineageOS)): the base system and build this is part of.
- [Android Open Source Project](https://source.android.com): the platform, its APIs and build system.

Thanks to everyone behind these projects. Files taken from them keep their original licenses and copyright notices.
