# Diting Session-Only Root

[简体中文](README.md) | English

Session-only (memory-only) root for the **Redmi K50 Ultra** (`diting` / 22081212C).
Elevates the local shell to root and nothing is persisted — a reboot wipes everything.
No partition is written.

- Exploit chain: **CVE-2026-99491** (wacom HID `touch_input` UAF) + **CVE-2026-98499**
  (ToolSerial OOB read, KASLR leak)
- Ships as an **Android app** (Miuix / HyperOS-style UI) and a **command-line tool**
- Late-loads the **KernelSU** LKM (memory only), `su` stays available until reboot
- New in the app: **Environment Check** — one tap prints the full device preflight report (Chinese)

> **Warning: this is exploit code.** A failed heap reclaim panics the kernel and
> reboots the phone; on a locked bootloader there is no recovery via flashing. It
> only supports the single kernel listed below — offsets for any other firmware
> will not work. Do not run it with SELinux `Permissive`, and reboot after a failure.

## Device requirements

| Item | Requirement |
|---|---|
| Device | Redmi K50 Ultra (`diting` / 22081212C) |
| System | HyperOS `OS3.0.4.0.VLFCNXM` (Android 15 userspace) |
| Kernel | `5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348` (built 2026-07-14) |
| Vulnerability | Missing (upstream fix first shipped in 5.10.275) |
| SELinux | Enforcing (before and after) |
| Persistence | None; the KernelSU LKM lives only in RAM |

## Download & usage

