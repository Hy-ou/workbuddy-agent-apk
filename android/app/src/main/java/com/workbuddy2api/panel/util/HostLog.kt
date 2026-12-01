package com.workbuddy2api.panel.util

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 宿主侧诊断日志：**同时**写 logcat 与 `files/logs/host.log`。
 *
 * ## 为什么不能只靠 logcat（issue #6 的第 3 个反馈）
 *
 * 真机上出现过「装的是 debug 包，`logcat -d -b all` 里连 `WbDsh` 这个 tag 都没有」的现场。
 * 代码本身没问题（3.13.6 的 APK 里 `classes13.dex` 确实带着 `WbDsh` 与「单实例检查」两个常量，
 * 而且 pid 文件是同一段代码在 Log.i 之后写的 —— 说明那行确实执行过）。
 *
 * logcat 是**环形缓冲**：默认 main 只有 256 KB，DSH 页面在 debug 包里每条 console 消息都落一次
 * `WbDshWeb`，一次页面加载就能把内核启动时那几行冲掉。用户用 `logcat -d` 事后 dump，
 * 拿到的只有「还留在缓冲里」的部分 —— 冲掉的行永远看不到。
 *
 * 所以内核启动、键盘探测这类**一次性、必须事后回看**的事件改为双写：
 *  - logcat 保留实时观察（`adb logcat -s WbIme WbDsh`）；
 *  - 文件保留历史（`adb shell run-as com.workbuddy2api.panel cat files/logs/host.log`）。
 */
object HostLog {
    private const val FILE_NAME = "logs/host.log"

    /** 超过这个大小就轮转：只留一个 `.1`，避免把用户存储写满。 */
    private const val MAX_BYTES = 512 * 1024

    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var target: File? = null

    /** Application.onCreate 里调用一次；之后所有线程都能写。 */
    fun init(context: Context) {
        if (target != null) return
        synchronized(this) {
            if (target != null) return
            val f = File(context.filesDir, FILE_NAME)
            runCatching { f.parentFile?.mkdirs() }
            target = f
        }
    }

    fun i(tag: String, msg: String) {
        Log.i(tag, msg)
        append(tag, 'I', msg)
    }

    fun w(tag: String, msg: String, tr: Throwable? = null) {
        Log.w(tag, msg, tr)
        append(tag, 'W', if (tr == null) msg else "$msg | ${tr.javaClass.simpleName}: ${tr.message}")
    }

    fun e(tag: String, msg: String, tr: Throwable? = null) {
        Log.e(tag, msg, tr)
        append(tag, 'E', if (tr == null) msg else "$msg | ${tr.javaClass.simpleName}: ${tr.message}")
    }

    private fun append(tag: String, level: Char, msg: String) {
        val f = target ?: return
        val line = "${stamp.format(Date())} $level $tag: ${msg.replace("\n", " ⏎ ")}\n"
        synchronized(this) {
            runCatching {
                if (f.isFile && f.length() > MAX_BYTES) {
                    val old = File(f.parentFile, f.name + ".1")
                    runCatching { old.delete() }
                    runCatching { f.renameTo(old) }
                }
                f.appendText(line)
            }
        }
    }

    /** 最近 [lines] 行，供界面/诊断卡片展示。文件不存在返回空串。 */
    fun tail(lines: Int = 200): String {
        val f = target ?: return ""
        return runCatching {
            if (!f.isFile) return ""
            f.readLines().takeLast(lines).joinToString("\n")
        }.getOrDefault("")
    }

    /** 文件绝对路径（诊断卡片显示用）；未初始化返回空串。 */
    fun path(): String = target?.absolutePath.orEmpty()
}
