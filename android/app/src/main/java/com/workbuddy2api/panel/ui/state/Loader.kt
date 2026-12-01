package com.workbuddy2api.panel.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 异步数据的三种状态：加载中 / 成功 / 失败。
 *
 * 用 `sealed interface` 而不是 `Result`，让 UI 的 `when` 分支完整且可读；
 * 协程异常统一收敛为 [Failed]，屏幕上永远不需要再写 try/catch。
 */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val data: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

/**
 * 手动刷新的最短「转圈」时间。
 *
 * 本地网关（127.0.0.1:7863）一次 `overview` 往往 10ms 内就返回，`refreshing` 在同一帧里
 * 从 `false → true → false`，Compose 只看到最终值：**下拉指示器一帧都没画出来，列表内容没变**，
 * 用户看到的就是「下滑刷新 / 点刷新没反应」。给一个 400ms 的下限，让指示器真的转起来。
 */
private const val MIN_SPINNER_MS = 400L

/** 单调时钟（`System.nanoTime` 在 JVM 与 Android 上都可用，且不受系统时间调整影响）。 */
private fun nowMs(): Long = System.nanoTime() / 1_000_000

/**
 * 单个页面的数据加载器：持有 [state] 与 [refreshing]，并保证同一时刻只有一个请求在飞。
 *
 * - [refreshUser] 用户主动刷新（下拉 / 顶栏按钮）：**一定**会有可见反馈，且**绝不会**被
 *   在飞的请求静默吞掉 —— 撞上就排队，等这一轮结束立刻补跑一次。
 * - [refresh] `quiet = true` 静默刷新（轮询）：不切 Loading、不点亮指示器、失败保留旧数据；
 *   撞上在飞的请求时直接丢弃（轮询本来就会再来一次）。
 * - [set] 用于把本地操作结果直接写回（例如动作成功后局部更新）。
 */
@Stable
class Loader<T>(
    private val scope: CoroutineScope,
    private val load: suspend () -> T,
) {
    /** 当前数据状态，初始为 [Loadable.Loading]。 */
    var state: Loadable<T> by mutableStateOf<Loadable<T>>(Loadable.Loading)
        private set

    /** 是否有请求在进行中（用于下拉刷新指示器与按钮 loading 态）。 */
    var refreshing: Boolean by mutableStateOf(false)
        private set

    /** 最近一次成功加载的时刻（`System.nanoTime()/1e6`），0 表示还没成功过。诊断/展示用。 */
    var lastLoadedAtMs: Long by mutableLongStateOf(0L)
        private set

    private var job: Job? = null

    /** 是否有协程在跑（不用 `job.isActive`：它在 finally 里仍是 true）。 */
    @Volatile
    private var busy = false

    /** 在飞期间到达的用户刷新次数；>0 表示这轮结束后必须立刻再跑一次。 */
    @Volatile
    private var pendingUser = 0

    /** 指示器至少要转到这个时刻（只在用户刷新时被抬高）。 */
    @Volatile
    private var spinnerUntil = 0L

    /**
     * 触发一次加载。
     *
     * @param quiet true = 静默（轮询）：不动 [refreshing]、失败保留旧数据、撞上在飞请求就丢弃。
     */
    fun refresh(quiet: Boolean = false) {
        if (!quiet) {
            // 反馈要**同步**给出去：哪怕马上撞上在飞的请求，指示器也得先亮起来，
            // 否则用户点一下/拉一下，屏幕上什么都没有发生。
            refreshing = true
            spinnerUntil = maxOf(spinnerUntil, nowMs() + MIN_SPINNER_MS)
            if (state !is Loadable.Ready) state = Loadable.Loading
        }
        if (busy) {
            // 旧实现在这里直接 return：轮询/慢请求在飞时，下拉与点刷新被静默吞掉
            // （读超时 60s 时能连续吞掉一分钟的所有手动刷新）。
            if (!quiet) pendingUser++
            return
        }
        runLoop(firstQuiet = quiet)
    }

    /**
     * 用户主动刷新（下拉手势 / 顶栏刷新按钮）。语义等同 `refresh(quiet = false)`，
     * 单独留一个名字是为了让调用点一眼看出「这里必须有可见反馈」。
     */
    fun refreshUser() = refresh(quiet = false)

    /** 直接写入一份已知数据（本地操作后的乐观更新）。 */
    fun set(data: T) {
        state = Loadable.Ready(data)
    }

    private fun runLoop(firstQuiet: Boolean) {
        busy = true
        job = scope.launch {
            var quiet = firstQuiet
            try {
                while (true) {
                    try {
                        val next = Loadable.Ready(load())
                        lastLoadedAtMs = nowMs()
                        // 轮询结果没变化就不写状态：数据类 equals 相等时跳过，
                        // 避免定时刷新把整张列表/图表重组一遍（掉帧的主要来源之一）。
                        if (next != state) state = next
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // 静默刷新失败时保留旧数据，避免列表瞬间闪成错误页。
                        if (!quiet || state !is Loadable.Ready) {
                            state = Loadable.Failed(e.message?.takeIf { it.isNotBlank() } ?: "加载失败")
                        }
                    }
                    // 在飞期间攒下的用户刷新：这一轮结束立刻补跑，不丢请求。
                    if (pendingUser > 0) {
                        pendingUser = 0
                        quiet = false
                        continue
                    }
                    break
                }
            } finally {
                busy = false
                // 让指示器转满最短时间再收：本地接口太快，否则一帧都看不到。
                val wait = spinnerUntil - nowMs()
                if (wait > 0) runCatching { delay(wait) }
                refreshing = false
            }
        }
    }
}

