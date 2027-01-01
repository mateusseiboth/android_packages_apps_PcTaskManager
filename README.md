# PcTaskManager

Task manager for LineageOS for PCs: what is running, how much CPU and memory it uses, and a way to end an
app. It follows the layout of the task manager on ChromeOS-style Android desktops, written from scratch in
Kotlin and Jetpack Compose (Material 3, wallpaper colors).

## What it shows

The window follows the system's wallpaper colors, light or dark. A sidebar (a rail on a narrow window) holds
seven pages, like a desktop task manager. Ctrl+1 to Ctrl+7 jump to a page, Ctrl+Tab and Ctrl+Shift+Tab
move to the next and previous one.

- **Processes**: summary cards (CPU with a trend line, memory, swap, tasks), then one row per app with all
  its processes added up (`package` and `package:suffix`), split in "Apps" and "Background processes"
  (native daemons with no package). Columns: CPU, memory, disk (read plus write per second, from
  `/proc/<pid>/io`), network (per app uid, from `TrafficStats`) and CPU time. Every header sorts. A click on an
  app opens its page: totals, each process as `name (pid)` and **End task**
  (`ActivityManager.forceStopPackage`). Native processes and the packages the system needs running cannot be
  ended. A dash in disk or network means the system does not give that number for the row.
- **Performance**: a list of CPU, memory, each disk, each network interface and each GPU (every DRM card with a
  vendor id, in card order, shown as GPU 0, GPU 1... with its name under it), each with a live mini graph; the
  selected one opens a large graph and its details. CPU: user and system curves, speed, highest speed, cores,
  logical processors, processes, threads, uptime. Memory: the used, buffers, cached and free breakdown and swap.
  Disk: active time and the read and write rates. Network: receive and send rates. GPU: load, temperature, dedicated
  memory (VRAM), shared memory (GTT, the system memory the GPU maps, where an integrated GPU keeps most of its data)
  and driver, each where the driver reports it.
- **App history**: CPU time of each app since the window opened (kept after the app closes) and the network
  data of its uid since the PC started.
- **Startup apps**: the apps with a receiver for the boot broadcast, with a switch that disables or enables
  those receivers (`CHANGE_COMPONENT_ENABLED_STATE`). The task manager itself and the packages the system needs
  have the switch off.
