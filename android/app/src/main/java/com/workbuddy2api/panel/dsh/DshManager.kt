package com.workbuddy2api.panel.dsh

import android.app.Application
import android.net.Uri
import android.util.Log
import com.workbuddy2api.panel.util.DeviceEnv
import com.workbuddy2api.panel.util.HostLog
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * DSH（DeepSeek Harness）内核 —— 独立 Node 进程管理。
 *
 * 架构：
 *  - node 二进制与其依赖库随 APK 打包进 jniLibs（libdshnode.so 等，Android 10+ 唯一合法 exec 位）；
 *  - 内核树（dshroot/dshhome/bin/runtime-etc）在 assets/payload-dsh.zip，首次启动解压到
 *    filesDir/dsh（0.3.0 起约 16k 个文件）；
 *  - 以独立进程运行 
ode bin.js web --host 127.0.0.1 --port P --no-open`，
 *    从进程输出解析一次性 token URL 供 WebView 使用；
 *  - 模型提供方由用户在 DSH 控制台里配置为本地网关（http://127.0.0.1:7863/v1）。
 */
class DshManager private constructor(private val app: Application) {

    companion object {
        private const val TAG = "WbDsh"
        private const val PORT_START = 8300
        private const val PORT_TRIES = 10
        private const val EXTRACTED_MARK = ".extracted"
        /** 已装内核版本标记（写在 kernel 根）；payload 换代时据此重建内核树。 */
        private const val KERNEL_VERSION_FILE = ".kernel-version"
        /** 读不到 payload 清单时的兜底版本，随内置 payload 一起改。 */
        private const val KERNEL_FALLBACK_VERSION = "0.3.0-rc.2"
        private const val PAYLOAD_MANIFEST = "PAYLOAD-MANIFEST.json"
        private const val KEY_PAYLOAD_STAMP = "payload_update_time"
        private const val KEY_PAYLOAD_VERSION = "payload_kernel_version"
        private const val PID_FILE = "dsh-node.pid"
        private val TOKEN_URL = Pattern.compile("http://127\\.0\\.0\\.1:\\d+/\\?token=[A-Za-z0-9_\\-]+")

        @Volatile private var instance: DshManager? = null
        fun get(context: Context): DshManager =
            instance ?: synchronized(this) {
                instance ?: DshManager(context.applicationContext as Application).also { instance = it }
            }
    }

    /** 运行状态。url 为带一次性 token 的控制台地址。 */
    sealed interface State {
        data object Stopped : State
        data class Extracting(val entries: Int) : State
        data class Starting(val message: String) : State
        data class Running(val url: String) : State
        data class Failed(val message: String) : State
    }

    private val mutex = Mutex()
    private val _state = MutableStateFlow<State>(State.Stopped)

    /** 内核进程的生命周期不跟 UI 走：启动/重启都跑在这里，页面离开也不会被取消。 */
    private val bg = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 后台启动（界面调用它，Composable 离开组合也不会中断启动）。 */
    fun startAsync(): Job = bg.launch { runCatching { start() } }

    fun restartAsync(): Job = bg.launch { runCatching { restart() } }

    fun startSafeModeAsync(): Job = bg.launch { runCatching { startSafeMode() } }
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile private var process: Process? = null
    @Volatile private var tokenUrl: String? = null
    @Volatile private var tokenConsumed: Boolean = false
    /** 复用了已有内核时记下它的 pid（此时 `process` 为 null）。pid=0 表示看得见端口但认不出进程。 */
    @Volatile private var reusedPid: Int? = null
    /**
     * 用户主动「重启」但旧内核杀不掉（比如 root 起的，跨 uid 会 EPERM）时置位一次：
     * 下一次 [doStart] 跳过复用、强制起新进程。否则重启按钮会一直复用到同一个内核，
     * 表现为「点了重启没反应」。
     */
    @Volatile private var skipReuseOnce = false

    /** payload 期望的内核版本（进程内只算一次；跨进程按 APK 更新时间缓存）。 */
    @Volatile private var payloadKernelVersion: String? = null

    /**
     * 只读内核树（dshroot / bin）根目录。
     *
     * 拿到「所有文件访问」时外置到 /storage/emulated/0/WorkBuddy/dsh，省内部存储；
     * 否则退回内部 filesDir/dsh-kernel。
     */
    fun kernelDir(): File {
        val internal = File(app.filesDir, "dsh-kernel")
        if (!StorageAccess.hasAllFilesAccess(app)) return internal.apply { mkdirs() }
        val shared = File(File(StorageAccess.sharedRoot(), StorageAccess.sharedWorkspaceName()), "dsh")
        if (runCatching { shared.mkdirs() }.isSuccess || shared.isDirectory) return shared
        return internal.apply { mkdirs() }
    }

    /**
     * 用户态目录（dshhome / runtime / 凭证 / 日志）——必须留在内部存储：
     * DSH 的 credentials-local 会 chmod 600，而 /sdcard 的 FUSE 不支持 chmod/所有权。
     */
    fun homeDir(): File = File(app.filesDir, "dsh-home").apply { mkdirs() }

    /** 内核树位置（设置页展示用）。 */
    fun kernelRootPath(): String = kernelDir().absolutePath

    /** 内核树是否位于共享存储。 */
    fun kernelOnSharedStorage(): Boolean =
        kernelDir().absolutePath.startsWith(StorageAccess.sharedRoot().absolutePath)
    fun logFile(): File = File(app.filesDir, "dsh-web.log")
    fun isRunning(): Boolean = _state.value is State.Running && currentPid() != null

    /** WebView 应该加载的地址：token 未消费用带 token 的一次性 URL，消费后走 cookie 会话的 base URL。 */
    fun webUrl(): String? {
        val url = tokenUrl ?: return null
        val base = url.substringBefore("/?")
        return if (tokenConsumed) base else url
    }

    fun baseUrl(): String? = tokenUrl?.substringBefore("/?")

    /** 页面成功加载后调用：token 已换到 cookie，后续不要再访问一次性 URL。 */
    fun markTokenConsumed() {
        tokenConsumed = true
        // 页面已经连上这个内核 → 此刻才是清理多余内核的安全时机（issue #6 建议 2/4）。
        // 启动阶段绝不杀：会把页面正在等的那个杀掉，触发「启动失败」循环。
        bg.launch { runCatching { cleanupStaleKernels() } }
    }

    /**
     * 页面就绪后收敛到单实例：杀掉除当前内核以外的所有 DSH 实例。
     *
     * 只保留 `process` 这个（本实例拉起、页面正连着的）。复用场景下 `process == null`，
     * 此时保留的 pid 是复用时记下的 [reusedPid]。
     */
    /**
     * 收敛到单实例：只清理**本进程可见的其它内核子进程**。
     *
     * 注意 `hidepid` 下 App 看不到非子进程的内核（见 [KernelInstances] 类注释），
     * 所以这里能做的只是「同一个 App 进程里多起出来的那一个」——真正的双内核防线
     * 是 [doStart] 开头「探到已有内核就不起第二个」。
     */
    private fun cleanupStaleKernels() {
        val keepPid = currentPid() ?: return
        val stale = KernelInstances.list(excludePid = keepPid)
        if (stale.isEmpty()) return
        HostLog.w(
            TAG,
            "收敛到单实例：保留 pid=$keepPid，清理 ${stale.size} 个多余内核：" +
                stale.joinToString { "pid=${it.pid} port=${it.port} logs=${it.openSessionLogs}" },
        )
        stale.forEach { KernelInstances.kill(it.pid) }
    }

    /** 当前内核的 pid：优先 `Process.pid`，拿不到退回 pid 文件/复用记录。 */
    private fun currentPid(): Int? {
        process?.let { p -> pidOf(p)?.let { return it } }
        reusedPid?.let { if (KernelInstances.alive(it)) return it }
        val fromFile = runCatching { File(app.filesDir, PID_FILE).readText().trim().toInt() }.getOrNull()
        if (fromFile != null && KernelInstances.alive(fromFile)) return fromFile
        return null
    }

    private fun pidOf(p: Process): Int? {
        val pid = runCatching {
            val m = Process::class.java.getMethod("pid")
            (m.invoke(p) as? Long) ?: -1L
        }.getOrDefault(-1L)
        return if (pid > 0) pid.toInt() else null
    }

    /** 已解压标记（含条目数与耗时），null 表示首启还需解压。 */
    fun extractedInfo(): String? = File(kernelDir(), EXTRACTED_MARK).takeIf { it.isFile }?.readText()

    suspend fun start(): State = mutex.withLock {
        val cur = _state.value
        // 复用场景下 process 为 null 但内核活着（reusedPid）；只要有一个在就是 Running。
        if (cur is State.Running && (process != null || reusedPid?.let { KernelInstances.alive(it) } == true)) {
            return@withLock cur
        }
        val result = try {
            withContext(NonCancellable + Dispatchers.IO) { doStart() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            State.Failed(e.message?.takeIf { it.isNotBlank() } ?: "DSH 启动异常")
        }
        if (result is State.Failed) bumpFailure(result.message) else resetFailures()
        _state.value = result
        result
    }

    private fun doStart(): State {
        if (!DeviceEnv.supportsDsh()) {
            return State.Failed(
                "当前设备架构为 ${DeviceEnv.abiSummary()}：内置 Node 运行时只提供 arm64，" +
                    "DSH 内核不可用；网关与原生助手仍可正常使用。",
            )
        }
        // ── 单实例检查（issue #6）──────────────────────────────────────────────
        // App 进程重启后旧内核往往还活着（Android 10 没有 phantom-process 机制），
        // 再起一个就是双内核：端口顺延 8300→8301，两边同时往同一份 session 日志追加
        // zstd 帧 → 历史损坏（corrupt Zstandard session log）。
        // 所以：只要探到已有内核，就**绝不起第二个**。
        val pidFromFile = runCatching { File(app.filesDir, PID_FILE).readText().trim().toInt() }.getOrNull() ?: 0
        val running = if (skipReuseOnce) {
            skipReuseOnce = false
            HostLog.w(TAG, "用户主动重启且旧内核不可结束，本次跳过复用、强制起新进程")
            null
        } else {
            runCatching { KernelInstances.findRunning(pidFromFile) }.getOrNull()
        }
        HostLog.i(
            TAG,
            "单实例检查：pidFromFile=$pidFromFile 探测到=" +
                (running?.let { "pid=${it.pid}/port=${it.port}" } ?: "无") +
                " (" + KernelInstances.diagnose() + ")",
        )
        if (running != null) {
            reusedPid = running.pid.takeIf { it > 0 }
            tokenUrl = "http://127.0.0.1:${running.port}"
            // 不是本实例起的，没有一次性 token 可用 → 交给已建立的 cookie 会话。
            tokenConsumed = true
            runCatching { rememberPidFile(running.pid) }
            return State.Running(tokenUrl!!)
        }
        reusedPid = null
        runCatching { File(app.filesDir, PID_FILE).delete() }
        val kernel = kernelDir()
        val home = homeDir()
        ensureLayout(kernel, home)
        // 旧 profile 里可变 GitHub tarball 依赖会让 pnpm 报 MISSING_TARBALL_INTEGRITY，
        // 导致 Plugins 页/宿主社区插件安装全部失败；启动时做一次 vendoring 修复。
        runCatching { KernelCompat.repairMutableTarballDeps(home) }
        // 宿主回环桥（插件发通知等）；失败不影响内核启动
        runCatching { LocalBridge.start(app) }
        // 内核命令 notify（走回环桥发通知）；清掉旧版本尝试过的插件登记
        val notifyScript = runCatching { NotifyCli.ensure(app, home) }.getOrNull()
        ensureBinShims(home)
        // 内核 bin/ 里那套 Termux 的 pnpm/npm（在 /sdcard 上不可执行）会污染 PATH 解析，删掉
        runCatching { for (n in listOf("pnpm", "pnpx", "npm", "npx")) File(kernel, "bin/" + n).delete() }
        // profile 的 pnpm 元数据和内置 pnpm 版本对齐，否则 DSH 自己的插件安装会报 UNEXPECTED_STORE
        runCatching { PluginInstaller.alignStoreDir(app, home) }
        InstalledPlugins.removeById(app, NotifyPlugin.ID)
        // 内置移动端插件：wb_sh / wb_env / wb_shizuku / wb_notify + Android 环境手册。
        // 写进 profile 的 node_modules（DSH 用 profile 作 baseUrl 解析 insert 里的包名），
        // 并登记到 InstalledPlugins —— syncManagedPatch 会把 insert 行写进 cordis.patch.yml。
        if (MobilePlugin.ensure(app, home)) {
            InstalledPlugins.add(app, MobilePlugin.ID, MobilePlugin.PACKAGE)
        }
        // 以磁盘为准：包已被卸载（或安装失败）的登记项直接丢弃，避免 patch 里留下无法 import 的条目
        runCatching {
            val prof = File(home, "dshhome/profiles/web/node_modules")
            val all = InstalledPlugins.list(app)
            all
                .filter { !File(prof, it.packageName.replace("/", File.separator)).isDirectory }
                .forEach { InstalledPlugins.remove(app, it.packageName) }
        }
        syncManagedPatch(home)
        // 0.3.0 内核兼容兜底：旧 dsh-purge preset 里失效的 list-agents 行会让
        // `unrestricted` 注册失败、新建会话直接报 agent-preset/not-found；同时把
        // DSH 的本地网关 baseURL 对齐到实际端口，避免网关端口顺延后对话 Connection error。
        runCatching { KernelCompat.apply(home, expectedKernelVersion()) }
        runCatching { KernelCompat.syncGatewayBaseUrl(app, home) }
        val replayed = runCatching { UserPatches.replay(kernel, home) }.getOrDefault(0)
        val node = File(app.applicationInfo.nativeLibraryDir, "libdshnode.so")
        val binjs = File(kernel, "dshroot/lib/node_modules/@deepseek-ai/dsh/lib/bin.js")
        if (!node.isFile) return State.Failed("未找到 node（libdshnode.so），请重新安装 APK")
        if (!binjs.isFile) return State.Failed("内核树不完整（缺少 bin.js），请清除应用数据重试")
        runCatching { ensurePnpmRuntime(home, node) }

        val log = logFile()
        rotateLogIfNeeded(log)
        val port = pickPort()
        val logOffset = if (log.isFile) log.length() else 0L
        log.appendText("\n===== ${java.time.OffsetDateTime.now()} 启动 DSH（端口 $port） =====\n")

        val pb = ProcessBuilder(
            node.absolutePath, "--expose-internals", binjs.absolutePath,
            "web", "--host", "127.0.0.1", "--port", port.toString(), "--no-open",
        )
        pb.directory(home)
        pb.redirectErrorStream(true)
        val env = pb.environment()
        env["LD_LIBRARY_PATH"] = app.applicationInfo.nativeLibraryDir
        env["HOME"] = app.filesDir.absolutePath
        env["DSH_HOME"] = File(home, "dshhome").absolutePath
        env["DSH_WORKSPACE"] = workspaceDir().absolutePath
        env["TMPDIR"] = app.cacheDir.absolutePath
        env["TERM"] = "xterm"
        env["SHELL"] = "/system/bin/sh"
        env["WB_BRIDGE_TOKEN"] = LocalBridge.token(app)
        notifyScript?.let { env["WB_NOTIFY"] = it.absolutePath }
        env["PREFIX"] = File(home, "toolchain/usr").absolutePath
        env["GIT_EXEC_PATH"] = File(home, "toolchain/usr/libexec/git-core").absolutePath
        env["GIT_TEMPLATE_DIR"] = File(home, "toolchain/usr/share/git-core/templates").absolutePath
        env["WB_NODE"] = node.absolutePath
        env["WB_TOOLCHAIN_BIN"] = File(home, "toolchain/usr/bin").absolutePath
        env["WB_TOOLS_BIN"] = File(home, "tools/node_modules/.bin").absolutePath
        env["WB_DSH_HOME"] = home.absolutePath
        env["PATH"] = listOf(
            // home/bin 必须在最前：里面的 pnpm/npm/node/工具链快捷方式都是指向 jniLibs 启动器的符号链接
            File(home, "bin").absolutePath,
            File(home, "tools/node_modules/.bin").absolutePath,
            File(home, "toolchain/usr/bin").absolutePath,
            File(kernel, "bin").absolutePath,
            app.applicationInfo.nativeLibraryDir,
            "/system/bin", "/system/xbin",
        ).joinToString(":")
        // 优先用系统证书合成的 bundle（企业代理/自签 CA 可用），其次 payload 自带的 Mozilla 根证书。
        val sysCa = SystemCaBundle.ensure(app, File(home, "runtime/etc"))
        env["SSL_CERT_FILE"] = sysCa?.absolutePath
            ?: File(home, "runtime/etc/cacert.pem").takeIf { it.isFile }?.absolutePath
            ?: File(app.filesDir, "gateway/cacert.pem").takeIf { it.isFile }?.absolutePath
            ?: ""
        // 扩展中心工具链：部分二进制把前缀编译进去了，只能靠环境变量覆盖
        val tusr = File(home, "toolchain/usr")
        File(tusr, "etc/tls/cert.pem").takeIf { it.isFile }?.let {
            env["GIT_SSL_CAINFO"] = it.absolutePath
            env["CURL_CA_BUNDLE"] = it.absolutePath
            env["SSL_CERT_FILE"] = it.absolutePath
        }
        if (File(tusr, "lib/python3.14").isDirectory) env["PYTHONHOME"] = tusr.absolutePath
        env["OPENSSL_CONF"] = File(home, "runtime/etc/openssl.cnf").absolutePath
        env["GIT_CONFIG_NOSYSTEM"] = "1"
        env["GIT_PAGER"] = "cat"

        val p = try {
            pb.start()
        } catch (e: Exception) {
            return State.Failed("无法启动 node 进程：${e.message ?: e.javaClass.simpleName}")
        }
        process = p
        rememberPid(p)
        pumpLog(p, log)

        // 健康检查：等 token URL 打印 + HTTP 响应
        val deadline = System.currentTimeMillis() + 45_000
        var url: String? = null
        while (System.currentTimeMillis() < deadline) {
            if (!p.aliveCompat()) {
                val tail = logTail(24)
                process = null
                return State.Failed("DSH 进程退出：\n$tail")
            }
            if (url == null) url = findTokenUrl(logOffset)
            if (url != null && ping(port)) break
            Thread.sleep(400)
        }
        val finalUrl = url ?: findTokenUrl(logOffset)
            ?: return State.Failed("未取得 DSH 控制台地址（token 超时）：\n${logTail(24)}")
        tokenUrl = finalUrl
        tokenConsumed = false
        // 新内核已经就绪（token 到手 + 端口可达）→ 此刻收敛到单实例是安全的。
        // 不能只靠页面的 onPageFinished：内核重启后 WebView 往往不重载，那个回调不会再来
        // （真机实测：重启内核后旧的多余内核一直活着）。
        runCatching { cleanupStaleKernels() }
        return State.Running(finalUrl)
    }

    fun stop() {
        val p = process
        process = null
        if (p != null) {
            runCatching {
                p.destroy()
                if (!p.waitForCompat(4_000)) p.destroyForciblyCompat()
            }
        }
        // 复用来的内核没有 Process 句柄，按 pid 结束；否则 restart() 会再次复用它，永远换不掉。
        val reused = reusedPid
        val wasReused = tokenUrl != null && p == null
        reusedPid = null
        if (reused != null && reused > 0 && KernelInstances.alive(reused)) {
            if (!KernelInstances.kill(reused)) {
                // 跨 uid（root 手动起的）杀不掉：下次启动别复用，让用户的重启真正生效。
                skipReuseOnce = true
                HostLog.w(TAG, "内核 pid=$reused 结束失败（多半是 root 起的），下次启动将强制起新进程")
            }
        } else if (wasReused && reused == null) {
            // 只知道端口、认不出进程（hidepid 挡住了 pid）→ 同样杀不掉。
            skipReuseOnce = true
            HostLog.w(TAG, "复用的内核认不出 pid，无法结束；下次启动将强制起新进程")
        }
        runCatching { File(app.filesDir, PID_FILE).delete() }
        _state.value = State.Stopped
    }

    suspend fun restart(): State {
        stop()
        Thread.sleep(400)
        return start()
    }

    /** 宿主侧日志（内核单实例 / 键盘避让 / 渲染进程），见 [HostLog]。 */
    fun hostLogTail(maxLines: Int = 120): String = HostLog.tail(maxLines)

    fun logTail(maxLines: Int = 120): String {
        val f = logFile()
        if (!f.isFile) return ""
        return runCatching {
            val len = f.length()
            val start = (len - 96 * 1024).coerceAtLeast(0)
            val bytes = ByteArray((len - start).toInt())
            java.io.RandomAccessFile(f, "r").use { raf ->
                raf.seek(start); raf.readFully(bytes)
            }
            String(bytes, Charsets.UTF_8).lineSequence()
                .filter { it.isNotBlank() }.toList().takeLast(maxLines).joinToString("\n")
        }.getOrDefault("")
    }

    /** AI 工作区（bash/文件工具的 cwd），放应用专属外部目录，卸载可清、用户可见。 */
    /**
     * AI 工作区（bash / 文件工具的 cwd）。
     *
     * 拿到「所有文件访问」后优先用共享存储 /storage/emulated/0/WorkBuddy，
     * DSH 的工具就能直接检索、读写手机文件；未授权时退回应用专属外部目录。
     */
    fun workspaceDir(): File {
        if (StorageAccess.hasAllFilesAccess(app)) {
            val shared = File(File(StorageAccess.sharedRoot(), StorageAccess.sharedWorkspaceName()), "workspace")
            if (runCatching { shared.mkdirs() }.isSuccess || shared.isDirectory) return shared
        }
        return File(app.getExternalFilesDir(null) ?: app.filesDir, "workspace").apply { mkdirs() }
    }


    /** 记录 node 进程 pid，供下次启动时清理孤儿进程（同 uid 可直接 kill）。 */
    private fun rememberPid(p: Process) {
        val pid = pidOf(p)
        if (pid != null) {
            rememberPidFile(pid)
        } else {
            // 反射拿不到 pid（API 30+ 部分 ROM 已失效；issue #6 用户实测 Android 17 拿不到、
            // Android 10 拿得到）：先读 /proc/self/task/<tid>/children —— 这条路与 hidepid 无关，
            // 本进程刚 fork 出来的子进程一定在里面；再退回扫 /proc 可见进程取最新那个。
            val found = KernelInstances.newestKernelChild().takeIf { it > 0 }
                ?: KernelInstances.list().maxByOrNull { it.pid }?.pid
            if (found != null) rememberPidFile(found) else HostLog.w(TAG, "内核 pid 认不出来，pid 文件本次未写")
        }
    }

    private fun rememberPidFile(pid: Int) {
        runCatching { File(app.filesDir, PID_FILE).writeText(pid.toString()) }
    }

    // ───────────────────────── P2：插件开关 / 安全模式 / 备份 / 我的补丁 ─────────────────────────

    private fun statePrefs() = app.getSharedPreferences("wb_dsh_state", android.content.Context.MODE_PRIVATE)

    private fun bumpFailure(message: String) {
        val p = statePrefs()
        val count = p.getInt("fail_count", 0) + 1
        p.edit().putInt("fail_count", count).putString("last_error", message.take(2000)).apply()
    }

    private fun resetFailures() {
        statePrefs().edit().putInt("fail_count", 0).remove("last_error").apply()
    }

    /** 连续启动失败次数与最后一次错误（供 UI 提示安全模式）。 */
    fun failureInfo(): Pair<Int, String> {
        val p = statePrefs()
        return p.getInt("fail_count", 0) to p.getString("last_error", "").orEmpty()
    }

    /**
     * 安全模式：把 profile 用户层整体旁置、用出厂 profile 启动。
     * 会话/凭证（dshhome 下其它文件）保持不动。
     */
    suspend fun startSafeMode(): State = mutex.withLock {
        val home = homeDir()
        val profiles = File(home, "dshhome/profiles")
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
            .format(java.util.Date())
        runCatching {
            if (profiles.isDirectory) {
                profiles.copyRecursively(File(home, "dshhome/profiles.bak-$stamp"), overwrite = true)
                profiles.deleteRecursively()
            }
            restoreProfileFromPayload(File(home, "dshhome/profiles"))
        }
        resetFailures()
        val result = try {
            withContext(NonCancellable + Dispatchers.IO) { doStart() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            State.Failed(e.message?.takeIf { it.isNotBlank() } ?: "DSH 安全模式启动异常")
        }
        if (result is State.Failed) bumpFailure(result.message)
        _state.value = result
        result
    }

    /** 从 payload 重新解压 dshhome/profiles 子树（出厂配置）。 */
    private fun restoreProfileFromPayload(dest: File) {
        java.util.zip.ZipInputStream(app.assets.open("payload-dsh.zip")).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (!e.name.startsWith("dshhome/profiles/")) { zin.closeEntry(); continue }
                val f = File(dest, e.name.removePrefix("dshhome/profiles/"))
                if (!f.canonicalPath.startsWith(dest.canonicalPath)) { zin.closeEntry(); continue }
                if (e.isDirectory) {
                    f.mkdirs()
                } else {
                    f.parentFile?.mkdirs()
                    java.io.FileOutputStream(f).use { zin.copyTo(it) }
                }
                zin.closeEntry()
            }
        }
    }

    fun plugins(): List<DshPlugins.Plugin> =
        runCatching { DshPlugins.scan(app, kernelDir(), homeDir()) }.getOrDefault(emptyList())

    fun setPluginDisabled(id: String, disabled: Boolean) = DshPlugins.setUserDisabled(app, id, disabled)

    fun myPatchCount(): Int = runCatching { UserPatches.patchCount(homeDir()) }.getOrDefault(0)

    /** 把当前内核树的用户改动保存为补丁，返回保存文件数。 */
    fun saveMyPatches(): Int = runCatching { UserPatches.capture(kernelDir(), homeDir()) }.getOrDefault(0)

    /** 清空我的补丁，并让内核树下次启动重新解压（回出厂）。 */
    fun clearMyPatches() = runCatching { UserPatches.clear(homeDir(), kernelDir()) }

    /** 应用更新后 nativeLibraryDir 会变，启动时刷新一次 home/bin 的符号链接。 */
    fun refreshBinShims() {
        runCatching { ensureBinShims(homeDir()) }
    }

    fun toolchainInstalled(id: String): Boolean = Toolchain.installed(homeDir(), id)

    fun toolchainInstalledIds(): List<String> = Toolchain.installedIds(homeDir())

    suspend fun installToolchain(id: String, onLog: (String) -> Unit = {}): Toolchain.Result {
        val r = Toolchain.install(app, homeDir(), id, app.cacheDir, onLog)
        if (r.ok) runCatching { ensureBinShims(homeDir()) }
        return r
    }

    fun uninstallToolchain(id: String): Toolchain.Result = Toolchain.uninstall(homeDir(), id)

    fun npmAvailable(): Boolean = PluginInstaller.npmAvailable(app, homeDir())

    fun pluginInstalled(pkg: String): Boolean = PluginInstaller.pluginInstalled(homeDir(), pkg)

    suspend fun installPlugin(pkg: String): PluginInstaller.Result {
        val r = PluginInstaller.plugin(app, homeDir(), pkg, "install")
        if (r.ok) {
            InstalledPlugins.add(app, pkg.substringAfterLast('/'), pkg)
            syncManagedPatch(homeDir())
        }
        return r
    }

    suspend fun uninstallPlugin(pkg: String): PluginInstaller.Result {
        val r = PluginInstaller.plugin(app, homeDir(), pkg, "uninstall")
        // 即使 pnpm 报错（例如包已不在 dependencies 里）也要清登记，否则 patch 会残留
        InstalledPlugins.remove(app, pkg)
        syncManagedPatch(homeDir())
        return r
    }

    fun toolInstalled(pkg: String): Boolean = PluginInstaller.toolInstalled(homeDir(), pkg)

    suspend fun installTool(pkg: String): PluginInstaller.Result =
        PluginInstaller.tool(app, homeDir(), pkg, "install")

    suspend fun uninstallTool(pkg: String): PluginInstaller.Result =
        PluginInstaller.tool(app, homeDir(), pkg, "uninstall")

    fun exportBackup(uri: Uri): Result<DshBackup.ExportResult> =
        DshBackup.export(app, homeDir(), uri)

    fun importBackup(uri: Uri): Result<DshBackup.ImportResult> =
        DshBackup.import(app, homeDir(), uri)
    /**
     * 在 home/bin 里创建 pnpm / npm / node 的符号链接，指向 jniLibs 里的 ELF 启动器。
     *
     * 为什么需要：App 数据目录里的脚本无法 exec（SELinux），而 DSH 插件安装是
     * `spawn("pnpm")`；符号链接指向 nativeLibraryDir 的可执行文件（标签允许 exec），
     * 启动器再按 argv[0] 决定跑 pnpm.cjs / npm-cli.js。
     */
    /** 首次启动时用内置 npm 装一个与应用前缀无关的 pnpm（payload 自带的 pnpm 硬编码 Termux 前缀）。 */
    private fun ensurePnpmRuntime(home: File, node: File) {
        // 已内置纯 JS 的 pnpm（payload: pnpm10/），不需要联网安装
        if (File(home, "pnpm10/bin/pnpm.cjs").isFile) return
        val entry = File(home, "pnpmjs/node_modules/pnpm/bin/pnpm.cjs")
        // pnpm>=9 会拉原生 @pnpm/exe（应用数据目录不可 exec），只认纯 JS 的 pnpm 10
        if (entry.isFile) return
        runCatching { File(home, "pnpmjs").deleteRecursively() }
        Thread({
            runCatching {
                val npmCli = File(home, "npm/bin/npm-cli.js")
                if (!npmCli.isFile) return@runCatching
                val pb = ProcessBuilder(
                    node.absolutePath, npmCli.absolutePath, "install", "pnpm@10",
                    "--prefix", File(home, "pnpmjs").absolutePath,
                    "--registry=https://registry.npmmirror.com",
                    "--omit=optional", "--ignore-scripts", "--no-audit", "--no-fund", "--loglevel=error",
                )
                pb.directory(home)
                pb.redirectErrorStream(true)
                val e = pb.environment()
                e["PATH"] = listOf(File(home, "bin").absolutePath, app.applicationInfo.nativeLibraryDir, "/system/bin").joinToString(":")
                e["HOME"] = app.filesDir.absolutePath
                e["LD_LIBRARY_PATH"] = app.applicationInfo.nativeLibraryDir
                e["WB_NODE"] = node.absolutePath
                e["WB_DSH_HOME"] = home.absolutePath
                e["npm_config_cache"] = File(home, "npm-cache").absolutePath
                val p = pb.start()
                val out = p.inputStream.bufferedReader().readText()
                p.waitForCompat(180_000)
                logFile().appendText("\n[pnpm] install exit=${runCatching { p.exitValue() }.getOrDefault(-1)}\n" + out.takeLast(1200) + "\n")
            }
        }, "wb-pnpm-bootstrap").apply { isDaemon = true; start() }
    }

    private fun ensureBinShims(home: File) {
        runCatching {
            val bin = File(home, "bin").apply { mkdirs() }
            val shim = File(app.applicationInfo.nativeLibraryDir, "libwbnode_shim.so")
            if (!shim.isFile) return
            // 工具链里的每个命令也建链接：应用进程无法直接 exec files/ 下的二进制，
            // 由启动器用 linker64 加载（见 android/dsh/shim.c）。
            for (dir in listOf(File(home, "toolchain/usr/bin"), File(home, "tools/node_modules/.bin"))) {
                val names = dir.list() ?: continue
                for (n in names) {
                    if (n == "node" || n == "npm" || n == "pnpm") continue
                    val target = File(dir, n)
                    if (!target.isFile) continue
                    val link = File(bin, n)
                    runCatching { link.delete() }
                    runCatching { android.system.Os.symlink(shim.absolutePath, link.absolutePath) }
                }
            }
            // bash / sh：Android 只有 mksh，官方 bash 工具执行的是 spawn("bash", ...)，
            // 这里让 PATH 里的 bash 落到启动器，由它 exec /system/bin/sh（见 shim.c）。
            for (name in listOf("pnpm", "npm", "node", "bash", "sh")) {
                val link = File(bin, name)
                // 每次启动重建：应用更新后 nativeLibraryDir 路径会变，旧链接会失效
                runCatching { link.delete() }
                runCatching { android.system.Os.symlink(shim.absolutePath, link.absolutePath) }
            }
        }
    }
    private fun pickPort(): Int {
        for (i in 0 until PORT_TRIES) {
            val port = PORT_START + i
            val free = runCatching {
                java.net.ServerSocket(port, 4, java.net.InetAddress.getByName("127.0.0.1")).use { true }
            }.getOrDefault(false)
            if (free) return port
        }
        return PORT_START
    }


    /** cordis.patch.yml 由本 App 托管：内置策略 + 用户插件开关，每次启动重写。 */
    private fun syncManagedPatch(home: File) {
        runCatching { DshPlugins.writePatch(app, home) }
    }

    /** 解压范围：全量 / 只内核树（dshroot + bin）/ 只用户态（其余，含根清单）。 */
    private enum class ExtractScope { ALL, KERNEL, HOME }

    /** 已记录的内核版本；没有标记（首装，或 0.3 之前的老装）返回空串。 */
    private fun recordedKernelVersion(kernel: File): String =
        runCatching {
            File(kernel, KERNEL_VERSION_FILE).takeIf { it.isFile }?.readText()?.trim()
        }.getOrNull().orEmpty()

    /** payload 里登记的内核版本（读不到返回空串）。顺序跳条目会把前置条目解压一遍，所以只在上层缓存后调用。 */
    private fun readPayloadKernelVersion(): String = runCatching {
        java.util.zip.ZipInputStream(app.assets.open("payload-dsh.zip")).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (!e.isDirectory && e.name.equals(PAYLOAD_MANIFEST, ignoreCase = true)) {
                    return@use runCatching {
                        org.json.JSONObject(zin.readBytes().toString(Charsets.UTF_8))
                            .optString("kernel").trim()
                    }.getOrDefault("")
                }
                zin.closeEntry()
            }
            ""
        }
    }.getOrDefault("")

    /**
     * 本 App 内置 payload 的内核版本（`PAYLOAD-MANIFEST.json` 的 `kernel`）。
     *
     * 读 zip 要把清单之前的所有条目过一遍（清单在最后），耗时不可忽略，
     * 所以按「APK 更新时间」缓存：一次安装/更新只读一次；读不到退回 [KERNEL_FALLBACK_VERSION]。
     */
    private fun expectedKernelVersion(): String {
        payloadKernelVersion?.let { return it }
        val prefs = statePrefs()
        val stamp = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        }.getOrDefault(-1L)
        val cached = prefs.getString(KEY_PAYLOAD_VERSION, null)
        if (!cached.isNullOrBlank() && stamp != -1L && prefs.getLong(KEY_PAYLOAD_STAMP, -1L) == stamp) {
            payloadKernelVersion = cached
            return cached
        }
        val version = readPayloadKernelVersion().ifBlank { KERNEL_FALLBACK_VERSION }
        if (stamp != -1L) {
            prefs.edit().putString(KEY_PAYLOAD_VERSION, version).putLong(KEY_PAYLOAD_STAMP, stamp).apply()
        }
        payloadKernelVersion = version
        return version
    }

    /**
     * 解压内置 payload，按内容分流：
     * dshroot/ 与 bin/ 进只读内核树（可能在外置存储），其余（dshhome/runtime/pnpm10/根清单）进内部 home。
     *
     * [scope] 指定只写哪一侧：内核换版时只解压内核侧，绝不覆盖 home 里的用户数据（dshhome 的
     * profile / 凭证 / 会话，以及 pnpm/npm 运行时）。
     */
    private fun extractPayload(kernel: File, home: File, scope: ExtractScope = ExtractScope.ALL): Int {
        var n = 0
        java.util.zip.ZipInputStream(app.assets.open("payload-dsh.zip")).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                val isKernel = e.name.startsWith("dshroot/") || e.name.startsWith("bin/")
                // 根清单很小，任何 scope 都同步一份到 home（诊断与迁移判断用）
                val isManifest = e.name.equals(PAYLOAD_MANIFEST, ignoreCase = true)
                if (scope == ExtractScope.KERNEL && !isKernel && !isManifest) { zin.closeEntry(); continue }
                if (scope == ExtractScope.HOME && isKernel) { zin.closeEntry(); continue }
                val base = if (isKernel) kernel else home
                val f = File(base, e.name)
                val clean = f.canonicalPath.startsWith(base.canonicalPath)
                if (!clean) { zin.closeEntry(); continue }   // 防路径穿越
                if (e.isDirectory) {
                    f.mkdirs()
                } else {
                    f.parentFile?.mkdirs()
                    java.io.FileOutputStream(f).use { zin.copyTo(it) }
                }
                zin.closeEntry()
                n++
            }
        }
        return n
    }

    /**
     * 增量补齐 payload 里的可选组件（如内置 pnpm10）。
     * 老版本升级后 .extracted 标记还在，全量重解压会覆盖用户 dshhome 数据，所以这里只补缺失的目录。
     */
    private fun ensureExtraPayload(home: File) {
        if (File(home, "pnpm10/bin/pnpm.cjs").isFile) return
        runCatching {
            java.util.zip.ZipInputStream(app.assets.open("payload-dsh.zip")).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (!e.name.startsWith("pnpm10/")) { zin.closeEntry(); continue }
                    val f = File(home, e.name)
                    if (e.isDirectory) f.mkdirs() else {
                        f.parentFile?.mkdirs()
                        java.io.FileOutputStream(f).use { zin.copyTo(it) }
                    }
                    zin.closeEntry()
                }
            }
        }
    }

    /** 确保内核树/用户态目录就位：拆分迁移旧合并树、清掉残留、内核换版重建、缺文件则解压。 */
    private fun ensureLayout(kernel: File, home: File) {
        val kernelMark = File(kernel, EXTRACTED_MARK)
        val homeMark = File(home, EXTRACTED_MARK)
        val expectedVersion = expectedKernelVersion()

        // 1) 旧版「合并树」filesDir/dsh → 拆分到 kernel/home
        val legacy = File(app.filesDir, "dsh")
        if (legacy.isDirectory && File(legacy, EXTRACTED_MARK).isFile) {
            _state.value = State.Extracting(0)
            moveInto(File(legacy, "dshroot"), File(kernel, "dshroot"))
            moveInto(File(legacy, "bin"), File(kernel, "bin"))
            moveInto(File(legacy, "runtime"), File(home, "runtime"))
            moveInto(File(legacy, "dshhome"), File(home, "dshhome"))
            moveInto(File(legacy, "PAYLOAD-MANIFEST.json"), File(home, "PAYLOAD-MANIFEST.json"))
            if (!kernelMark.isFile) kernelMark.writeText("migrated")
            if (!homeMark.isFile) homeMark.writeText("migrated")
            legacy.deleteRecursively()
        }

        // 2) 外置目录里残留的 dshhome（早期实验）→ 内部，随后删除残留
        val strayHome = File(kernel, "dshhome")
        if (strayHome.isDirectory) {
            if (!File(home, "dshhome").isDirectory) moveInto(strayHome, File(home, "dshhome"))
            strayHome.deleteRecursively()
        }

        // 3) 清理早期「整树外置」实验残留在内核目录的 home 相关文件（内部已有副本）
        if (kernel.absolutePath.startsWith(StorageAccess.sharedRoot().absolutePath)) {
            runCatching {
                if (File(home, "runtime/etc").isDirectory) File(kernel, "runtime").deleteRecursively()
                if (File(home, "PAYLOAD-MANIFEST.json").isFile) File(kernel, "PAYLOAD-MANIFEST.json").delete()
            }
        }

        // 3.5) 内核换代（如 0.2.1-rc.2 → 0.3.0-rc.2）：payload 换了内核，旧树整体作废。
        //   - 只重建内核树（dshroot/bin）；dshhome 里的 profile/凭证/会话、pnpm/npm 运行时一律不动；
        //   - 用户补丁是针对旧内核文件抓的 diff → 整目录旁置留档（不删），免得盖到新内核上；
        //   - 基线（.baseline.tsv）记的是旧内核文件哈希 → 删掉，解压后按新树重算。
        val recordedVersion = recordedKernelVersion(kernel)
        if (recordedVersion != expectedVersion) {
            _state.value = State.Extracting(0)
            HostLog.w(
                TAG,
                "内核版本变化：已装='${recordedVersion.ifBlank { "未知" }}' payload='$expectedVersion' → 重建内核树",
            )
            runCatching { File(kernel, "dshroot").deleteRecursively() }
            runCatching { File(kernel, "bin").deleteRecursively() }
            // 标记和版本号先删：中途被杀时下次仍会重新解压（不能留「标记在、树不全」）
            kernelMark.delete()
            File(kernel, KERNEL_VERSION_FILE).delete()
            val retired = runCatching {
                UserPatches.retirePatches(home, recordedVersion.ifBlank { "unknown" })
            }.getOrNull()
            if (retired != null) HostLog.w(TAG, "旧内核的用户补丁已旁置为 ${retired.name}")
            runCatching { UserPatches.resetBaseline(home) }
        }

        // 4) 仍缺文件 → 按需解压（dshroot/bin → kernel，其余 → home）
        val needKernel = !kernelMark.isFile
        val needHome = !homeMark.isFile
        if (needKernel || needHome) {
            // 内核换版（home 已就位）只解压内核侧：绝不把 payload 的 dshhome 盖到用户数据上
            val scope = when {
                needKernel && needHome -> ExtractScope.ALL
                needKernel -> ExtractScope.KERNEL
                else -> ExtractScope.HOME
            }
            // 只删本次要重建那一侧的标记：解压被中断下次还会重来；另一侧完好，不能误删，
            // 否则下一次启动会误判该侧缺失、把另一侧再解压一遍（内核与 home 标记来回丢失）。
            if (scope != ExtractScope.HOME) kernelMark.delete()
            if (scope != ExtractScope.KERNEL) homeMark.delete()
            _state.value = State.Extracting(0)
            val n = extractPayload(kernel, home, scope)
            val note = "entries=$n kernel=$expectedVersion"
            if (scope != ExtractScope.HOME) kernelMark.writeText(note)
            if (scope != ExtractScope.KERNEL) homeMark.writeText(note)
        }
        // 内核树完整才落版本号；写标记与写版本之间被杀时下次按「版本不符」重新解压（幂等）
        if (kernelMark.isFile && recordedKernelVersion(kernel) != expectedVersion) {
            runCatching { File(kernel, KERNEL_VERSION_FILE).writeText(expectedVersion) }
        }
        ensureExtraPayload(home)

        // 首次解压后记录出厂基线（供「我的补丁」比对）
        runCatching { UserPatches.ensureBaseline(kernel, home) }
    }

    /** 移动目录/文件（跨存储用复制+删除，同存储优先 rename）。 */
    private fun moveInto(src: File, dst: File) {
        if (!src.exists()) return
        runCatching {
            if (dst.exists()) dst.deleteRecursively()
            dst.parentFile?.mkdirs()
            if (src.renameTo(dst)) return
            if (src.isDirectory) {
                src.walkTopDown().forEach { f ->
                    val target = File(dst, f.relativeTo(src).path)
                    if (f.isDirectory) target.mkdirs() else {
                        target.parentFile?.mkdirs()
                        f.copyTo(target, overwrite = true)
                    }
                }
            } else {
                src.copyTo(dst, overwrite = true)
            }
            src.deleteRecursively()
        }.onFailure { e ->
            runCatching { logFile().appendText("\n[布局迁移失败] ${e.message}\n") }
        }
    }
    private fun findTokenUrl(afterOffset: Long = 0L): String? {
        val f = logFile(); if (!f.isFile) return null
        val text = runCatching {
            val len = f.length()
            val start = (len - 512 * 1024).coerceAtLeast(0).coerceAtLeast(afterOffset)
            val bytes = ByteArray((len - start).toInt())
            java.io.RandomAccessFile(f, "r").use { raf ->
                raf.seek(start); raf.readFully(bytes)
            }
            String(bytes, Charsets.UTF_8)
        }.getOrDefault("")
        val m = TOKEN_URL.matcher(text)
        var last: String? = null
        while (m.find()) { last = m.group() }
        return last
    }
    private fun ping(port: Int): Boolean = runCatching {
        val conn = java.net.URL("http://127.0.0.1:$port/").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 600; conn.readTimeout = 900
        try { conn.responseCode > 0 } finally { conn.disconnect() }
    }.getOrDefault(false)

    private fun pumpLog(p: Process, log: File) {
        Thread({
            runCatching {
                java.io.FileOutputStream(log, true).use { out ->
                    p.inputStream.use { input ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n); out.flush()
                        }
                    }
                }
            }
        }, "wb-dsh-log").apply { isDaemon = true }.start()
    }

    private fun rotateLogIfNeeded(log: File) {
        if (log.isFile && log.length() > 8L * 1024 * 1024) {
            runCatching {
                val bytes = log.readBytes()
                log.writeBytes(bytes.copyOfRange(bytes.size - 512 * 1024, bytes.size))
            }
        }
    }

    private fun Process.aliveCompat(): Boolean = try { exitValue(); false } catch (e: IllegalThreadStateException) { true }
    private fun Process.waitForCompat(ms: Long): Boolean {
        val deadline = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < deadline) {
            if (!aliveCompat()) return true
            try { Thread.sleep(100) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); return !aliveCompat() }
        }
        return !aliveCompat()
    }
    private fun Process.destroyForciblyCompat() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            runCatching { destroyForcibly() }
        } else {
            runCatching { destroy() }
        }
    }
}