/** 静默刷新：不切 Loading、失败保留旧数据。轮询专用（下拉与按钮请用 [Loader.refreshUser]）。 */
fun Loader<*>.refreshQuiet() = refresh(quiet = true)

/**
 * 记住一个 [Loader]：首次组合自动加载，[keys] 变化时重建并重新加载。
 *
 * ```kotlin
 * val loader = rememberLoader(repo) { repo.overview() }
 * ```
 */
@Composable
fun <T> rememberLoader(vararg keys: Any?, load: suspend () -> T): Loader<T> {
    val scope = rememberCoroutineScope()
    // load 闭包可能捕获了变化的状态，始终调用最新版本。
    val latestLoad by rememberUpdatedState(load)
    val loader = remember(*keys) { Loader(scope) { latestLoad() } }
    LaunchedEffect(loader) { loader.refresh() }
    return loader
}

/**
 * 记住一个按 [intervalMs] 轮询的 [Loader]：首次立即加载，之后每 [intervalMs] 静默刷新一次。
 *
 * 生命周期跟随组合：`LaunchedEffect` 在离开屏幕（dispose）时自动取消，
 * 不会在后台继续打接口；[enabled] 为 false 或间隔非正数时不轮询（只做首次加载）。
 *
 * ```kotlin
 * val loader = rememberPollingLoader(5_000L, true, repo) { repo.overview() }
 * ```
 */
@Composable
fun <T> rememberPollingLoader(
    intervalMs: Long,
    enabled: Boolean = true,
    vararg keys: Any?,
    load: suspend () -> T,
): Loader<T> {
    val loader = rememberLoader(*keys) { load() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(loader, enabled, intervalMs, lifecycleOwner) {
        if (!enabled || intervalMs <= 0L) return@LaunchedEffect
        // 只在界面可见（STARTED 及以上）时轮询：后台继续每 5 秒打接口既费电，
        // 也会让系统把进程排到低优先级，回前台后更容易掉帧。
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            loader.refresh(quiet = true)
            while (isActive) {
                delay(intervalMs)
                loader.refresh(quiet = true)
            }
        }
    }
    return loader
}
