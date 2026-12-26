# 谛听提权 (Diting Session-Only Root)

简体中文 | [English](README_EN.md)

给 **Redmi K50 Ultra**（`diting` / 22081212C）用的**纯内存临时 root** 工具：
从手机本地把 shell 提权到 root，重启即失效，不写任何分区。

- 利用链：**CVE-2026-99491**（wacom HID `touch_input` UAF）+ **CVE-2026-98499**（ToolSerial 越界读，KASLR 泄露）
- 提供 **Android 应用**（Miuix / HyperOS 风格 UI）与**命令行工具**两种用法
- 固定晚加载 **KernelSU** 内核模块（仅内存），提权后 `su` 可用到下次重启
- 应用内新增 **环境检测**：一键输出完整的设备预检报告（中文）

> **警告：这是漏洞利用代码。** 堆回收失败会让内核 panic 并重启手机；锁定
> bootloader 时无法通过刷机恢复。仅支持下方表格中的单一内核版本，其他固件上
> 的偏移不会生效。不要在 SELinux 为 `Permissive` 时运行，失败后先重启再试。

## 适用设备

| 项目 | 要求 |
|---|---|
| 机型 | Redmi K50 Ultra（`diting` / 22081212C） |
| 系统 | HyperOS `OS3.0.4.0.VLFCNXM`（Android 15 用户态） |
| 内核 | `5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348`（2026-07-14 编译） |
| 漏洞状态 | 未修复（修复首次出现在 5.10.275） |
| SELinux | Enforcing（运行前后） |
| 持久性 | 无；KernelSU LKM 只存在于内存 |

## 下载与使用