Grab `DitingTempRoot-v1.1.0.apk` from the
[Releases](https://github.com/damnji/diting-session-only-root/releases/latest) page
(package `io.github.damnji.dsor`, app name **谛听提权**, minSdk 26 / targetSdk 36).

1. Start Shizuku as **ADB shell (uid 2000)** — do **not** start it as root
   (commands in [app/README_EN.md](app/README_EN.md))
2. Open **谛听提权**, tap **Shizuku 授权** and allow the prompt
3. (Optional) Tap **环境检测** to confirm the device state: Shizuku, uid, SELinux,
   device codename, uptime, tracefs, `/dev/uhid`, etc.
4. Wait **5–10 minutes** after boot, then tap **一键提权**
5. On success `su` stays available until reboot; output shows in the **运行日志** card

The app always uses **KernelSU** (`me.weishu.kernelsu`) as the root manager: it
prefers extracting the matching LKM and `ksud` from the installed KernelSU APK and
falls back to the bundled KernelSU v3.3.1 assets if extraction fails.

**Reboot after a failure** and do not retry in the same boot; the app never retries
on its own. Keep it alive while it runs (the screen is kept on automatically).

HyperOS install refusals, signature mismatches and similar issues are covered in
[app/README_EN.md](app/README_EN.md).

## Building from source

### Android app

Needs JDK 21, Android SDK `platforms;android-37.2` + `build-tools;36.0.0`, and
Gradle 9.9.3 (no wrapper is committed). The exploit binaries and KSU resources must
exist in `app/src/main/assets/` — run `scripts/fetch-assets.sh` when missing.

```sh
export ANDROID_HOME=$HOME/Android/Sdk
gradle :app:assembleDebug
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

For a release build run `gradle :app:assembleRelease`; signing reads
`keystore.properties` at the repo root (not committed) and builds unsigned when absent.

### Command-line tool

```sh
export ANDROID_NDK=$HOME/Android/Sdk/ndk/29.0.14206865
sh scripts/fetch-assets.sh      # builds exp / exp-ksu, fetches official KSU v3.3.1

export DITING_SERIAL=<serial>
sh tool/run.sh check            # preflight only
sh tool/run.sh root             # full chain (no KSU)
sh tool/run.sh ksu              # full chain + KernelSU late-load
sh tool/run.sh rootcmd /system/bin/id
sh tool/run.sh quitroot
```

`run.sh` refuses anything that is not a diting device, a non-Enforcing target, or a
boot that is not yet settled.

## How it works

1. **KASLR leak (CVE-2026-98499)**: a uhid descriptor carries a fake ToolSerial
   usage array; `wacom_wac_pen_serial_enforce()` reads out-of-bounds and leaks
   kernel pointers through evdev `EV_MSC/MSC_SERIAL` to the shell.
2. **Locate cred**: shell-writable tracefs `kmem/rss_stat/trigger` digs the
   post-exec `cred` and its LSM blob out of the per-CPU ring buffer.
3. **Write primitive (CVE-2026-99491)**: free wacom's cached sibling `input_dev`,
   reclaim it with an skb spray as a fake `input_dev`, then a touchpad report makes
   `input_event()` write controlled 8-byte values.
4. **Elevate**: zero `fsuid/fsgid`, set capability bits, and patch the AVC node
   flags that block `setenforce`.
5. **KernelSU**: patch the official KernelSU v3.3.1 `android12-5.10` LKM with this
   kernel's 226-symbol table, `finit_module` it and run `ksud`, then restore SELinux
   `Enforcing`. The app extracts the matching LKM and `ksud` from the installed
   KernelSU APK.

Both the rootserver and the KernelSU module live only in memory and vanish on
reboot. Full derivations (offset tables, 5.15→5.10.246 port mapping, KSU symbol
table) are in [`port/REPORT.md`](port/REPORT.md) and [`ksu/REPORT.md`](ksu/REPORT.md).

## Verified results (2026-12-12)

| Step | Result |
|---|---|
| Uptime-80s check | diting, uid 2000, `u:r:shell:s0`, Enforcing, tracefs + uhid writable |
| First run at ~90s uptime | **panic / reboot** (the reclaim risk is real) |
| Retry at 633s uptime | **success**: `su -c id` → `uid=0(root) … u:r:ksu:s0`, `getenforce` → `Enforcing`, `kernelsu` Live |
| Root command | `/system/bin/id` through the rootserver, `rc=0` |

Screenshot: [`docs/screenshot-success.png`](docs/screenshot-success.png).

## Risks & limitations

- **Panic risk**: a failed reclaim panics the kernel; no retry, no automatic recovery.
- **Exact version only**: offsets, call sites and symbol tables are bound to
  `5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348`; updates containing the
  5.10.275 fix close the hole.
- **Unsuitable right after boot**: wait 5–10 minutes after boot (the first test at
  ~90s uptime rebooted the device).
- **No Permissive**: the `setenforce` check becomes ineffective and a second run
  may deadlock the kernel.
- **Not persistent**: the KernelSU manager stays installed, but the module is gone
  after reboot — elevate again in that boot.
- **At your own risk**: root may void warranties or violate local law or service terms.

## Repository layout

```
app/                      Android app (Kotlin + Compose + Miuix, Gradle)
docs/                     Screenshots
ksu/                      KernelSU symbol table and report for diting 5.10.246
port/                     Offset config and static port report
scripts/fetch-assets.sh   Builds exp/exp-ksu, fetches official KSU v3.3.1 assets
tool/                     Command-line exploit tool, patch.py, run.sh
upstream/CVE-2026-99491/  Original 5.15 reference used by patch.py (GPL-2.0)
```

## Changelog

- **v1.1.0**: removed root manager selection, fixed to KernelSU; added localized **Environment Check** button (reuses the diting temp root check flow)
- **v1.0.0**: Miuix UI rewrite, root manager selection, signed release

## Credits

- Original project: [KrisTHL181/diting-temp-root](https://github.com/KrisTHL181/diting-temp-root)
- CVE-2026-99491 5.15 reference: [woshigenm/CVE-2026-99491](https://github.com/woshigenm/CVE-2026-99491) (GPL-2.0-only); 6.18 port: [Yunnijian/CVE-2026-99491](https://github.com/Yunnijian/CVE-2026-99491)
- `ko_patch.c`: Copyright (c) 2026 woshigenm (MIT), see [`upstream/CVE-2026-99491/THIRD_PARTY_NOTICES.md`](upstream/CVE-2026-99491/THIRD_PARTY_NOTICES.md)
- [KernelSU](https://github.com/tiann/KernelSU) (GPL-3.0), [Shizuku](https://github.com/RikkaApps/Shizuku) (Apache-2.0), [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) (Apache-2.0)

## License

GPL-2.0-only. See [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE).
