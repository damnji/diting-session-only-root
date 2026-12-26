package io.github.damnji.dsor

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

private const val WORK = "/data/local/tmp/cve99491app"
private const val PROOF_OUT = "/data/local/tmp/cve99491.out"
private const val PROOF_EXEC = "/data/local/tmp/cve99491.exec.out"
private const val PROOF_SH = "/data/local/tmp/cve99491.sh.out"
private const val PROOF_KSU = "/data/local/tmp/cve99491.ksu.out"
private const val RS_CMD = "/data/local/tmp/cve99491.cmd"
private const val RS_OUT = "/data/local/tmp/cve99491.cmd.out"
private const val RS_STATUS = "/data/local/tmp/cve99491.cmd.status"
private const val KO_DEV = "/data/local/tmp/ksu-a12.ko"
private const val SYMS_DEV = "/data/local/tmp/ko-syms-5.10.246-diting.txt"
private const val LIBKSUD_DEV = "/data/local/tmp/libksud.so"
private const val PERM_REQUEST = 99491

// chmod modes (Kotlin has no octal literals)
private const val MODE_755 = 493 // 0755
private const val MODE_644 = 420 // 0644

private const val PREFLIGHT_SCRIPT =
    "echo '###id'; id; " +
        "echo '###idz'; id -Z; " +
        "echo '###enf'; getenforce; " +
        "echo '###dev'; getprop ro.product.device; " +
        "echo '###sdk'; getprop ro.build.version.sdk; " +
        "echo '###boot'; cat /proc/sys/kernel/random/boot_id; " +
        "echo '###uptime'; cut -d. -f1 /proc/uptime; " +
        "echo '###ksu'; grep -i kernelsu /proc/modules 2>/dev/null || true; " +
        "echo '###trace'; " +
        "for p in /sys/kernel/tracing /sys/kernel/debug/tracing; do " +
        "  echo \"path=\$p\"; " +
        "  if [ -w \"\$p/events/kmem/rss_stat/trigger\" ]; then echo 'trigger=w'; else echo 'trigger=no'; fi; " +
        "  if [ -w \"\$p/tracing_on\" ]; then echo 'tracing=w'; else echo 'tracing=no'; fi; " +
        "  if [ -r \"\$p/per_cpu/cpu0/trace_pipe_raw\" ]; then echo 'pipe=r'; else echo 'pipe=no'; fi; " +
        "done; " +
        "if [ -e /dev/uhid ]; then echo 'uhid=yes'; else echo 'uhid=no'; fi"

private const val ORIGINAL_REPO = "https://github.com/KrisTHL181/diting-temp-root"
private const val PROJECT_REPO = "https://github.com/damnji/diting-session-only-root"

// Root manager is fixed to upstream KernelSU.
private const val KSU_PACKAGE = "me.weishu.kernelsu"
private const val KSU_LABEL = "KernelSU"

data class RootManager(val pkg: String, val label: String)

private val FIXED_MANAGER = RootManager(KSU_PACKAGE, KSU_LABEL)

data class ShizukuInfo(
    val binderAlive: Boolean = false,
    val permission: Int = -1,
    val uid: Int = -1,
    val api: Int = -1,
    val selinux: String = "",
    val error: String? = null,
)

data class Preflight(
    val ok: Boolean = false,
    val reason: String = "",
    val reasonZh: String = "",
    val raw: String = "",
    val bootId: String = "",
    val id: String = "",
    val idZ: String = "",
    val enforce: String = "",
    val device: String = "",
    val uptime: Long = -1,
    val ksuLoaded: Boolean = false,
    val traceOk: Boolean = false,
    val uhid: Boolean = false,
)

private data class PostState(
    val reachable: Boolean = false,
    val bootSame: Boolean = false,
    val enforcing: Boolean = false,
    val ksuLoaded: Boolean = false,
    val raw: String = "",
)

