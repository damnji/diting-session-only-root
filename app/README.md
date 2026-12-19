# 谛听提权 — Android 应用

简体中文 | [English](README_EN.md)

diting（Redmi K50 Ultra / 22081212C）CVE-2026-99491 临时 root 工具的 Android
前端。所有操作都通过**以 ADB 身份启动的 Shizuku 服务**执行，即 uid 2000 /
`u:r:shell:s0`。Shizuku 启动后，利用过程本身不再需要电脑。

- 包名：`io.github.damnji.dsor`
- 应用名：**谛听提权**
- minSdk 26，targetSdk 36，compileSdk 37（minor API level 2）
- Kotlin + Jetpack Compose，UI 使用 [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) 0.9.5-rc06
- 纯内存操作：不写 boot/system/vendor/recovery，不改 AVB，重启即失效。

利用代码及源码位于 [`../tool`](../tool)。本应用把编译好的二进制与 KernelSU
资源放在 `src/main/assets/`。

## 构建

要求：

- JDK 21
- Android SDK，包含 `platforms;android-37.2` 与 `build-tools;36.0.0`
- Gradle 9.9.3（或兼容的 9.x；仓库没有提交 wrapper）
- 利用/KSU 资源必须已位于 `src/main/assets/`（缺失时可用
  [`../scripts/fetch-assets.sh`](../scripts/fetch-assets.sh) 生成）

```sh
export ANDROID_HOME=$HOME/Android/Sdk
gradle :app:assembleDebug
```

输出：`app/build/outputs/apk/debug/app-debug.apk`（debug 签名）。

Release 构建：

```sh
gradle :app:assembleRelease
```

输出：`app/build/outputs/apk/release/app-release.apk`。Release 签名读取仓库根
目录的 `keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、
`keyPassword`）；该文件与 keystore 都不会提交。没有该文件时 release APK 以未签
名方式构建。

依赖通过 `settings.gradle.kts` 配置的 Google Maven 与 Maven Central 镜像解析。
在 Windows 上如果项目路径含非 ASCII 字符，`gradle.properties` 已设置
`android.overridePathCheck=true`。

## 安装

```sh
SERIAL=<你的-diting-序列号>
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

每次干净构建都会生成新的 debug keystore，所以其他机器构建的 APK 签名不同。如果
Android 报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`，先卸载旧包
（`adb uninstall io.github.damnji.dsor`）；之后需要重新授予 Shizuku 权限，并
重启 Shizuku 服务以读取新的 UID。

HyperOS 可能以 `INSTALL_FAILED_USER_RESTRICTED` 拒绝安装。测试设备上使用并持久
生效的设置：

```sh
adb -s "$SERIAL" shell settings put secure adb_install_need_confirm 0
adb -s "$SERIAL" shell settings put global adb_install_need_confirm 0
adb -s "$SERIAL" shell settings put secure install_non_market_apps 1
adb -s "$SERIAL" shell settings put global verifier_verify_adb_installs 0
adb -s "$SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
```

或者打开开发者选项 → **USB 安装**。

## 以 ADB shell 身份启动 Shizuku

Shizuku 管理器自带一个原生启动器 `libshizuku.so`（虽然叫 .so，实际是可执行
文件）：

```sh
P=$(adb -s "$SERIAL" shell pm path moe.shizuku.privileged.api | tr -d '\r' | cut -d: -f2)
LIB=$(dirname "$P")/lib/arm64/libshizuku.so
adb -s "$SERIAL" shell "$LIB"
```

预期输出包含 `info: starting server...` 和 `info: shizuku_starter exit with 0`。
验证：

```sh
adb -s "$SERIAL" shell 'ps -A -o PID,USER,NAME | grep shizuku_server'
# <pid> shell shizuku_server
```

**不要**用 root 启动 Shizuku。利用路径与 euid oracle 都假定 shell 凭据与
`u:r:shell:s0`；应用会拒绝 root 启动的服务。

## 授予 Shizuku 权限

在启动服务前授权，或授权后重启服务：

```sh
adb -s "$SERIAL" shell pm grant io.github.damnji.dsor moe.shizuku.manager.permission.API_V23
```

应用里也有 **Shizuku 授权** 按钮；弹出的 Shizuku 对话框需要点一次允许。

## 使用

应用包含 **提权** 与 **关于** 两个页面（悬浮底栏切换）。

1. 打开 **谛听提权**。顶部卡片显示当前 root 状态与 Shizuku 状态。
2. 点击 **Shizuku 授权** 并允许一次 Shizuku 弹窗（Shizuku 必须以 ADB shell
   (uid 2000) 运行）。
3. 在 **root 管理器选择** 中选好提权后要使用的 root 管理器（KernelSU、
   KernelSU-Next 或 SukiSU Nova——只会列出已安装的管理器）。应用会从所选管理器
   自己的 APK 中提取对应的内核模块与 `ksud`。
4. 等 **开机 5–10 分钟**后（应用要求 uptime ≥ 60 s，但实测可靠窗口要晚得
   多），点击 **一键提权**。
5. 应用推送资源、提取所选管理器的 `libksud`/KO，运行
   `exp-ksu --spread 8192 600 --cpu 0 --syms /data/local/tmp/ko-syms-5.10.246-diting.txt`，
   随后检查 `boot_id`、`getenforce`、`/proc/modules`、`su -c id` 与
   `su -c getenforce`。只有模块 Live、`su` 返回 uid 0 且 SELinux 为 Enforcing
   时才会报告 **SUCCESS**。全部输出都显示在 **运行日志** 卡片中（右上角有复制/
   清空按钮）。
6. 成功后 `su` 会一直可用到重启。

## 限制

- 运行失败请**重启**。不要在同一启动周期内重试；应用不会自动重试。
- 回收失败可能导致设备 panic。测试中首次运行在约 90 s uptime 时发生过；等开机
  稳定后重试成功。
- 不要在 SELinux 为 `Permissive` 时运行。setenforce 的 AVC 检查会变成空操作，
  第二次运行可能死锁内核。
- KernelSU 管理器在重启后仍保持安装，但模块不会；`su` 只有在本启动周期成功运行
  后才能用。
- 运行期间应用必须保持存活；应用会保持屏幕常亮。
