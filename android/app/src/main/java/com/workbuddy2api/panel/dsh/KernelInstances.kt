package com.workbuddy2api.panel.dsh

import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 内核实例发现与收敛（issue #6）。
 *
 * ## 为什么不能只靠扫 `/proc`
 *
 * 直觉方案是扫 `/proc/<pid>/cmdline` 找 `libdshnode.so … bin.js web --port N`。实测在
 * Android 17 真机上这条路走不通：`/proc` 对 App 使用的是 `hidepid` 语义，
 * 进程只能看到**自己和自己 fork 出来的子进程**（实测 `entries=120 numeric=2`）。
 * 旧内核在 App 进程死亡后已被 reparent 到 init，不再是新进程的子进程 → **扫不到**。
 * （`adb shell run-as` 能看到全部，是因为它带着 `readproc` 组，不代表 App 也看得到。）
 *
 * ## 实际可用的三条通道
 *
 * 1. **pid 文件**（`files/dsh-node.pid`）—— `DshManager` 每次启动内核后写入。跨 App 重启保留。
 * 2. **`kill(pid, 0)` 探活 / `kill(pid, SIGKILL)` 结束** —— 系统调用只按 uid 校验，
 *    与 `/proc` 可见性无关；同 uid 能杀，root 起的会 `EPERM`（那就只能复用）。
 * 3. **端口探测** —— 8300 起连续几个端口逐个发 HTTP 请求，能应答的控制台就是活内核。
 *    这是唯一能发现「没有 pid 记录的外来内核」（比如用户用 root/su 手动起的）的手段。
 *
 * 三条合起来的目标只有一句话：**任何时候都不要出现第二个内核**。
 */
object KernelInstances {
    private const val TAG = "WbDsh"

    /** 内核端口扫描范围，与 `DshManager.PORT_START/PORT_TRIES` 保持一致。 */
    private const val PORT_START = 8300
    private const val PORT_TRIES = 10

    /** 一个正在运行的内核实例。 */
    data class Instance(
        val pid: Int,
        val port: Int,
        /** 该进程打开的 session 日志（`*.jsonl.zstd` / `*.jsonl`）数量 —— 「正在用」的直接证据。 */
        val openSessionLogs: Int,
    )

    /** 内核命令行里必须同时出现的三个片段。 */
    private val MARKERS = listOf("libdshnode.so", "bin.js", "web")

    /**
     * 判断一段 cmdline（`/proc/<pid>/cmdline` 的内容，NUL 分隔）是否是 DSH 内核。
     * 纯函数，便于单测。
     */
    fun isKernelCmdline(cmdline: String): Boolean = MARKERS.all { cmdline.contains(it) }

    private val PORT_PATTERN = Regex("""--port[=\s\x00]+(\d{2,5})""")

    /** 从内核 cmdline 里解析 `--port N`；解析不到返回 0。 */
    fun parsePort(cmdline: String): Int = PORT_PATTERN.find(cmdline)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** 端口扫描的候选列表（与 `DshManager.pickPort()` 同一区间）。 */
    fun candidatePorts(): List<Int> = (0 until PORT_TRIES).map { PORT_START + it }

    /**
     * 列出**本进程可见**的内核实例（自己的子进程）。
     *
     * 用途：认出「本实例刚拉起的那个」，以及判断 pid 对应的端口。找不到孤儿是预期行为，
     * 见类注释。
     *
     * @param excludePid 要排除的 pid，null 表示不排除。
     */
    fun list(excludePid: Int? = null): List<Instance> {
        val out = ArrayList<Instance>()
        val entries = runCatching { File("/proc").list() }.getOrNull() ?: return out
        for (name in entries) {
            val pid = name.toIntOrNull() ?: continue
            if (excludePid != null && pid == excludePid) continue
            val cmd = readCmdline(pid) ?: continue
            if (!isKernelCmdline(cmd)) continue
            out += Instance(pid = pid, port = parsePort(cmd), openSessionLogs = countOpenSessionLogs(pid))
        }
        return out.sortedBy { it.pid }
    }

    /** 从可见实例里取某个 pid 的端口；看不到返回 0。 */
    fun portOf(pid: Int): Int = list().firstOrNull { it.pid == pid }?.port ?: 0

    /**
     * 本进程直接拉起的子进程 pid（读 `/proc/self/task/<tid>/children`）。
     *
     * 这条路**与 `hidepid` 无关**：`children` 是内核为每个 task 维护的列表，读自己的永远可读。
     * 它解决了 issue #6 里那条真机反馈的两面：
     *  - Android 10 上 `Process::pid` 反射拿得到；Android 14+（用户那台 Android 17）拿不到，
     *    反射失败后 pid 文件就永远写不出来；
     *  - 扫 `/proc` 找孤儿在 hidepid 下没用，但「我自己刚 fork 出来的子进程」一定在这个列表里。
     */
    fun childPids(): List<Int> {
        val base = File("/proc/self/task")
        val tids = base.list() ?: return emptyList()
        val out = LinkedHashSet<Int>()
        for (tid in tids) {
            val text = runCatching { File(base, "$tid/children").readText() }.getOrNull() ?: continue
            for (tok in text.split(' ', '\n', '\t')) {
                val pid = tok.trim().toIntOrNull() ?: continue
                if (pid > 0) out += pid
            }
        }
        return out.toList()
    }