class RootViewModel(application: Application) : AndroidViewModel(application) {

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "dsor-worker").apply { isDaemon = true }
    }

    var busy by mutableStateOf(false)
        private set
    var log by mutableStateOf(listOf<String>())
        private set
    var status by mutableStateOf(ShizukuInfo())
        private set
    var rooted by mutableStateOf(false)
        private set

    private var lastProofDump = ""

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        append("[*] Shizuku binder received.")
        refreshStatus()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        append("[!] Shizuku binder died (server stopped or device rebooted).")
        refreshStatus()
    }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        append(
            "[*] Shizuku permission result: " +
                if (grantResult == PackageManager.PERMISSION_GRANTED) "GRANTED" else "DENIED",
        )
        refreshStatus()
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        checkPreviousRun()
        refreshStatus()
    }

    override fun onCleared() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
        }
        worker.shutdownNow()
        super.onCleared()
    }

    // ------------------------------------------------------------- logging

    fun append(line: String) {
        val r = Runnable {
            val nl = log + line
            log = if (nl.size > 4000) nl.takeLast(3000) else nl
        }
        if (Looper.myLooper() == Looper.getMainLooper()) r.run() else main.post(r)
    }

    fun clearLog() {
        log = emptyList()
    }

    fun logText(): String = log.joinToString("\n")

    private fun toast(s: String) {
        main.post { Toast.makeText(getApplication<Application>(), s, Toast.LENGTH_SHORT).show() }
    }

    fun runInBackground(label: String, task: () -> Unit) {
        if (busy) {
            toast("A task is already running")
            return
        }
        busy = true
        worker.execute {
            try {
                task()
            } catch (t: Throwable) {
                append("[X] $label crashed: $t")
            } finally {
                main.post {
                    busy = false
                    refreshStatus()
                }
            }
        }
    }

    // ------------------------------------------------------------- status

    fun refreshStatus() {
        if (!ShizukuShell.binderAlive()) {
            status = ShizukuInfo(binderAlive = false)
            return
        }
        var perm = -1
        var err: String? = null
        try {
            perm = Shizuku.checkSelfPermission()
        } catch (t: Throwable) {
            err = t.toString()
        }
        var uid = -1
        var api = -1
        var sel = ""
        if (perm == PackageManager.PERMISSION_GRANTED) {
            try {
                uid = Shizuku.getUid()
                api = Shizuku.getVersion()
                sel = Shizuku.getSELinuxContext() ?: ""
            } catch (t: Throwable) {
                err = "server query failed: $t"
            }
        }
        status = ShizukuInfo(true, perm, uid, api, sel, err)
    }

    fun requestShizukuPermission() {
        if (!ShizukuShell.binderAlive()) {
            toast("请先通过 ADB 启动 Shizuku")
            append("[!] Shizuku is not running. Start it over ADB, then reopen this app.")
            return
        }
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                toast("Shizuku 已授权")
                refreshStatus()
                return
            }
        } catch (_: Throwable) {
        }
        try {
            Shizuku.requestPermission(PERM_REQUEST)
            append("[*] Shizuku permission request sent. Tap Allow in the Shizuku dialog.")
        } catch (t: Throwable) {
            append("[X] requestPermission failed: $t")
        }
    }

    // ---------------------------------------------------------- actions

    fun startRoot() {
        runInBackground("root-${FIXED_MANAGER.pkg}") { doRoot(FIXED_MANAGER) }
    }

    // ------------------------------------------------------------ environment check

    fun check() {
        runInBackground("check") { doCheck() }
    }

    // Mirrors diting-temp-root's doCheck(): preflight(false) plus the raw device report.
    // The preflight problems are not treated as fatal here (checkKsu = false), matching upstream.
    private fun doCheck() {
        append("========== 环境检测 ==========")
        if (!ShizukuShell.binderAlive()) {
            append("[X] Shizuku 未运行。请先通过 ADB 启动 Shizuku，然后重新打开本应用。")
            return
        }
        val perm: Int
        try {
            perm = Shizuku.checkSelfPermission()
        } catch (t: Throwable) {
            append("[X] Shizuku 客户端未附加：$t")
            append("    请先通过 ADB 启动 Shizuku，然后关闭并重新打开本应用。")
            return
        }
        if (perm != PackageManager.PERMISSION_GRANTED) {
            append("[!] 尚未授予 Shizuku 权限。")
            append("    请点击「Shizuku授权」并在弹窗中允许。")
            return
        }
        try {
            append("[*] Shizuku 进程 uid=${Shizuku.getUid()} · API=${Shizuku.getVersion()} · SELinux=${Shizuku.getSELinuxContext()}")
        } catch (t: Throwable) {
            append("[X] Shizuku 查询失败：$t")
            return
        }
        val pf = preflight()
        append("[*] 设备原始检测输出：")
        for (line in pf.raw.split("\n")) {
            if (line.trim().isNotEmpty()) append("  $line")
        }
        if (pf.ok) {
            append("[+] 环境预检通过：设备 diting · SELinux Enforcing · shell 域 · uid 2000 · 开机 ${pf.uptime} 秒 · tracefs/uhid 可用。")
        } else {
            append("[-] 环境预检未通过：${pf.reasonZh.ifEmpty { pf.reason }}")
            append("[!] 请先重启到干净、稳定的开机状态，再尝试提权。")
        }
    }

    // ------------------------------------------------------------ preflight

    private fun preflight(): Preflight {
        if (!ShizukuShell.binderAlive()) {
            return Preflight(
                reason = "Shizuku server is not running.",
                reasonZh = "Shizuku 未运行，请先通过 ADB 启动 Shizuku。",
            )
        }

        val perm: Int
        try {
            perm = Shizuku.checkSelfPermission()
        } catch (t: Throwable) {
            return Preflight(
                reason = "Shizuku client is not attached ($t). Start Shizuku over ADB, then close and reopen this app.",
                reasonZh = "Shizuku 客户端未附加（$t），请先通过 ADB 启动 Shizuku，然后关闭并重新打开本应用。",
            )
        }
        if (perm != PackageManager.PERMISSION_GRANTED) {
            return Preflight(
                reason = "Shizuku permission is not granted.",
                reasonZh = "尚未授予 Shizuku 权限。",
            )
        }

        val serverUid: Int
        try {
            serverUid = Shizuku.getUid()
        } catch (t: Throwable) {
            return Preflight(
                reason = "Cannot query the Shizuku server: $t",
                reasonZh = "无法查询 Shizuku 服务：$t",
            )
        }
        if (serverUid != 2000) {
            return Preflight(
                reason = "Shizuku server runs as uid $serverUid, expected 2000 (ADB shell). Restart Shizuku over ADB, not with root.",
                reasonZh = "Shizuku 服务以 uid $serverUid 运行，应为 2000（ADB shell）。请通过 ADB 重启 Shizuku，不要用 root 启动。",
            )
        }

        val r = ShizukuShell.sh(PREFLIGHT_SCRIPT, 25000L, null)
        val raw = r.stdout ?: ""
        if (r.channelDead) {
            return Preflight(
                reason = "Shell channel died during preflight: ${r.error}",
                reasonZh = "预检过程中 shell 通道断开：${r.error}",
            )
        }
        if (r.timedOut) {
            return Preflight(
                reason = "Preflight command timed out.",
                reasonZh = "预检命令超时。",
            )
        }

        val id = firstLine(section(raw, "id"))
        val idZ = firstLine(section(raw, "idz"))
        val enforce = firstLine(section(raw, "enf"))
        val device = firstLine(section(raw, "dev"))
        val bootId = firstLine(section(raw, "boot"))
        val up = firstLine(section(raw, "uptime"))
        val uptime = up.trim().toLongOrNull() ?: -1L
        val ksu = section(raw, "ksu").lowercase(Locale.US)
        val ksuLoaded = ksu.contains("kernelsu")

        var triggerW = false
        var tracingW = false
        var pipeR = false
        var uhid = false
        val trace = section(raw, "trace").lowercase(Locale.US)
        var pathTrigger = false
        var pathTracing = false
        var pathPipe = false
        for (rawLine in trace.split("\n")) {
            val line = rawLine.trim()
            if (line.startsWith("path=")) {
                if (pathTrigger && pathTracing && pathPipe) {
                    triggerW = true
                    tracingW = true
                    pipeR = true
                }
                pathTrigger = false
                pathTracing = false
                pathPipe = false
            } else if (line == "trigger=w") {
                pathTrigger = true
            } else if (line == "tracing=w") {
                pathTracing = true
            } else if (line == "pipe=r") {
                pathPipe = true
            } else if (line == "uhid=yes") {
                uhid = true
            }
        }
        if (pathTrigger && pathTracing && pathPipe) {
            triggerW = true
            tracingW = true
            pipeR = true
        }

        val problems = ArrayList<String>()
        val problemsZh = ArrayList<String>()
        if (!id.contains("uid=2000(shell)")) {
            problems.add("shell is not uid 2000 ($id)")
            problemsZh.add("当前 shell 不是 uid 2000（实际：$id）")
        }
        if (!idZ.contains("u:r:shell:s0")) {
            problems.add("SELinux domain is not u:r:shell:s0 ($idZ)")
            problemsZh.add("SELinux 域不是 u:r:shell:s0（实际：$idZ）")
        }
        if (enforce != "Enforcing") {
            problems.add("SELinux is '$enforce', not Enforcing")
            problemsZh.add("SELinux 状态为「$enforce」，不是 Enforcing")
        }
        if (device != "diting") {
            problems.add("ro.product.device='$device', not diting")
            problemsZh.add("设备代号为「$device」，不是 diting")
        }
        if (uptime < 60) {
            problems.add("uptime is ${uptime}s, need >= 60s after boot")
            problemsZh.add("开机仅 ${uptime} 秒，需 ≥ 60 秒")
        }
        if (bootId.isEmpty()) {
            problems.add("cannot read boot_id")
            problemsZh.add("无法读取 boot_id")
        }
        val traceOk = triggerW && tracingW && pipeR
        if (!traceOk) {
            problems.add("tracefs rss_stat trigger / tracing_on / trace_pipe_raw not usable")
            problemsZh.add("tracefs 的 rss_stat trigger / tracing_on / trace_pipe_raw 不可用")
        }
        if (!uhid) {
            problems.add("/dev/uhid missing")
            problemsZh.add("缺少 /dev/uhid")
        }
        if (ksuLoaded) {
            problems.add("KernelSU is already loaded (/proc/modules); reboot first")
            problemsZh.add("KernelSU 已加载（/proc/modules），请先重启")
        }

        val ok = problems.isEmpty()
        return Preflight(
            ok = ok,
            reason = if (ok) "" else problems.joinToString("; "),
            reasonZh = if (ok) "" else problemsZh.joinToString("；"),
            raw = raw,
            bootId = bootId,
            id = id,
            idZ = idZ,
            enforce = enforce,
            device = device,
            uptime = uptime,
            ksuLoaded = ksuLoaded,
            traceOk = traceOk,
            uhid = uhid,
        )
    }

    // ------------------------------------------------------------- root flows

    private fun extractManagerScript(pkg: String): String {
        return "pkg='$pkg'; " +
            "apk=\$(pm path \"\$pkg\" 2>/dev/null | head -n 1 | sed 's/^package://'); " +
            "[ -n \"\$apk\" ] || { echo '[X] manager apk not found'; exit 10; }; " +
            "dir=\${apk%/*}/lib/arm64; " +
            "[ -d \"\$dir\" ] || { echo \"[X] native lib dir not found: \$dir\"; exit 11; }; " +
            "rm -f $KO_DEV $LIBKSUD_DEV; " +
            "k=''; for f in \"\$dir\"/libksud*.so \"\$dir\"/*.so; do " +
            "  [ -f \"\$f\" ] || continue; " +
            "  case \"\$f\" in *kptools*|*libkernelsu*|*libadb*|*libandroidx*) continue;; esac; " +
            "  rm -f $KO_DEV; " +
            "  if \"\$f\" debug extract-binary android12-5.10_kernelsu.ko $KO_DEV >/dev/null 2>&1 && [ -s $KO_DEV ]; then k=\"\$f\"; break; fi; " +
            "done; " +
            "[ -n \"\$k\" ] || { echo '[X] no ksud found in manager libs'; exit 12; }; " +
            "cp -f \"\$k\" $LIBKSUD_DEV && chmod 644 $KO_DEV $LIBKSUD_DEV || exit 13; " +
            "echo \"ksud=\$k\"; echo \"ko_size=\$(stat -c %s $KO_DEV)\"; echo \"ksud_size=\$(stat -c %s $LIBKSUD_DEV)\""
    }

    private fun doRoot(mgr: RootManager) {
        append("========== 一键提权 · ${mgr.label} (${mgr.pkg}) ==========")
        writeMarker("STARTED ${now()} manager=${mgr.pkg}")
        main.post { rooted = false }

        val pf = preflight()
        if (!pf.ok) {
            append("[-] Preflight FAIL: ${pf.reason}")
            append("[!] Aborting without touching the kernel. Reboot to a clean, settled boot before trying again.")
            writeMarker("DONE aborted-preflight ${now()}")
            return
        }
        append("[+] Preflight PASS: boot=${pf.bootId} uptime=${pf.uptime}s selinux=${pf.enforce}")
        append("[*] shell: ${pf.id}")
        append("[*] domain: ${pf.idZ}")

        try {
            ensureChannelFiles()

            val assets = getApplication<Application>().assets
            val sink = ShizukuShell.LineSink { line -> append(line) }

            append("[*] pushing exp-ksu and symbol table …")
            ShizukuShell.pushAsset(assets, "exp-ksu", "$WORK/exp-ksu", MODE_755, sink)
            ShizukuShell.pushAsset(assets, "ko-syms-5.10.246-diting.txt", SYMS_DEV, MODE_644, sink)

            append("[*] extracting KernelSU module + ksud from ${mgr.label} (${mgr.pkg}) …")
            val ex = ShizukuShell.sh(extractManagerScript(mgr.pkg), 120000L, sink)
            val extracted = !ex.channelDead && !ex.timedOut && ex.code == 0
            if (!extracted) {
                append("[!] 提取失败（rc=${ex.code} ${ex.error}），回退到内置 KernelSU 3.3.1 资源。")
                ShizukuShell.pushAsset(assets, "ksu-a12.ko", KO_DEV, MODE_644, sink)
                ShizukuShell.pushAsset(assets, "libksud.so", LIBKSUD_DEV, MODE_644, sink)
            } else {
                append("[+] 已从 ${mgr.label} 提取内核模块 + ksud。")
            }

            val cmd = "$WORK/exp-ksu --spread 8192 600 --cpu 0 --syms $SYMS_DEV"
            append("[*] exec: $cmd")
            append("[!] If the device reboots or this log stops now, the run FAILED.")
            val timeout = 330000L
            val r = ShizukuShell.exec(arrayOf("/system/bin/sh", "-c", cmd), WORK, null, timeout, sink)

            if (r.channelDead) {
                saveLastOutput(r.all())
                append("[X] Shizuku channel died while exp was running: ${r.error}")
                append("[X] Device likely rebooted/panicked. This run FAILED; do not retry without a clean boot.")
                writeMarker("DONE channel-dead ${now()}")
                return
            }
            if (r.timedOut) {
                saveLastOutput(r.all())
                append("[X] exp did not finish within ${timeout / 1000}s (destroyed). Treat as FAILED; reboot before retrying.")
                writeMarker("DONE timeout ${now()}")
                return
            }
            append("[*] exp exit code=${r.code}")

            val post = checkPostState(pf.bootId)
            dumpProofs()

            if (!post.reachable) {
                saveLastOutput(lastProofDump)
                append("[X] Cannot reach the shell after the run. This run FAILED; reboot and verify a clean boot.")
                writeMarker("DONE unreachable ${now()}")
                return
            }
            if (!post.bootSame) {
                saveLastOutput(lastProofDump)
                append("[X] boot_id changed or uptime went backwards: the device rebooted during the run. FAILED.")
                writeMarker("DONE rebooted ${now()}")
                return
            }
            append("[*] post_enforce=" + if (post.enforcing) "Enforcing" else "NOT Enforcing")

            val proofRoot = doKsuProof()

            if (!post.enforcing) {
                append("[!] SELinux is not Enforcing after the run. REBOOT NOW before any retry; a permissive leftover breaks the setenforce check.")
            }
            if (proofRoot && post.enforcing) {
                append("[+] SUCCESS: uid 0 proof obtained and SELinux is Enforcing.")
                append("[*] root 管理器：${mgr.label}（${mgr.pkg}）")
                append("[*] Root is memory-only and will disappear on reboot.")
                main.post { rooted = true }
                writeMarker("DONE success ${now()}")
            } else {
                append("[X] FAILED: no valid uid 0 proof" + (if (post.enforcing) "" else " (and SELinux is not Enforcing)") + ".")
                append("[!] Do not retry on this boot. Reboot, wait for boot_completed=1 and >= 60 s uptime, then try once.")
                saveLastOutput(lastProofDump)
                writeMarker("DONE failed ${now()}")
            }
        } catch (t: Throwable) {
            saveLastOutput(lastProofDump)
            append("[X] Run failed with exception: $t")
            append("[!] If the exception mentions a dead binder/process, the device likely rebooted. Reboot and retry once from a clean boot.")
            writeMarker("DONE exception ${now()}")
        }
    }

    private fun ensureChannelFiles() {
        val script = "mkdir -p $WORK; " +
            "rm -f $RS_CMD $RS_OUT $RS_STATUS /data/local/tmp/cve99491.srv.log; " +
            "touch $RS_CMD $RS_OUT $RS_STATUS /data/local/tmp/cve99491.srv.log; " +
            "chmod 666 $RS_CMD $RS_OUT $RS_STATUS /data/local/tmp/cve99491.srv.log"
        val r = ShizukuShell.sh(script, 20000L, null)
        if (r.channelDead || r.timedOut || r.code != 0) {
            throw IllegalStateException("cannot prepare rootserver channel files: ${r.code} ${r.error} ${r.stderr}")
        }
        append("[*] rootserver channel files pre-created (0666, shell-owned).")
    }

    private fun checkPostState(bootBefore: String): PostState {
        val r = ShizukuShell.sh(
            "echo '###boot'; cat /proc/sys/kernel/random/boot_id; " +
                "echo '###up'; cut -d. -f1 /proc/uptime; " +
                "echo '###enf'; getenforce; " +
                "echo '###mod'; grep -i kernelsu /proc/modules 2>/dev/null || true",
            20000L, null,
        )
        val raw = r.stdout ?: ""
        if (r.channelDead || r.timedOut) {
            append("[X] post-state query failed: " + if (r.error.isEmpty()) "timeout" else r.error)
            return PostState(reachable = false, raw = raw)
        }
        val boot = firstLine(section(raw, "boot"))
        val enf = firstLine(section(raw, "enf"))
        val enforcing = enf == "Enforcing"
        val ksuLoaded = section(raw, "mod").lowercase(Locale.US).contains("kernelsu")
        val bootSame = boot.isNotEmpty() && boot == bootBefore
        append("[*] post boot=$boot (before=$bootBefore) ksu_loaded=$ksuLoaded")
        return PostState(reachable = true, bootSame = bootSame, enforcing = enforcing, ksuLoaded = ksuLoaded, raw = raw)
    }

    private fun dumpProofs() {
        try {
            val r = ShizukuShell.sh(
                "for f in $PROOF_OUT $PROOF_EXEC $PROOF_SH $PROOF_KSU; do " +
                    "echo \"###file \$f\"; cat \"\$f\" 2>/dev/null || echo '(missing)'; done; " +
                    "echo '###srvlog'; tail -n 40 /data/local/tmp/cve99491.srv.log 2>/dev/null || true",
                30000L, null,
            )
            val out = r.stdout ?: ""
            lastProofDump = out
            append("---- proof files ----")
            for (line in out.split("\n")) {
                append("  $line")
            }
        } catch (t: Throwable) {
            append("[X] could not read proof files: $t")
        }
    }

    private fun doKsuProof(): Boolean {
        val r = ShizukuShell.sh(
            "echo '###mod'; grep -i kernelsu /proc/modules 2>/dev/null || echo none; " +
                "echo '###ksud'; ls -l /data/adb/ksud 2>&1; " +
                "echo '###su'; su -c id 2>&1 || PATH=/data/adb/ksu/bin:\$PATH su -c id 2>&1 " +
                "|| /data/adb/ksu/bin/su -c id 2>&1; " +
                "echo '###suenf'; su -c getenforce 2>&1 " +
                "|| PATH=/data/adb/ksu/bin:\$PATH su -c getenforce 2>&1 " +
                "|| /data/adb/ksu/bin/su -c getenforce 2>&1",
            60000L, null,
        )
        val out = r.stdout ?: ""
        append("---- KernelSU proof ----")
        for (line in out.split("\n")) {
            if (line.trim().isNotEmpty()) append("  $line")
        }
        val err = r.stderr ?: ""
        if (err.trim().isNotEmpty()) append("  stderr: ${err.trim()}")
        val root = section(out, "su").contains("uid=0(root)")
        val enforcing = section(out, "suenf").trim().contains("Enforcing")
        val module = section(out, "mod").lowercase(Locale.US).contains("kernelsu")
        append("[*] su_proof=$root su_enforce=$enforcing module_loaded=$module")
        return root && enforcing && module
    }

    // -------------------------------------------------------------- markers

    private fun markerFile(): File = File(getApplication<Application>().filesDir, "last_run.txt")

    private fun writeMarker(text: String) {
        try {
            FileOutputStream(markerFile()).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
        } catch (_: Throwable) {
        }
    }

    private fun checkPreviousRun() {
        val f = markerFile()
        if (!f.isFile) return
        var text = ""
        try {
            FileInputStream(f).use { inp ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(1024)
                var n: Int
                while (inp.read(buf).also { n = it } != -1) out.write(buf, 0, n)
                text = String(out.toByteArray(), Charsets.UTF_8).trim()
            }
        } catch (_: Throwable) {
        }
        if (text.startsWith("STARTED")) {
            append("[!] The previous run did not finish ($text).")
            append("[!] The device may have panicked/rebooted, or the app was killed.")
            append("[!] Treat that attempt as FAILED. Reboot and wait for a settled boot before trying again.")
            appendLastOutput()
            writeMarker("ACKNOWLEDGED ${now()}")
        } else if (text.startsWith("DONE success")) {
            append("[*] last completed run: $text")
        } else if (text.startsWith("DONE")) {
            append("[!] The previous run ended without success: $text")
            append("[!] Do not retry on that boot; reboot and wait for a settled boot (SELinux Enforcing, uptime >= 60 s).")
            appendLastOutput()
            writeMarker("ACKNOWLEDGED ${now()}")
        }
    }

    private fun lastOutputFile(): File = File(getApplication<Application>().filesDir, "exp_last.log")

    private fun saveLastOutput(text: String?) {
        if (text.isNullOrEmpty()) return
        try {
            FileOutputStream(lastOutputFile()).use { out ->
                val b = text.toByteArray(Charsets.UTF_8)
                val start = maxOf(0, b.size - 200_000)
                out.write(b, start, b.size - start)
            }
        } catch (_: Throwable) {
        }
    }

    private fun readLastOutput(): String {
        val f = lastOutputFile()
        if (!f.isFile) return ""
        return try {
            FileInputStream(f).use { inp ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var n: Int
                while (inp.read(buf).also { n = it } != -1) out.write(buf, 0, n)
                String(out.toByteArray(), Charsets.UTF_8)
            }
        } catch (t: Throwable) {
            ""
        }
    }

    private fun appendLastOutput() {
        val last = readLastOutput()
        if (last.isEmpty()) return
        val lines = last.split("\n")
        val from = maxOf(0, lines.size - 40)
        append("---- last captured exploit output (tail) ----")
        for (i in from until lines.size) {
            if (lines[i].trim().isNotEmpty()) append("  " + lines[i])
        }
    }

    companion object {
        private fun section(raw: String, key: String): String {
            val marker = "###$key"
            var i = raw.indexOf(marker)
            if (i < 0) return ""
            i = raw.indexOf('\n', i)
            if (i < 0) return ""
            val j = raw.indexOf("\n###", i + 1)
            val s = if (j < 0) raw.substring(i + 1) else raw.substring(i + 1, j)
            return s.trim()
        }

        private fun firstLine(s: String): String {
            val i = s.indexOf('\n')
            return (if (i < 0) s else s.substring(0, i)).trim()
        }

        private fun now(): String =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    }
}

