package com.workbuddy2api.panel.ui.shell

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import com.workbuddy2api.panel.util.HostLog

private const val TAG = "WbIme"

/** 判定键盘占位的阈值：占屏幕高度 15% 以上才算「键盘弹出来了」，排除导航栏/手势条抖动。 */
private const val IME_HEIGHT_RATIO = 0.15f

/** 页面「自己已经让位」的认定比例：让掉 IME 高度的 60% 以上就算它自己处理了。 */
private const val PAGE_OWNS_RATIO = 0.6f

/**
 * 键盘状态（跨 API 版本）。
 *
 * @property visible 键盘是否弹起——只用来决定「底部 6 Tab 要不要让位」。
 * @property bottomShiftPx 宿主还要自己往上让多少像素：
 *   - 窗口已经被 `adjustResize` 压缩时是 0（内容已经在键盘上方，不能再补）；
 *   - API 30+ 是 0（交给 `imePadding()` 消费 ime insets）；
 *   - API < 30 且**页面自己已经让过位**时也是 0（见下）；
 *   - 只有「窗口没压缩 + 页面也没让位」的组合才非 0。
 */
data class ImeState(val visible: Boolean, val bottomShiftPx: Int)

/**
 * 观察键盘状态（跨 API 版本）。这里的每一条判据都是被真机日志推翻过一轮之后留下的。
 *
 * ## 历史教训（issue #5，被推翻两次）
 *
 * 1. **3.13.5**：用 `view.rootView.height - rect.height()` 判「窗口有没有被压缩」。
 *    `rootView` 是 DecorView，真机上恒为整屏 → 永远判成「没压缩」→ 补满 IME 高度。
 * 2. **3.13.6**：改比 `android.R.id.content` 的高度。真机日志
 *    `shift=890 contentH=2280 rootH=2280 frameH=1390` 直接证伪：`contentH` 也恒为整屏
 *    （`enableEdgeToEdge()` 之后 `adjustResize` 根本不压窗口，只把 insets 下发）。
 *
 * ## 现在的判据：只信「屏幕 − 可视帧」，并先问页面
 *
 * - `candidate = rootView.height − getWindowVisibleDisplayFrame().height()`
 *   就是「键盘盖住了多少」。窗口真被压缩时两者相等 → 0。
 *   （`contentView.height` 在真机上恒为整屏，已经完全不参与判断，只在日志里留作证据。）
 * - 但宿主补之前必须先问页面：Chromium 在 `interactive-widget=resizes-visual`（默认）下
 *   自己就会按 IME 缩小 visual viewport，页面 `VH_FIX_JS` 又钉在 `visualViewport.height` 上 ——
 *   页面已经让过位了，宿主再补就是**双重避让**（这正是 3.13.5/3.13.6 输入区被顶到中上部、
 *   下方留一大片空白的原因）。判据取页面自己的 `innerHeight − visualViewport.height`。
 *
 * 结果：页面能自己让 → 宿主 0；页面让不了（沉浸全屏下 Chromium 拿不到 IME）→ 宿主补满。
 * 两种情况都不会叠加，也不会来回抖（补完之后页面测到的让位量仍为 0，判据不变）。
 *
 * 注意：这里**不注册** `View.setOnApplyWindowInsetsListener`——那个监听器在
 * AndroidComposeView 上已经被 Compose 自己占用，抢过来会让全 App 的 insets 失效。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberImeState(): ImeState {
    val byInsets = WindowInsets.isImeVisible
    val view = LocalView.current
    var byFrame by remember { mutableStateOf(false) }
    var shiftPx by remember { mutableIntStateOf(0) }
    DisposableEffect(view) {
        val rect = Rect()
        val vto = view.viewTreeObserver
        val density = view.resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
        var lastLogged = ""

        fun recompute() {
            runCatching {
                val rootH = view.rootView.height
                view.getWindowVisibleDisplayFrame(rect)
                val frameH = rect.height()
                val candidate = (rootH - frameH).coerceAtLeast(0)
                val threshold = (rootH * IME_HEIGHT_RATIO).toInt()
                val imeUp = rootH > 0 && candidate > threshold
                byFrame = imeUp

                // 页面自己让了多少（CSS px → 物理 px）。
                val snap = PageViewport.snapshot()
                val pageAvoidPx = ((snap?.ownAvoidancePx ?: 0) * density).toInt()

                val shift = hostBottomShiftPx(
                    candidatePx = candidate,
                    pageAvoidPx = pageAvoidPx,
                    imeUp = imeUp,
                    api30Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                )
                shiftPx = shift

                // 只在数值变化时打一行，别刷屏；logcat 与 files/logs/host.log 双写，
                // 免得再出现「debug 包里 logcat 找不到这个 tag」（环形缓冲冲掉了历史）。
                val line = "shift=$shift cand=$candidate pageAvoid=$pageAvoidPx" +
                    " contentH=${view.findContentView()?.height} rootH=$rootH frameH=$frameH" +
                    " viewH=${view.height} vv=${snap?.vvHeight ?: -1} inner=${snap?.innerHeight ?: -1}" +
                    " visible=${byFrame || byInsets}"
                if (line != lastLogged) {
                    lastLogged = line
                    HostLog.i(TAG, line)
                }
            }
        }

        var lastProbeAt = 0L
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            // 布局先定，再异步问一次页面，页面答完后再判一次（避免先补后判的闪动）。
            recompute()
            // 全局布局回调会随动画/滚动连续触发，问页面这一步节流到 300ms，
            // 免得每帧一次 evaluateJavascript 把主线程当通道用。
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastProbeAt >= 300L) {
                lastProbeAt = now
                PageViewport.refresh()
            }
        }
        vto.addOnGlobalLayoutListener(listener)
        PageViewport.onUpdate = { recompute() }
        onDispose {
            runCatching { vto.removeOnGlobalLayoutListener(listener) }
            PageViewport.onUpdate = null
        }
    }
    // API 30+ 以系统 insets 为准；更低的 API 只能靠帧差兜底。
    val visible = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) byInsets || byFrame else byFrame
    return ImeState(visible, shiftPx)
}

/**
 * 宿主到底还要不要自己补位（纯函数，单测直接覆盖）。
 *
 * 判据只有一条：**页面自己让过位，宿主就补 0**。以前这里没有这条，宿主和页面各让 890，
 * 结果输入区被推到页面中上部、下方留一大片空白（issue #5 3.13.5/3.13.6 两轮复发）。
 *
 * @param candidatePx 「屏幕 − 可视帧」＝键盘盖住了多少像素
 * @param pageAvoidPx 页面自己的 `innerHeight − visualViewport.height`（已换算成物理像素）
 * @param imeUp 键盘是否弹起
 * @param api30Plus API 30+（走 `imePadding()`，宿主恒 0）
 */
internal fun hostBottomShiftPx(
    candidatePx: Int,
    pageAvoidPx: Int,
    imeUp: Boolean,
    api30Plus: Boolean,
): Int {
    if (api30Plus || !imeUp) return 0
    if (candidatePx <= 0) return 0
    if (pageAvoidPx >= (candidatePx * PAGE_OWNS_RATIO).toInt()) return 0
    return candidatePx
}

/** 取 Activity 的 content view（`android.R.id.content`）；拿不到时返回 null 让调用方退回 rootView。 */
private fun View.findContentView(): View? {
    val activity = context.findActivity() ?: return null
    return activity.findViewById(android.R.id.content)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