从 [Releases](https://github.com/damnji/diting-session-only-root/releases/latest)
下载 `DitingTempRoot-v1.1.0.apk` 安装（包名 `io.github.damnji.dsor`，应用名
**谛听提权**，minSdk 26 / targetSdk 36）。

1. 以 **ADB shell（uid 2000）** 启动 Shizuku，**不要用 root 启动**
   （命令见 [app/README.md](app/README.md)）
2. 打开 **谛听提权**，点 **Shizuku 授权** 并在弹窗中允许
3. （可选）点 **环境检测** 确认设备状态：Shizuku、uid、SELinux、设备代号、
   开机时长、tracefs、`/dev/uhid` 等
4. 开机后等 **5–10 分钟**，点 **一键提权**
5. 成功后 `su` 保持可用直到重启；过程输出显示在 **运行日志** 卡片

应用固定使用 **KernelSU**（`me.weishu.kernelsu`）作为 root 管理器：优先从已安装的
KernelSU APK 中提取对应的内核模块与 `ksud`，提取失败时回退到内置的 KernelSU
v3.3.1 资源。

**失败后请先重启**，不要在同一启动周期内重试；应用不会自动重试。运行期间请
保持应用存活（会自动保持屏幕常亮）。

HyperOS 安装被拒、签名不一致等问题的处理见 [app/README.md](app/README.md)。

## 从源码构建

### Android 应用

要求：JDK 21、Android SDK `platforms;android-37.2` + `build-tools;36.0.0`、
Gradle 9.9.3（仓库未提交 wrapper），且 `app/src/main/assets/` 中已有利用二进制与
KSU 资源（缺失时运行 `scripts/fetch-assets.sh`）。

```sh
export ANDROID_HOME=$HOME/Android/Sdk
gradle :app:assembleDebug
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

Release 构建用 `gradle :app:assembleRelease`，签名读取仓库根目录的
`keystore.properties`（不入库），没有则以未签名方式构建。

### 命令行工具

```sh
export ANDROID_NDK=$HOME/Android/Sdk/ndk/29.0.14206865
sh scripts/fetch-assets.sh      # 构建 exp / exp-ksu，获取官方 KSU v3.3.1

export DITING_SERIAL=<serial>
sh tool/run.sh check            # 仅检查前置条件
sh tool/run.sh root             # 完整提权链（不加载 KSU）
sh tool/run.sh ksu              # 完整提权链 + KernelSU 晚加载
sh tool/run.sh rootcmd /system/bin/id
sh tool/run.sh quitroot
```

`run.sh` 会拒绝非 diting 设备、非 Enforcing 目标以及尚未稳定的开机状态。

## 工作原理

1. **KASLR 泄露（CVE-2026-98499）**：uhid 描述符携带伪造的 ToolSerial 用途
   数组，`wacom_wac_pen_serial_enforce()` 越界读出内核指针，经 evdev
   `EV_MSC/MSC_SERIAL` 泄露给 shell。
2. **定位凭据**：通过 shell 可写的 tracefs `kmem/rss_stat/trigger` 在 per-CPU
   ring 中找到 exec 后的 `cred` 与其 LSM blob。
3. **写入原语（CVE-2026-99491）**：释放 wacom 缓存的兄弟 `input_dev` 后用 skb
   喷洒回收为伪 `input_dev`，触摸板报告触发 `input_event()` 写入受控 8 字节。
4. **提权**：清除当前进程的 `fsuid/fsgid`，设置 capability 字段，并修补阻止
   `setenforce` 的 AVC 节点标志。
5. **KernelSU**：用本内核的 226 符号表修补官方 KernelSU v3.3.1
   `android12-5.10` LKM，`finit_module` 加载并运行 `ksud`，之后 SELinux 恢复
   `Enforcing`。应用会从已安装的 KernelSU APK 中提取对应 LKM 与 `ksud`。

rootserver 与 KernelSU 模块都只存在于内存中，重启即消失。完整推导（偏移表、
5.15→5.10.246 移植映射、KSU 符号表）见 [`port/REPORT.md`](port/REPORT.md) 与
[`ksu/REPORT.md`](ksu/REPORT.md)。

## 已验证结果（2026-12-12）

| 步骤 | 结果 |
|---|---|
| uptime 80 s 检查 | diting，uid 2000，`u:r:shell:s0`，Enforcing，tracefs + uhid 可写 |
| 约 90 s uptime 首次运行 | **panic / 重启**（回收失败风险真实存在） |
| 633 s uptime 重试 | **成功**：`su -c id` → `uid=0(root) … u:r:ksu:s0`，`getenforce` → `Enforcing`，`kernelsu` Live |
| root 命令 | 经 rootserver 执行 `/system/bin/id`，`rc=0` |

截图：[`docs/screenshot-success.png`](docs/screenshot-success.png)。

## 风险与限制

- **panic 风险**：回收失败会导致内核 panic，无重试也无自动恢复。
- **仅精确版本**：偏移、调用点与符号表绑定 `5.10.246-android12-9-00021-gc9ff65e4f0d7-ab15866348`；含 5.10.275 修复的更新会封堵漏洞。
- **刚开机不可靠**：等开机 5–10 分钟再运行（测试中首次太早导致重启）。
- **不要用 Permissive**：`setenforce` 检查会失效，第二次运行可能死锁内核。
- **无持久化**：KernelSU 管理器会保留安装，但重启后模块消失，需在本启动周期重新提权。
- **风险自负**：root 可能导致保修失效或违反当地法律/服务条款。

## 仓库结构

```
app/                      Android 应用（Kotlin + Compose + Miuix，Gradle）
docs/                     截图
ksu/                      diting 5.10.246 的 KernelSU 符号表与报告
port/                     偏移配置与静态移植报告
scripts/fetch-assets.sh   构建 exp/exp-ksu、获取官方 KSU v3.3.1 资源
tool/                     命令行利用工具、patch.py、run.sh
upstream/CVE-2026-99491/  patch.py 使用的原始 5.15 参考（GPL-2.0）
```

## 更新日志

- **v1.1.0**：移除 root 管理器选择，固定使用 KernelSU；新增汉化版「环境检测」按钮（复用 diting temp root 的 check 流程）
- **v1.0.0**：Miuix UI 重写、root 管理器选择、签名 release

## 致谢

- 原项目：[KrisTHL181/diting-temp-root](https://github.com/KrisTHL181/diting-temp-root)
- CVE-2026-99491 5.15 参考：[woshigenm/CVE-2026-99491](https://github.com/woshigenm/CVE-2026-99491)（GPL-2.0-only）；6.18 移植：[Yunnijian/CVE-2026-99491](https://github.com/Yunnijian/CVE-2026-99491)
- `ko_patch.c`：Copyright (c) 2026 woshigenm（MIT），见 [`upstream/CVE-2026-99491/THIRD_PARTY_NOTICES.md`](upstream/CVE-2026-99491/THIRD_PARTY_NOTICES.md)
- [KernelSU](https://github.com/tiann/KernelSU)（GPL-3.0）、[Shizuku](https://github.com/RikkaApps/Shizuku)（Apache-2.0）、[Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)（Apache-2.0）

## 许可证

GPL-2.0-only。见 [`LICENSE`](LICENSE) 与 [`NOTICE`](NOTICE)。
