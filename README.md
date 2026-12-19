# 谛听提权 (Diting Temp Root)

简体中文 | [English](README_EN.md)

面向 **Redmi K50 Ultra**（`diting`，型号 22081212C，HyperOS
`OS3.0.4.0.VLFCNXM`，内核
`5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348`）的**纯内存临时 root**，
并可选在内存中晚加载 KernelSU。

整条利用链使用 **CVE-2026-99491**（wacom HID 兄弟设备 `touch_input` UAF，可从
`shell` SELinux 域通过 `/dev/uhid` 触及）配合 **CVE-2026-98499**（ToolSerial
越界读）完成 KASLR 泄露。它由公开的 5.15 参考实现移植到这个精确的 5.10.246
内核版本。

> **这是漏洞利用代码。** 堆喷洒回收失败会导致内核 panic 并重启手机。它只支持
> 这一个内核版本——下面的偏移在别的固件上不会生效。不会写入 boot、system、
> vendor、recovery 或 AVB；重启后 root 消失。不要在自己无法承受损失或无法重装
> 的设备上运行，也不要在 SELinux 为 `Permissive` 时运行。

## 状态

| 项目 | 值 |
|---|---|
| CVE | CVE-2026-99491（+ CVE-2026-98499 用于泄露） |
| 类型 | LPE — UAF 写，固定 8 字节写 |
| 目标 | `diting` / 22081212C，Android 15 用户态，HyperOS OS3.0.4.0.VLFCNXM |
| 内核 | `5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348`，编译于 2026-07-14 |
| 补丁状态 | 未修复；修复首次出现在 5.10.275 |
| SELinux | 运行前后均为 Enforcing |
| 持久性 | 无；KernelSU LKM 仅存在于内存 |
| 验证时间 | 2026-12-12，锁定 bootloader 的零售机 |
| 结果 | 活进程内 euid 0 + 完整 caps，`setenforce` 可用，KernelSU `su` 正常 |

## 工作原理

`exp`（非 KernelSU 路径）：

1. 通过伪造的 wacom ToolSerial 用途数组泄露 KASLR slide。
2. 通过 tracefs 找到 exec 后的 `cred` 及其 LSM blob。
3. 释放兄弟 `input_dev`，用 skb 喷洒回收，把触摸板的开关报告变成受控的 8 字节
   内核写。
4. 修改当前进程的凭据与 capabilities，以及阻止 `setenforce` 的 `avc_node`
   标志位。
5. 启动一个进程内命令服务，保持 euid 0 与 capability 集合，使命令在 `exec`
   之后仍不丢权限。

`exp-ksu` 先跑同一条链，然后：

6. 用本内核版本的 226 符号表修补官方 KernelSU v3.3.1 的 `android12-5.10`
   LKM，通过 `finit_module` 加载，安装 `ksud` 并授权 root。SELinux 恢复为
   `Enforcing`。

rootserver 与 KernelSU 模块都只存在于内存中。

## 环境要求

- Redmi K50 Ultra / `diting` / 22081212C，且内核必须为上面的精确版本。
  应用和 `run.sh` 都会拒绝其他 `ro.product.device`。
- SELinux 为 `Enforcing`。
- uid 2000 / `u:r:shell:s0` 的 shell 上下文：`adb shell`，或以 ADB 身份启动的
  Shizuku（应用使用后者）。
- `/sys/kernel/tracing` 可写 `events/kmem/rss_stat/trigger` 与 `tracing_on`；
  `per_cpu/cpu0/trace_pipe_raw` 可读；`/dev/uhid` 存在。
- 启动已稳定：runner 要求 `sys.boot_completed=1` 且 uptime ≥ 60 s，但实测
  开机 5–10 分钟后才是可靠窗口。
- 编译环境：工具需要 Android NDK r29；应用需要 Android SDK platform 37.2 +
  build-tools 36.0.0 + JDK 21 + Gradle 9.9.3（Kotlin、Compose、Miuix UI）。

## 快速开始 — Android 应用