- **Users**: one card per user (the headless system user 0 and the person's own, for example 10), with its
  apps, processes, CPU and memory.
- **Details**: the raw process list (name, PID, state, user as `u10_a45`, CPU, memory, threads), sortable.
- **Services**: the running services (from the activity manager's dump) with PID, foreground or background and
  how long they have run, then **Wakelocks**: what keeps the PC awake right now, the framework's partial
  wakelocks (name, owner app or uid, time held) and the kernel's active wakeup sources.
- A **Settings > Apps** tile ("Task Manager").
- **Desktop widgets** (long press on the desktop, **Widgets**, then **Task Manager**): CPU, memory, disk and network,
  each with its value and a bar graph of the last 24 readings (twelve minutes); battery (charge, charging or time
  left, health); temperatures (processor, graphics, disk, system, Wi-Fi and battery, the hottest in the header). They
  are resizable: from about 100 dp high they show the graph or the list, below that only the value and one line. They
  take the wallpaper colors and follow the light or dark theme at once. A click opens the task manager (the battery
  widget opens the battery settings). Nothing changes until a widget is placed on the desktop.

## Where the numbers come from

`/proc/stat` (machine CPU), `/proc/meminfo`, `/proc/cpuinfo` and, per process, `/proc/<pid>/stat`
(utime + stime), `status` (Uid, VmRSS) and `cmdline` (app processes are named in argv[0]).

### The process table service (pc-procd)

An app cannot read other processes' `/proc/<pid>`: Android mounts `/proc` with `hidepid=2,gid=readproc`, SELinux keeps
every app domain away from other domains' `/proc` files, and MLS keeps an app of one user from the processes of
another. So the per process files come from `pc-procd` (`daemon/`), a small native service in `/system_ext/bin`:

- init starts it when the boot completes (`daemon/pc-procd.rc`) and restarts it if it stops. It runs as `nobody` with
  the groups `readproc` (every pid in `/proc`) and `package_info`, with no capabilities, in its own SELinux domain
  `pc_procd` (`daemon/sepolicy/private/pc_procd.te`, an MLS trusted subject so it reads every user's processes).
- It listens on `/dev/socket/pc_procd` and serves only this app, in any user: the caller's uid (`SO_PEERCRED`) must
  have Task Manager's app id from `/data/system/packages.list`. SELinux lets only `pc_taskmanager_app` connect.
- One request per connection. The app sends `LIST\n`; the reply is, for every process, `pid <pid>\n`, then for each of
  `stat`, `statm`, `status` and `cmdline` that could be read, `<name> <length>\n` and that many bytes, and `end\n`
  last (`ERR refused`, `ERR request` or `ERR proc` instead on an error). Of `cmdline` only argv[0] is sent.
- It reads nothing else and writes nothing in `/proc`. Ending an app stays in the app (`forceStopPackage`).

The app reads the table with `ProcDaemon` (`src/`) and `ProcSnapshot`/`SnapshotProcSource` (`core/`): the processes
come from the table, the totals and sysfs from the files as before. While the service does not answer the process list
is empty. `/proc/<pid>/io` is not served (owner only, it needs CAP_SYS_PTRACE), so the disk column shows a dash for
every process.

Disk and network use `/proc/diskstats` (whole disks only) and `/proc/net/dev` (without loopback), the clock
speed `/proc/cpuinfo`, uptime `/proc/uptime` and the GPU `/sys/class/drm/card*/device` (`gpu_busy_percent`, `mem_info_vram_*`, `mem_info_gtt_*`, `uevent`,
`hwmon/hwmon*/temp1_input`). The GPU load is chosen per driver (`GpuLoadStrategy`): amdgpu `gpu_busy_percent`; i915
`gt/gt0/rc6_residency_ms` and xe `device/tile0/gt0/gtidle/idle_residency_ms`, idle time counters, so the load is
100% minus the idle share between two samples (no privilege needed). The per engine DRM `fdinfo` of other
processes is not read: those files are owner-only and need CAP_SYS_PTRACE.
The services come from the activity manager's `services` dump, read like the power dump below.

The wakelocks come from `dumpsys power` (the app dumps the `power` service itself with the privileged
`android.permission.DUMP`, listed in `etc/privapp-permissions-pctaskmanager.xml`) and from
`/sys/kernel/debug/wakeup_sources` (or `/d/wakeup_sources`); the kernel part stays empty where debugfs is
not readable by the app.

### Widgets

All widgets on the desktop are redrawn together from one reading (`SystemWidgetUpdater`), every 30 seconds while the
screen is on (`WidgetTicker`, an inexact alarm that does not wake the PC). With the screen off nothing is read: the
alarm only comes back every 5 minutes to check, and a running process redraws as soon as the screen turns on. With no
widget left the alarm is cancelled. CPU, memory, disk and network come from the same `/proc` files as above
(`WidgetMonitor`, without the per process reading); disk free space from `StatFs` on `/data`. The battery comes from
the battery broadcast and `BatteryManager` (charge counter, current, `computeChargeTimeRemaining`, state of health,
which needs `android.permission.BATTERY_STATS`), filled on a PC by our health HAL from the ACPI energy files.
Temperatures come from `/sys/class/hwmon/hwmon*` (`HwmonReader`): the driver's `name` says what it measures (coretemp,
k10temp, amdgpu, nvme, acpitz, iwlwifi...) and its first input is the summary sensor. The graphs are rows of thin
progress bars, not pictures, so an update is small and the colors come from the layout.

## Code

- `core/`: plain Kotlin, no Android. `ProcessReader` (reads a `ProcSource`), `CpuTimes`/`CpuUsage`,
  `MemInfo`/`MemoryBar`, `CpuModel`, `TaskManagerEngine` (samples to screen state, app grouping, per
  process CPU share, history), `SortOrder`, `EndTaskPolicy`, `ChartScale`, `Formats` (number formats
  for a locale; the UI passes the current configuration's, `ui/UserFormats.kt`).
- `core/` also has `WakelockParser` (the power dump and the wakeup_sources table), `Performance.kt` (disk,
  network, CPU speed and GPU readings, rates and histories), `Inventory.kt` (app usage history, users,
  uid names, services parser, details order).
- `core/` has the widgets' readers too: `WidgetMonitor` (machine totals and their histories) and `HwmonReader`
  (temperatures).
- `src/widget/`: the widget providers, `SystemWidgetUpdater`, `WidgetTicker`, `BatteryReader`, the renderers (one per
  widget, two sizes each) and `Bars`.
- `src/`: `WakelockReader`, `TaskManagerViewModel` (samples while the screen is visible), `ProcFileSource`,
  `ProcDaemon` (pc-procd's socket), `PackageAppCatalog` (labels and icons), `AppEnder`, and the Compose UI in `ui/`.
- `daemon/`: `pc-procd` (C, `Android.bp`; host build with `make`), its init script and SELinux policy, included by
  `SYSTEM_EXT_PRIVATE_SEPOLICY_DIRS` in device/pc/pc_x86_64's `BoardConfig.mk`.

## Tests

```sh
core/run_tests.sh                        # JUnit tests of core/, with external/kotlinc and JUnit from prebuilts
python3 -m unittest discover -s tests    # UI strings: both languages, same placeholders, no em dash
tools/typecheck.sh                       # compiles core + Compose UI against the prebuilts (needs a previous build's out/)
```

In Soong: `PcTaskManagerCoreTests` (`java_test_host`, `atest`-able).

## Build integration

- local manifest: `<project path="packages/apps/PcTaskManager" name="android_packages_apps_PcTaskManager" remote="pc" revision="lineage-24.0" />`
- `device.mk`: `PRODUCT_PACKAGES += PcTaskManager` (pulls `pc-procd` and `privapp-permissions-pctaskmanager.xml`
  through `required`)
- `BoardConfig.mk`: `SYSTEM_EXT_PRIVATE_SEPOLICY_DIRS += packages/apps/PcTaskManager/daemon/sepolicy/private`; the
  app's domain `pc_taskmanager_app` (seapp_contexts) is in device/pc/pc_x86_64 `sepolicy/private`.

## Not done yet

- Not built or run on a device yet: only the host tests and the Compose typecheck have run.
- SELinux enforcing: pc-procd and the app's domain are written but not run on a device yet.
- GPU: nouveau (kernel 7.2) exports no load or video memory and no fdinfo: its GPU shows without a graph, with its
  temperature (hwmon) and driver. i915 and xe have a load but no video memory in sysfs, dedicated or shared: their
  shared memory is only in each process's `fdinfo` (`drm-total-system0` for i915, `drm-total-system` for xe), which
  the app cannot read, so only amdgpu shows it. The first reading after
  start has no load yet (two samples are needed). A card with no vendor id (simpledrm) is absent. Per app network and
  disk columns show a dash where the system hides the counters (another uid's traffic, `/proc/<pid>/io`).
- Widgets: not run on a device yet (no build has run). SELinux enforcing would also need read access to
  `/sys/class/hwmon` for the temperatures widget.
- App history starts when the window opens; it keeps no data between runs.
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
