package com.workbuddy2api.panel.ui.tasks

import com.workbuddy2api.panel.data.ActionResult
import com.workbuddy2api.panel.data.QueueStartResult
import com.workbuddy2api.panel.data.WbErrors
import com.workbuddy2api.panel.data.WbHttpException
import com.workbuddy2api.panel.util.creditsText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 任务中心的服务端回包 → 上屏文案。
 *
 * 拆成独立文件是为了能写 JVM 单测：这些函数原来内联在 `TasksScreen.kt` 里（private），
 * issue #9 的「假成功」正是它们对空回包的兜底造成的，必须能被测试锁住。
 *
 * 统一约定：**拿不到成功所需的字段就报错，绝不兜「成功」文案**。
 */

/** 把异常转成可直接展示的中文文案。 */
internal fun errText(e: Throwable): String = when (e) {
    is WbHttpException -> e.message
    else -> e.message?.takeIf { it.isNotBlank() } ?: "操作失败，请稍后重试"
}

/** `ok` 取值：缺失 = null（老网关不带该字段），只有明确的 false 才算失败。 */
internal fun JsonObject.okOrNull(): Boolean? = (this["ok"] as? JsonPrimitive)?.booleanOrNull

/** 失败信封里的说明：优先 `error`，其次 `message`，都空才用 fallback。 */
private fun JsonObject.failureText(fallback: String): String {
    val raw = stringOrEmpty("error").ifBlank { stringOrEmpty("message") }
    return if (raw.isBlank()) fallback else WbErrors.humanize(raw)
}

/**
 * `accept_all` 返回 `{ok, accepted, failed[], message}`。
 *
 * `accepted` 缺失 = 回包不可信 → 报错；只有服务端明确说 0 才提示「所有任务均已接受」。
 */
internal fun acceptAllMessage(res: JsonObject): String {
    if (res.okOrNull() == false) return res.failureText("接受失败，请重试")
    val accepted = (res["accepted"] as? JsonPrimitive)?.intOrNull
    val failed = res.arrayOrNull("failed")?.size ?: 0
    val hint = res.stringOrEmpty("message")
    return when {
        accepted == null -> hint.ifBlank { "服务端返回格式异常，请重试" }
        accepted == 0 && failed == 0 -> hint.ifBlank { "所有任务均已接受" }
        failed > 0 -> "已接受 $accepted 个 · 失败 $failed 个，可稍后重试"
        else -> "已接受 $accepted 个任务"
    }
}

/**
 * `auto_all` 返回 `{ok, results:[{task_code,status,message}]}`。
 *
 * `results` 缺失（或被网关换成错误页）= 回包不可信 → 报错；`results: []` 才是「没有可自动化的任务」。
 */
internal fun autoAllMessage(res: JsonObject): String {
    if (res.okOrNull() == false) return res.failureText("一键完成失败，请重试")
    val raw = res["results"]
    val results = when (raw) {
        null -> return res.stringOrEmpty("message").ifBlank { "服务端返回格式异常，请重试" }
        is JsonArray -> raw.mapNotNull { it as? JsonObject }
        else -> return res.stringOrEmpty("message").ifBlank { "服务端返回格式异常，请重试" }
    }
    if (results.isEmpty()) return res.stringOrEmpty("message").ifBlank { "没有可自动化的任务" }
    val done = results.count { it.stringOrEmpty("status") == "done" }
    val skipped = results.count { it.stringOrEmpty("status") == "skipped" }
    val failed = results.count { it.stringOrEmpty("status") == "error" }
    return buildString {
        append("一键完成结束：完成 $done")
        if (skipped > 0) append(" · 跳过 $skipped")
        if (failed > 0) append(" · 失败 $failed")
    }
}

/** `run_queue` 返回 `{ok, started, total, message, error}`；未启动时优先用服务端说明。 */
internal fun queueStartMessage(res: QueueStartResult): String = when {
    res.started -> if (res.total > 0) "已开始执行，共 ${res.total} 项待办" else "已开始执行"
    res.message.isNotBlank() -> res.message
    res.error.isNotBlank() -> res.error
    !res.ok -> "启动失败：服务端未返回原因，请稍后重试"
    else -> "没有可执行的待办"
}

/** `claim` 返回 `{ok, credit, energy, already_claimed}`。 */
internal fun claimMessage(res: ActionResult): String {
    if (res.alreadyClaimed) return "该奖励此前已领取"
    val credit = res.credit ?: 0.0
    val energy = res.energy ?: 0.0
    val parts = buildList {
        if (credit > 0) add("+${creditsText(credit)} 分")
        if (energy > 0) add("+${creditsText(energy)} 能")
    }
    return when {
        parts.isNotEmpty() -> "领取成功：" + parts.joinToString(" / ")
        res.message.isNotBlank() -> res.message
        else -> "领取完成"
    }
}

/** `auto` 返回 `{ok, message, progress_after, skipped}`。 */
internal fun autoTaskMessage(res: ActionResult): String = when {
    res.message.isNotBlank() -> res.message
    res.skipped -> "该任务已完成，无需执行"
    res.progressAfter.isNotBlank() -> "执行完成（进度 ${res.progressAfter}）"
    res.ok -> "执行完成"
    else -> "执行失败"
}

/** 读取 JSON 字符串字段（非字符串 / 缺失一律空串）。 */
internal fun JsonObject.stringOrEmpty(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

/** 读取 JSON 数组字段（非数组一律 null）。 */
internal fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
