# 谛听提权 — Android app

[简体中文](README.md) | English

Android front end for the diting (Redmi K50 Ultra / 22081212C)
CVE-2026-99491 temporary-root tool. Everything runs through a **Shizuku
server started over ADB**, i.e. as uid 2000 / `u:r:shell:s0`. Once Shizuku is
running, no PC is needed for the exploit itself.

- Package: `io.github.damnji.dsor`
- App label: **谛听提权**
- minSdk 26, targetSdk 36, compileSdk 37 (minor API level 2)
- Kotlin + Jetpack Compose, UI with [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) 0.9.5-rc06
- Memory-only: no boot/system/vendor/recovery writes, no AVB changes,
  nothing survives a reboot.

The exploit itself and its source live in [`../tool`](../tool). This app
carries the built binaries and the KernelSU assets in `src/main/assets/`.

## Build

Requirements:

- JDK 21
- Android SDK with `platforms;android-37.2` and `build-tools;36.0.0`
- Gradle 9.9.3 (or a compatible 9.x; the project has no wrapper checked in)
- The exploit/KSU assets must be present in `src/main/assets/` (built by
  [`../scripts/fetch-assets.sh`](../scripts/fetch-assets.sh) if missing)

```sh
export ANDROID_HOME=$HOME/Android/Sdk
gradle :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk` (debug-signed).

Release build:

```sh
gradle :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`. Release signing reads
`keystore.properties` from the repo root (`storeFile`, `storePassword`,
`keyAlias`, `keyPassword`); neither the properties file nor the keystore is
committed. Without it the release APK is built unsigned.

Dependencies are resolved from the Google Maven and Maven Central mirrors
configured in `settings.gradle.kts`. If the project path contains non-ASCII
characters on Windows, `gradle.properties` sets `android.overridePathCheck=true`.

## Install

```sh
SERIAL=<your-diting-serial>
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

Each clean build generates a debug keystore, so an APK built on another
machine has a different signature. If Android reports
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`, uninstall the old package first
(`adb uninstall io.github.damnji.dsor`); the Shizuku permission then has to be
granted again, and the Shizuku server restarted so it re-reads the new UID.

HyperOS may refuse with `INSTALL_FAILED_USER_RESTRICTED`. The following
settings were used on the test device and persisted:

```sh
adb -s "$SERIAL" shell settings put secure adb_install_need_confirm 0
adb -s "$SERIAL" shell settings put global adb_install_need_confirm 0
adb -s "$SERIAL" shell settings put secure install_non_market_apps 1
adb -s "$SERIAL" shell settings put global verifier_verify_adb_installs 0
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

Alternatively enable Developer options → **Install via USB**.

## Start Shizuku as the ADB shell

The Shizuku manager ships a native starter named `libshizuku.so` (it is an
executable despite the name):

```sh
P=$(adb -s "$SERIAL" shell pm path moe.shizuku.privileged.api | tr -d '\r' | cut -d: -f2)
LIB=$(dirname "$P")/lib/arm64/libshizuku.so
adb -s "$SERIAL" shell "$LIB"
```

Expected output includes `info: starting server...` and
`info: shizuku_starter exit with 0`. Verify:

```sh
adb -s "$SERIAL" shell 'ps -A -o PID,USER,NAME | grep shizuku_server'
# <pid> shell shizuku_server
```

Do **not** start Shizuku with root. The exploit path and its euid oracle
assume the shell credential and `u:r:shell:s0`; the app refuses a
root-started server.

## Grant the Shizuku permission

Grant before starting the server, or restart the server afterwards:

```sh
adb -s "$SERIAL" shell pm grant io.github.damnji.dsor moe.shizuku.manager.permission.API_V23
```

The app also has an **授权 Shizuku** button; the visible Shizuku dialog needs
one tap.

## Use

The app has two pages, **提权** and **关于** (floating bottom bar).

1. Launch **谛听提权**. The top card shows the current root state and Shizuku
   status.
2. Tap **Shizuku 授权** and allow the Shizuku dialog once (Shizuku must run as
   the ADB shell, uid 2000).
3. In **root 管理器选择**, pick the root manager you will use after rooting
   (KernelSU, KernelSU-Next or SukiSU Nova — only installed managers are
   listed). The app extracts the matching kernel module and `ksud` from that
   manager's own APK.
4. Wait **5–10 minutes after boot** (the app requires uptime ≥ 60 s, but the
   measured reliable window is much later), then tap **一键提权**.
5. The app pushes the assets, extracts the manager's `libksud`/KO, runs
   `exp-ksu --spread 8192 600 --cpu 0 --syms /data/local/tmp/ko-syms-5.10.246-diting.txt`,
   then checks `boot_id`, `getenforce`, `/proc/modules`, `su -c id` and
   `su -c getenforce`. It reports **SUCCESS** only if the module is live,
   `su` returns uid 0, and SELinux is Enforcing. All output is shown in the
   **运行日志** card (copy/clear buttons at the top right).
6. After a successful run, `su` stays live until reboot.

## Limits

- If a run fails, **reboot**. Do not retry on the same boot; the app does not
  retry automatically.
- A reclaim miss can panic the device. This happened on the first test run at
  ~90 s uptime; the retry on a settled boot succeeded.
- Never run with SELinux `Permissive`. The setenforce AVC check becomes a
  no-op and a second run can deadlock the kernel.
- The KernelSU manager stays installed after reboot, but the module does not;
  `su` only works after a successful run on the current boot.
- The app must stay alive during the run; it keeps the screen on.
