package com.workbuddy2api.panel

import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.state.Loader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「下拉刷新 / 点刷新没反应」的回归锁。
 *
 * 旧实现里 [Loader.refresh] 第一句就是 `if (job?.isActive == true) return`：
 * 总览页每 5 秒轮询一次、读超时 60 秒，用户的手动刷新经常正好撞在在飞请求上，
 * 于是被**静默吞掉**（既不请求、也不点亮指示器）；就算没撞上，本地网关 10ms 返回，
 * `refreshing` 在同一帧 true→false，下拉指示器一帧都没画出来。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoaderRefreshTest {

    /** 撞上在飞请求的用户刷新不能丢：排到这一轮结束后补跑。 */
    @Test
    fun `用户刷新撞上在飞请求会补跑一次`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val loader = Loader(this) {
            calls++
            if (calls == 1) gate.await()
            "v$calls"
        }

        loader.refresh(quiet = true) // 轮询占住，模拟 5s 轮询恰好在飞
        runCurrent()
        assertFalse(loader.refreshing)

        loader.refreshUser() // 用户下拉 / 点顶栏刷新
        assertTrue("手动刷新必须同步点亮指示器", loader.refreshing)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("被吞掉的请求要补跑", 2, calls)
        assertEquals(Loadable.Ready("v2"), loader.state)
        assertFalse(loader.refreshing)
    }

    /** 静默轮询不排队：在飞期间的几次轮询只该等这一轮结束，不叠加请求。 */
    @Test
    fun `静默刷新不会排队叠加`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val loader = Loader(this) {
            calls++
            if (calls == 1) gate.await()
            calls
        }

        loader.refreshUser()
        runCurrent()
        loader.refresh(quiet = true)
        loader.refresh(quiet = true)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, calls)
        assertFalse(loader.refreshing)
    }

    /** 本地接口再快，指示器也要转满最短时间，否则用户看到的就是「没反应」。 */
    @Test
    fun `指示器有最短转圈时间`() = runTest {
        val loader = Loader(this) { 1 }

        loader.refreshUser()
        advanceTimeBy(100)
        assertTrue("100ms 时应该还在转", loader.refreshing)

        advanceUntilIdle()
        assertFalse(loader.refreshing)
    }

    /** 失败也必须收掉指示器，不能卡在转圈上。 */
    @Test
    fun `失败后指示器收起并给出错误`() = runTest {
        val loader = Loader(this) { error("boom") }

        loader.refreshUser()
        advanceUntilIdle()

        assertFalse(loader.refreshing)
        assertTrue(loader.state is Loadable.Failed)
    }
}