// ------------------------------------------------------------------ UI

class MainActivity : ComponentActivity() {

    private val vm: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App(vm) }
    }
}

@Stable
private class ShellSelectionCoordinator(
    private val pagerState: PagerState,
    private val scope: CoroutineScope,
) {
    var selectedIndex by mutableIntStateOf(pagerState.currentPage)
        private set
    var isNavigating by mutableStateOf(false)
        private set
    private var generation = 0
    private var activeJob: Job? = null

    fun select(target: Int) {
        if (target !in 0 until pagerState.pageCount) return
        val token = ++generation
        activeJob?.cancel()
        selectedIndex = target
        isNavigating = true
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (pagerState.pageCount == 2) {
                    pagerState.springAnimateToPage(target)
                } else {
                    pagerState.scrollToPage(target)
                }
            } finally {
                if (token == generation) {
                    isNavigating = false
                    selectedIndex = pagerState.currentPage
                    activeJob = null
                }
            }
        }
        activeJob = job
        job.start()
    }

    fun syncFromCurrentPage(currentPage: Int) {
        if (!isNavigating) selectedIndex = currentPage
    }
}

@Composable
private fun rememberShellSelection(pagerState: PagerState): ShellSelectionCoordinator {
    val scope = rememberCoroutineScope()
    val coordinator = remember(pagerState, scope) { ShellSelectionCoordinator(pagerState, scope) }
    LaunchedEffect(pagerState, coordinator) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { coordinator.syncFromCurrentPage(it) }
    }
    return coordinator
}