    /**
     * 本进程拉起的子进程里，cmdline 像 DSH 内核的那个（多个时取 pid 最大的，即最新）。
     * 找不到返回 0。
     */
    fun newestKernelChild(): Int = childPids()
        .filter { pid -> readCmdline(pid)?.let { isKernelCmdline(it) } == true }
        .maxOrNull() ?: 0

    /**
     * 进程是否还存在。用 `kill(pid, 0)`：
     * - 成功 → 活着；
     * - `EPERM`（进程存在但没权限）→ 也认为活着（root 起的内核属于这种）；
     * - `ESRCH` → 已经没了。
     *
     * 不用 `File("/proc/$pid").exists()`：hidepid 下隐藏的 pid 会误判成「不存在」。
     */
    fun alive(pid: Int): Boolean {
        if (pid <= 0) return false
        return try {
            android.system.Os.kill(pid, 0)
            true
        } catch (e: Exception) {
            // ErrnoException: EPERM 说明进程在、只是没权限；其它（ESRCH）当作已退出。
            val errno = (e as? android.system.ErrnoException)?.errno
            errno == android.system.OsConstants.EPERM
        }
    }

    /**
     * 探测某个端口上跑的是不是 DSH 控制台。
     *
     * 判据放宽到「有 HTTP 应答」即可：DSH 的根路径会重定向到带 token 的地址，
     * 或者直接回 200；别的服务通常也会给个响应码。真正的区分靠 [probeKernelPorts]
     * 只在 8300..8309 这个 DSH 专用区间里找。
     */
    fun probePort(port: Int, timeoutMs: Int = 700): Boolean = runCatching {
        val conn = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = false
        try {
            conn.responseCode > 0
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    /** 扫描候选端口，返回第一个应答的端口；都不应答返回 0。 */
    fun probeKernelPorts(): Int = candidatePorts().firstOrNull { probePort(it) } ?: 0

    /**
     * 启动前的单实例决策。
     *
     * 返回 `(pid, port)`：`pid` 可能为 0（只知道端口、不知道 pid，例如 root 手动起的）。
     * 返回 null 表示「没有任何内核在跑，可以正常启动」。
     *
     * @param pidFromFile `files/dsh-node.pid` 里记的 pid（没有则 0）
     */
    fun findRunning(pidFromFile: Int): Instance? {
        // 1) pid 文件记的直接探活 —— 最可靠，且能顺手拿到端口。
        if (pidFromFile > 0 && alive(pidFromFile)) {
            val port = portOf(pidFromFile).takeIf { it > 0 } ?: probeKernelPorts()
            if (port > 0) return Instance(pidFromFile, port, 0)
            Log.w(TAG, "pid 文件记录的 pid=$pidFromFile 还活着，但端口探不到，按僵死处理")
        }
        // 2) 没有 pid 记录（或已失效）：扫端口。能应答说明确实有内核占着位。
        val port = probeKernelPorts()
        if (port > 0) {
            val pid = list().firstOrNull { it.port == port }?.pid ?: 0
            return Instance(pid, port, 0)
        }
        return null
    }

    /** 结束一个进程：先 SIGTERM 给它机会 flush 日志，等不到再 SIGKILL。跨 uid 会失败（正常）。 */
    fun kill(pid: Int): Boolean {
        if (pid <= 0) return false
        runCatching { android.system.Os.kill(pid, 15) }
        val deadline = System.currentTimeMillis() + 1500
        while (System.currentTimeMillis() < deadline && alive(pid)) {
            runCatching { Thread.sleep(50) }
        }
        if (alive(pid)) {
            runCatching { android.system.Os.kill(pid, 9) }
            runCatching { Thread.sleep(150) }
        }
        val gone = !alive(pid)
        com.workbuddy2api.panel.util.HostLog.i(TAG, "结束多余内核 pid=$pid gone=$gone")
        return gone
    }

    /** 诊断用：一次性说清「/proc 能列多少、单个 cmdline 能读多长」，现场排查时贴一行就够。 */
    fun diagnose(): String {
        val entries = runCatching { File("/proc").list() }.getOrNull() ?: return "list(/proc)=null"
        val numeric = entries.mapNotNull { it.toIntOrNull() }
        val sample = numeric.firstOrNull()?.let { pid ->
            val raw = runCatching { File("/proc/$pid/cmdline").readBytes() }
            "pid=$pid bytes=${raw.getOrNull()?.size}"
        }
        return "entries=${entries.size} numeric=${numeric.size} sample[$sample]"
    }

    private fun readCmdline(pid: Int): String? = runCatching {
        File("/proc/$pid/cmdline").readBytes().toString(Charsets.UTF_8)
    }.getOrNull()

    /**
     * 统计该进程打开了几个 session 日志（`/proc/<pid>/fd` 的链接目标）。
     * 读不到（权限/进程刚退）返回 0。
     */
    private fun countOpenSessionLogs(pid: Int): Int {
        val fdDir = File("/proc/$pid/fd")
        val fds = fdDir.list() ?: return 0
        var n = 0
        for (fd in fds) {
            val target = runCatching { File(fdDir, fd).canonicalPath }.getOrNull() ?: continue
            if (target.endsWith(".jsonl.zstd") || target.endsWith(".jsonl")) n++
        }
        return n
    }
}
