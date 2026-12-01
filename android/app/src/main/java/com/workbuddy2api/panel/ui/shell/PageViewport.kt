package com.workbuddy2api.panel.ui.shell

import android.webkit.WebView
import java.lang.ref.WeakReference

/**
 * 页面侧可视视口快照 —— 用来回答一个只有页面自己知道的问题：
 * **「键盘这一下，页面自己已经让过位了吗？」**
 *
 * ## 为什么需要它（issue #5 复发）
 *
 * Android 10 真机日志（3.13.6）：
 * ```
 * I WbIme : shift=890 contentH=2280 rootH=2280 frameH=1390 visible=true
 * ```
 * `contentH == rootH == 2280` 说明宿主窗口根本没被压缩（`enableEdgeToEdge()` 之后
 * `adjustResize` 不再压窗口），于是宿主按 `rootH - frameH` 补了 890 —— 这是**宿主侧**的一次避让。
 *
 * 但 Chromium 在默认 `interactive-widget=resizes-visual` 下，**自己**也会按 IME 缩小
 * visual viewport（`window.visualViewport.height` 变成 1390）。页面里 `VH_FIX_JS`
 * 又把 `html/body/#root` 钉到 `visualViewport.height` —— 这是**页面侧**的第二次避让。
 *
 * 两次叠加：WebView 只剩 2280-890-890 = 500，输入区被推到页面中上部，下面 890 全是空白。
 * 这也解释了「全屏/非全屏表现一致」：跟系统栏无关，纯粹是两套避让同时生效。
 *
 * ## 判据
 *
 * 让页面先说：`innerHeight - visualViewport.height` 就是**页面自己已经让掉的像素**。
 *  - 已经让了 ≈ IME 高度 → 宿主补 0（否则双重避让）；
 *  - 一点没让（沉浸全屏下 Chromium 拿不到 IME 时的表现）→ 宿主补 `rootH - frameH`。
 *
 * 两种 ROM 行为都能收敛，且不会来回抖（见 [Snapshot.ownAvoidancePx]）。
 */
object PageViewport {

    /** 冷启动/页面正在加载时给的快照不可信，超过这个时间就当没测过。 */
    private const val FRESH_MS = 2500L

    /** 页面自己让位的像素数。 */
    data class Snapshot(
        /** `window.visualViewport.height`（CSS px），未测到为 0。 */
        val vvHeight: Int,
        /** `window.innerHeight`（CSS px），未测到为 0。 */
        val innerHeight: Int,
        /** 采集时刻（`SystemClock.uptimeMillis`）。 */
        val atMs: Long,
    ) {
        /** 页面自己已经让掉的 CSS 像素（键盘把 visual viewport 缩小了多少）。 */
        val ownAvoidancePx: Int get() = (innerHeight - vvHeight).coerceAtLeast(0)

        val fresh: Boolean get() = vvHeight > 0 && innerHeight > 0 && atMs > 0
    }

    private val EMPTY = Snapshot(0, 0, 0)

    @Volatile
    private var webRef: WeakReference<WebView>? = null

    @Volatile
    private var last: Snapshot = EMPTY

    /** 采集完成后回调（主线程）。ImeState 用它重新判定一次，避免「先补后判」的闪动。 */
    @Volatile
    var onUpdate: (() -> Unit)? = null

    /** DSH 页创建/销毁 WebView 时挂上/摘下。 */
    fun attach(view: WebView) {
        webRef = WeakReference(view)
    }

    fun detach(view: WebView?) {
        val cur = webRef?.get()
        if (view == null || cur === view) {
            webRef = null
            last = EMPTY
        }
    }

    /** 最近一次快照；不新鲜（页面还没加载完/刚切换）时返回 null。 */
    fun snapshot(nowMs: Long = android.os.SystemClock.uptimeMillis()): Snapshot? =
        last.takeIf { it.fresh && nowMs - it.atMs <= FRESH_MS }

    /**
     * 主动问页面一次：`innerHeight` / `visualViewport.height`。
     *
     * 只在键盘状态变化这类低频时机调用（不是每帧），一次 `evaluateJavascript` 的开销可以忽略。
     */
    fun refresh() {
        val wv = webRef?.get() ?: return
        runCatching {
            wv.evaluateJavascript(PROBE_JS) { raw ->
                last = parse(raw) ?: last
                onUpdate?.invoke()
            }
        }
    }

    private fun parse(raw: String?): Snapshot? {
        val text = raw?.trim()?.removeSurrounding("\"")?.takeIf { it.isNotBlank() } ?: return null
        val parts = text.split(',')
        if (parts.size != 2) return null
        val vv = parts[0].trim().toIntOrNull() ?: return null
        val ih = parts[1].trim().toIntOrNull() ?: return null
        if (vv <= 0 || ih <= 0) return null
        return Snapshot(vvHeight = vv, innerHeight = ih, atMs = android.os.SystemClock.uptimeMillis())
    }

    /**
     * 只回报两个整数（`vv,inner`），不带 JSON —— `evaluateJavascript` 的返回值本身是 JSON 字符串，
     * 用最简单格式少一层转义出错的机会。
     */
    private const val PROBE_JS = """
        (function(){
          var v = window.visualViewport || {};
          var vv = Math.round(v.height || 0);
          var ih = Math.round(window.innerHeight || 0);
          return vv + ',' + ih;
        })()
    """
}