@Composable
private fun App(vm: RootViewModel) {
    val dark = isSystemInDarkTheme()
    MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        val pagerState = rememberPagerState(pageCount = { 2 })
        val selection = rememberShellSelection(pagerState)
        val powerIcon = remember { MiuixIcons.Symbol.Power.toImageVector() }
        val infoIcon = remember { MiuixIcons.Symbol.Info.toImageVector() }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Box(Modifier.fillMaxWidth()) {
                    FloatingNavigationBar {
                        FloatingNavItem(
                            selected = selection.selectedIndex == 0,
                            onClick = { selection.select(0) },
                            icon = powerIcon,
                            label = "提权",
                        )
                        FloatingNavItem(
                            selected = selection.selectedIndex == 1,
                            onClick = { selection.select(1) },
                            icon = infoIcon,
                            label = "关于",
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MiuixTheme.colorScheme.surface),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                    overscrollEffect = null,
                ) { page ->
                    when (page) {
                        0 -> RootPage(vm)
                        else -> AboutPage()
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
) {
    val tint = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.6f)
    val fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
    Column(
        modifier = Modifier
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Image(
            imageVector = icon,
            contentDescription = label,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(22.dp),
        )
        Text(text = label, color = tint, fontSize = 11.sp, fontWeight = fontWeight)
    }
}

@Composable
private fun RootPage(vm: RootViewModel) {
    val scrollBehavior = MiuixScrollBehavior()
    var showConfirm by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = "谛听提权", scrollBehavior = scrollBehavior)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(vm)
            ManagerCard()
            Button(
                onClick = { vm.check() },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("环境检测", style = MiuixTheme.textStyles.button)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(
                    text = "Shizuku授权",
                    onClick = { vm.requestShizukuPermission() },
                    enabled = !vm.busy && vm.status.binderAlive,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { showConfirm = true },
                    enabled = !vm.busy,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("一键提权", style = MiuixTheme.textStyles.button)
                }
            }
            LogCard(vm)
        }
    }

    ConfirmDialog(
        show = showConfirm,
        managerLabel = KSU_LABEL,
        onDismiss = { showConfirm = false },
        onConfirm = {
            showConfirm = false
            vm.startRoot()
        },
    )
}

