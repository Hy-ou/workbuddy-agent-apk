package com.workbuddy2api.panel

import com.workbuddy2api.panel.ui.shell.PageViewport
import com.workbuddy2api.panel.ui.shell.hostBottomShiftPx
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「宿主还要不要补键盘高度」的判据（issue #5）。
 *
 * 这里锁的是**不叠加**这件事：真机日志里 `shift=890` 和页面自己的 `visualViewport` 缩 890
 * 同时生效过一次，输入区就被顶到页面中上部。判据一旦回退，这几条会先红。
 */
class ImeShiftTest {

    /** Android 10 真机那一组数的复刻：rootH 2280 / frameH 1390 / 页面让了 884。 */
    @Test
    fun `页面已让位时宿主补 0`() {
        assertEquals(0, hostBottomShiftPx(candidatePx = 890, pageAvoidPx = 884, imeUp = true, api30Plus = false))
        // 刚好 60% 也算「页面自己处理了」。
        assertEquals(0, hostBottomShiftPx(candidatePx = 890, pageAvoidPx = 534, imeUp = true, api30Plus = false))
    }

    /** 页面没让位（沉浸全屏下 Chromium 拿不到 IME）：宿主补满。 */
    @Test
    fun `页面没让位时宿主补满`() {
        assertEquals(890, hostBottomShiftPx(candidatePx = 890, pageAvoidPx = 0, imeUp = true, api30Plus = false))
        // 让了一点点但不够（<60%）→ 仍按整段补，避免只补一半导致输入区压在键盘上沿。
        assertEquals(890, hostBottomShiftPx(candidatePx = 890, pageAvoidPx = 400, imeUp = true, api30Plus = false))
    }

    /** API 30+ 交给 imePadding()，宿主恒 0；键盘没弹同理。 */
    @Test
    fun `API30 与键盘收起时恒为 0`() {
        assertEquals(0, hostBottomShiftPx(candidatePx = 890, pageAvoidPx = 0, imeUp = true, api30Plus = true))
        assertEquals(0, hostBottomShiftPx(candidatePx = 890, pageAvoidPx = 0, imeUp = false, api30Plus = false))
        assertEquals(0, hostBottomShiftPx(candidatePx = 0, pageAvoidPx = 0, imeUp = false, api30Plus = false))
    }

    /** 页面让位量的口径：`innerHeight − visualViewport.height`，反向不出负数。 */
    @Test
    fun `页面让位量按 inner 减 visualViewport 计算`() {
        assertEquals(890, PageViewport.Snapshot(vvHeight = 1390, innerHeight = 2280, atMs = 1L).ownAvoidancePx)
        assertEquals(0, PageViewport.Snapshot(vvHeight = 2280, innerHeight = 2280, atMs = 1L).ownAvoidancePx)
        assertEquals(0, PageViewport.Snapshot(vvHeight = 2280, innerHeight = 1390, atMs = 1L).ownAvoidancePx)
    }
}