应用是用 Gradle 构建的 Kotlin + Jetpack Compose 前端，UI 使用
[Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)。包名
`io.github.damnji.dsor`，应用名 **谛听提权**。

**下载：** 已签名 APK 见 [Releases](../../releases) 页面。

```sh
git clone https://github.com/damnji/diting-session-only-root.git
cd diting-session-only-root

export ANDROID_HOME=$HOME/Android/Sdk
gradle :app:assembleDebug          # debug 构建
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

以 **ADB shell** 身份（不要用 root）启动 Shizuku，授予应用 Shizuku 权限，打开
**谛听提权**，点击 **Shizuku 授权**，在 **root 管理器选择** 中选好提权后要使
用的 root 管理器（**KernelSU / KernelSU-Next / SukiSU Nova**），等开机稳定后
点击 **一键提权**。详细说明与 HyperOS 安装绕行办法见
[`app/README.md`](app/README.md)。

## 快速开始 — 命令行

```sh
export ANDROID_NDK=$HOME/Android/Sdk/ndk/29.0.14206865
sh scripts/fetch-assets.sh      # 构建 exp/exp-ksu，获取官方 KSU v3.3.1

export DITING_SERIAL=<serial>
sh tool/run.sh check            # 仅检查前置条件
sh tool/run.sh root             # 完整链路；随后执行 id + getenforce
sh tool/run.sh ksu              # 完整链路 + KernelSU 晚加载
sh tool/run.sh rootcmd /system/bin/id
sh tool/run.sh quitroot
```

`run.sh` 会拒绝非 diting 设备与非 Enforcing 目标，也会拒绝尚未稳定的开机状态。
失败后不要在同一启动周期内运行第二次；先重启。

## 实现细节

### 1. KASLR 泄露（CVE-2026-98499）

uhid 设备的描述符携带伪造的 ToolSerial 用途数组。
`wacom_wac_pen_serial_enforce()` 读取 `uhid + 0x58 + 4*index` 处的 32 位，并作为
`EV_MSC/MSC_SERIAL` 发送到 shell 可读的 evdev 节点。索引 2288/2289 返回
`uhid_device_add_worker.cfi_jt`（链接时 `0xffffffc00983eaf8`），由此得到 slide。

### 2. 凭据定位

shell 位于 `readtracefs` 域，可写 `kmem/rss_stat/trigger`，从而开启
`kmem_cache_alloc`/`kmalloc` 事件。子进程通过 exec 握手 fork；exec 后提交的
`cred`（`bytes_req 0xa8`，`prepare_creds` 调用点低 21 位 `0x18585c`）及紧随的
LSM blob（`0xbc868`）会成对出现在 per-CPU 原始 ring 中。

### 3. 写入原语

`wacom_wac_shared` 把兄弟 `input_dev` 缓存在 `shared->touch_input`；移除兄弟设备
会释放它但不清理指针。触摸板报告仍会对已释放对象调用 `input_event()`。skb 喷洒
以伪造的 `input_dev` 回收 kmalloc-2048 槽位，其 `vals` 指针可指向任意地址；
`input_handle_event()` 随后写入固定的 8 字节 `input_value`。

### 4. 凭据、capabilities 与 setenforce

SYN 字清除 `fsuid/fsgid`；switch 字设置 capability 字段。随后修补拒绝 shell 域
`security:setenforce` 的 AVC 节点的 `avd.flags` 字节，使模块加载后 SELinux 可以
回到 `Enforcing`。

### 5. KernelSU

`ko_patch.c` 将 LKM 的未定义符号改写为绝对地址（`link_addr + slide`），修正
vermagic，并追加 `init_cred` 供 `track_throne` 改写使用。`ksu_boot.c` 通过
`finit_module` 加载它，运行 `ksud` 并安装管理器。LKM 不会落盘。

### diting 专用偏移

| 项目 | 值 |
|---|---|
| `input_dev` num/max/vals | 1504 / 1508 / 1512 |
| `sizeof(struct input_dev)` | 1584（kmalloc-2048） |
| `sizeof(struct cred)` | 0xa8 |
| `prepare_creds` cred 分配点（低 21 位） | 0x18585c |
| LSM blob 分配点（低 21 位） | 0xbc868 |
| `avc_alloc_node` 分配点（低 21 位） | 0xc44e0 |
| `selinux_state` | `0xffffffc00aa53b90` |
| `uhid_device_add_worker.cfi_jt` | `0xffffffc00983eaf8` |

完整推导（包含 5.15→5.10.246 映射与 KSU 符号表）见
[`port/REPORT.md`](port/REPORT.md) 和 [`ksu/REPORT.md`](ksu/REPORT.md)。

## 已验证结果（2026-12-12）

| 步骤 | 结果 |
|---|---|
| uptime 80 s 时检查 | diting，uid 2000，`u:r:shell:s0`，Enforcing，tracefs + uhid 可写 |
| 约 90 s uptime 首次 `Root + KernelSU` | 凭据阶段 **panic/重启**——回收失败的风险确实存在 |
| 633 s uptime 重试，无其他 root 应用 | **成功** |
| 证明 | `su -c id` → `uid=0(root) ... u:r:ksu:s0`；`getenforce` → `Enforcing`；`/proc/modules` 中 `kernelsu` 为 Live |
| root 命令 | 经 live rootserver 执行 `/system/bin/id`，`rc=0` |

截图：[`docs/screenshot-success.png`](docs/screenshot-success.png)。

## 仓库结构

```
app/                      Android 前端（Kotlin + Compose + Miuix，Gradle）
docs/                     截图
ksu/                      diting 5.10.246 KernelSU 符号表与报告
port/                     偏移配置与静态移植报告
scripts/fetch-assets.sh   构建 exp/exp-ksu，获取官方 KSU v3.3.1 文件
tool/                     命令行利用工具、patch.py、runner
upstream/CVE-2026-99491/  patch.py 使用的原始 5.15 参考（GPL-2.0）
```

## 风险与限制

- **panic 风险。** 回收失败会导致内核 panic。没有重试，锁定 bootloader 时硬砖
  无法恢复。
- **仅限精确版本。** 偏移、调用点与 KSU 符号表都绑定
  `5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348`。包含 5.10.275 修复的
  固件更新会封堵该漏洞。
- **刚开机时不可靠。** 开机后等 5–10 分钟；测试中的首次尝试太早，导致手机
  重启。
- **不要使用 Permissive。** `setenforce` 的 AVC 检查会变成空操作，第二次运行
  可能死锁内核。残留的 permissive 状态需要物理重启。
- **无持久性。** KSU 管理器会保持安装，但重启后模块消失；`su` 只有在本启动
  周期重新成功运行后才能用。
- **风险自负。** root 可能导致保修失效，也可能违反当地法律或服务条款。仅在
  你自己的设备上、以修改设备的意图使用。

## 致谢

- CVE-2026-99491 5.15 参考：[woshigenm/CVE-2026-99491](https://github.com/woshigenm/CVE-2026-99491)（GPL-2.0-only）
- 6.18 移植与保留的参考树：[Yunnijian/CVE-2026-99491](https://github.com/Yunnijian/CVE-2026-99491)（GPL-2.0-only）
- `ko_patch.c`：Copyright (c) 2026 woshigenm，MIT；见 [`upstream/CVE-2026-99491/THIRD_PARTY_NOTICES.md`](upstream/CVE-2026-99491/THIRD_PARTY_NOTICES.md)
- [KernelSU](https://github.com/tiann/KernelSU)（GPL-3.0）与 [Shizuku](https://github.com/RikkaApps/Shizuku)（Apache-2.0）在构建时获取，不随仓库分发
- Linux 内核符号及 wacom/uhid 代码路径：GPL-2.0

## 许可证

GPL-2.0-only。见 [`LICENSE`](LICENSE) 与 [`NOTICE`](NOTICE)。