@Composable
private fun StatusCard(vm: RootViewModel) {
    val s = vm.status
    val managerLabel = KSU_LABEL
    val headline: String
    val detail: String
    val headlineColor: Color
    when {
        vm.busy -> {
            headline = "正在提权…"
            detail = "漏洞利用正在运行，请保持屏幕常亮，不要操作设备。"
            headlineColor = MiuixTheme.colorScheme.primary
        }
        vm.rooted -> {
            headline = "已提权"
            detail = "临时 root 已生效（$managerLabel）· 仅本次开机有效，重启后消失。"
            headlineColor = MiuixTheme.colorScheme.primary
        }
        !s.binderAlive -> {
            headline = "未提权"
            detail = "Shizuku 未运行。请先通过 ADB 启动 Shizuku，然后打开本应用。"
            headlineColor = MiuixTheme.colorScheme.onSurface
        }
        s.error != null -> {
            headline = "未提权"
            detail = "Shizuku 客户端未附加（${s.error}）。请先通过 ADB 启动 Shizuku，然后重启本应用。"
            headlineColor = MiuixTheme.colorScheme.error
        }
        s.permission == PackageManager.PERMISSION_GRANTED -> {
            headline = "未提权"
            detail = "Shizuku 已就绪 · uid ${s.uid} · API ${s.api} · SELinux ${s.selinux}\n点击「一键提权」开始。"
            headlineColor = MiuixTheme.colorScheme.onSurface
        }
        else -> {
            headline = "未提权"
            detail = "Shizuku 已连接，未授权。请点击「Shizuku授权」并在弹窗中允许。"
            headlineColor = MiuixTheme.colorScheme.error
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(headline, style = MiuixTheme.textStyles.title3, color = headlineColor)
            Text(
                detail,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun ManagerCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Root管理器",
                style = MiuixTheme.textStyles.title4,
            )
            Text(
                text = KSU_LABEL,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun LogCard(vm: RootViewModel) {
    val ctx = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "运行日志",
                    style = MiuixTheme.textStyles.title4,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        text = "复制",
                        onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("diting-log", vm.logText()))
                            Toast.makeText(ctx, "日志已复制", Toast.LENGTH_SHORT).show()
                        },
                        enabled = vm.log.isNotEmpty(),
                    )
                    TextButton(
                        text = "清空",
                        onClick = { vm.clearLog() },
                        enabled = vm.log.isNotEmpty(),
                    )
                }
            }
            if (vm.log.isEmpty()) {
                Text(
                    "暂无日志",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                val listState = rememberLazyListState()
                LaunchedEffect(vm.log.size) {
                    if (vm.log.isNotEmpty()) listState.animateScrollToItem(vm.log.lastIndex)
                }
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                    ) {
                        items(vm.log) { line ->
                            Text(
                                text = line,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurface,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    show: Boolean,
    managerLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val msg = "这会在 diting 上运行内核 UAF 漏洞利用（CVE-2026-99491），并晚加载所选 root 管理器的内核模块。\n\n" +
        "• root 管理器：${managerLabel.ifEmpty { "（未选择）" }}\n" +
        "• 仅内存生效：不写入 boot/system/vendor，重启后消失。\n" +
        "• 堆回收失败可能导致设备 panic/重启。\n" +
        "• 没有自动重试；失败或 SELinux 不是 Enforcing 时请重启并等待 ≥ 60 秒后再试。\n" +
        "• 要求：diting、Enforcing、uptime ≥ 60 秒、Shizuku 通过 ADB 启动。"
    OverlayDialog(
        show = show,
        title = "一键提权",
        summary = msg,
        onDismissRequest = onDismiss,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.weight(1f),
            ) {
                Text("开始提权", style = MiuixTheme.textStyles.button)
            }
        }
    }
}

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    var showLicense by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = "谛听提权", scrollBehavior = scrollBehavior)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LinkCard(
                title = "原作者 GitHub：KrisTHL181",
                subtitle = "原项目项目链接 · github.com/KrisTHL181/diting-temp-root",
                onClick = { openUrl(ctx, ORIGINAL_REPO) },
            )
            LinkCard(
                title = "UI 制作者 GitHub：damnji",
                subtitle = "本项目项目链接 · github.com/damnji/diting-session-only-root",
                onClick = { openUrl(ctx, PROJECT_REPO) },
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
                onClick = { showLicense = true },
            ) {
                Text("开源许可证", style = MiuixTheme.textStyles.title4)
            }
        }
    }

    OverlayDialog(
        show = showLicense,
        title = "开源许可证",
        onDismissRequest = { showLicense = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Text("• 本项目：GPL-2.0-only", style = MiuixTheme.textStyles.body2)
            Text("• CVE-2026-99491 上游研究：GPL-2.0-only / MIT", style = MiuixTheme.textStyles.body2)
            Text("• Miuix UI：Apache-2.0", style = MiuixTheme.textStyles.body2)
            Text("• Shizuku API：Apache-2.0", style = MiuixTheme.textStyles.body2)
            TextButton(
                text = "关闭",
                onClick = { showLicense = false },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LinkCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MiuixTheme.textStyles.title4)
            Text(
                subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

private fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (t: Throwable) {
        Toast.makeText(ctx, "无法打开链接：$t", Toast.LENGTH_SHORT).show()
    }
}
