package com.workbuddy2api.panel.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.Closeable
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 带 HTTP 状态的异常：message 已是可直接展示的中文。
 *
 * [code] 是服务端结构化错误码（OpenAI 信封 `error.code` 或面板 `error`），
 * 例如 `account_auth_invalid`（上游账号 401 失效）与网关自身的 `invalid_api_key`（API Key 错）。
 */
class WbHttpException(
    val status: Int,
    val body: String,
    override val message: String,
    val code: String = "",
) : Exception(message)

/** 从响应体里解析 `(error.code, error.message 或 error 字符串)`。 */
internal fun parseWbErrorEnvelope(body: String): Pair<String, String> {
    if (body.isBlank()) return "" to ""
    return runCatching {
        val obj = WbJson.parseToJsonElement(body).jsonObject
        val errEl = obj["error"]
        if (errEl is JsonObject) {
            val code = (errEl["code"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val msg = (errEl["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            code to msg
        } else {
            val msg = (errEl as? JsonPrimitive)?.contentOrNull.orEmpty()
            val code = (obj["code"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            code to msg
        }
    }.getOrDefault("" to "")
}

/** 原始响应：body + 全部响应头（头名大小写不敏感）。 */
class WbRawResponse(val body: String, val headers: Map<String, String>) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

/**
 * 极简 OkHttp 客户端：一个实例对应一个服务器连接。
 *
 * 服务端响应分三种信封（裸对象 / {ok:true,...} / {ok:false,error}），
 * 这里只负责搬运字符串，解析交给各 Repository 方法。
 */
class WbApi(baseUrl: String, private val apiKey: String) : Closeable {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val root = apiBase(baseUrl)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /**
     * 上传/导入用的客户端：请求体可能较大（32 MB），服务端又要逐账号签到后一次性返回，
     * 因此写超时放宽到 5 分钟、读超时交给 call timeout（默认 300 s）兜底。
     */
    private val uploadClient: OkHttpClient by lazy {
        client.newBuilder()
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(300, TimeUnit.SECONDS)
            .build()
    }

    suspend fun get(path: String, timeoutSec: Long = 60): String = execute(path, null, timeoutSec)

    /** 兼容旧版网关的原始 GET（账号凭证导出回落路径）；body 按字符串返回。 */
    suspend fun getRaw(path: String, timeoutSec: Long = 120): WbRawResponse = withContext(Dispatchers.IO) {
        val url = if (path.startsWith("http://") || path.startsWith("https://")) path
        else root.trimEnd('/') + "/" + path.trimStart('/')
        val builder = Request.Builder().url(url)
        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
        val call = client.newCall(builder.get().build())
        if (timeoutSec > 0 && timeoutSec != 60L) {
            call.timeout().timeout(timeoutSec, TimeUnit.SECONDS)
        }
        try {
            val resp = call.awaitResult()
            if (!resp.successful) {
                val (code, msg) = parseWbErrorEnvelope(resp.text)
                val authFailed = code == "account_auth_invalid" || code == "session_dead_circuit_open" ||
                    resp.text.contains("account_auth_invalid")
                when (resp.code) {
                    401 -> if (authFailed && code != "invalid_api_key") {
                        throw WbHttpException(401, resp.text, "部分账号登录态已失效（上游 401），请到「账号」页重新登录", code)
                    } else {
                        throw WbHttpException(401, resp.text, "API Key 无效或已变更", code)
                    }
                    else -> throw WbHttpException(
                        resp.code,
                        resp.text,
                        when {
                            authFailed -> "部分账号登录态已失效（上游 401），请到「账号」页重新登录"
                            msg.isNotBlank() -> WbErrors.humanize(msg)
                            else -> "请求失败（HTTP ${resp.code}）"
                        },
                        code,
                    )
                }
            }
            WbRawResponse(resp.text, resp.headers)
        } catch (e: WbHttpException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw IOException("连接超时，请检查服务器地址与网络", e)
        } catch (e: IOException) {
            throw IOException("无法连接服务器，请检查网络与地址", e)
        }
    }

    suspend fun post(path: String, json: String? = null, timeoutSec: Long = 60): String =
        execute(path, (json ?: "").toRequestBody(jsonMedia), timeoutSec)

    /**
     * 以 multipart/form-data 上传单个文件（账号 JSON 导入等接口）。
     *
     * 服务端 `ParseMultipartForm(32MB)`，这里默认给足 5 分钟：批量导入会逐账号
     * 做签到/额度查询，账号多时耗时明显长于普通请求。
     */
    suspend fun postFile(
        path: String,
        fileName: String,
        bytes: ByteArray,
        fieldName: String = "file",
        timeoutSec: Long = 300,
        extraFields: Map<String, String> = emptyMap(),
    ): String {
        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
        extraFields.forEach { (k, v) ->
            if (v.isNotBlank()) builder.addFormDataPart(k, v)
        }
        builder.addFormDataPart(fieldName, fileName, bytes.toRequestBody(jsonMedia))
        val body = builder.build()
        return execute(path, body, timeoutSec, uploadClient)
    }

    private suspend fun execute(
        path: String,
        body: RequestBody?,
        timeoutSec: Long,
        httpClient: OkHttpClient = client,
    ): String =
        withContext(Dispatchers.IO) {
            val url = if (path.startsWith("http://") || path.startsWith("https://")) path
            else root.trimEnd('/') + "/" + path.trimStart('/')
            val builder = Request.Builder().url(url)
            if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
            if (body != null) builder.post(body) else builder.get()
            val call = httpClient.newCall(builder.build())
            if (timeoutSec > 0 && timeoutSec != 60L) {
                call.timeout().timeout(timeoutSec, TimeUnit.SECONDS)
            }
            try {
                val resp = call.awaitResult()
                if (!resp.successful) {
                    val (code, msg) = parseWbErrorEnvelope(resp.text)
                    val authFailed = code == "account_auth_invalid" || code == "session_dead_circuit_open" ||
                        resp.text.contains("account_auth_invalid")
                    when (resp.code) {
                        401 -> if (authFailed && code != "invalid_api_key") {
                            throw WbHttpException(401, resp.text, "部分账号登录态已失效（上游 401），请到「账号」页重新登录", code)
                        } else {
                            throw WbHttpException(401, resp.text, "API Key 无效或已变更", code)
                        }
                        else -> throw WbHttpException(
                            resp.code,
                            resp.text,
                            when {
                                authFailed -> "部分账号登录态已失效（上游 401），请到「账号」页重新登录"
                                msg.isNotBlank() -> WbErrors.humanize(msg)
                                else -> "请求失败（HTTP ${resp.code}）"
                            },
                            code,
                        )
                    }
                }
                resp.text
            } catch (e: WbHttpException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw IOException("连接超时，请检查服务器地址与网络", e)
            } catch (e: IOException) {
                throw IOException("无法连接服务器，请检查网络与地址", e)
            }
        }

    override fun close() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    /** 已经读完 body、连接已归还的一次响应。 */
    private class CallResult(
        val successful: Boolean,
        val code: Int,
        val text: String,
        val headers: Map<String, String>,
    )

    /**
     * 可取消的请求。
     *
     * OkHttp 的阻塞式 `execute()` 不会被协程取消打断：用户点了「取消」也要等到读超时
     * （任务中心最坏 180–330 秒）才能回到前台，界面就一直停在「执行中」（issue #9）。
     * 这里改用 `enqueue` + [suspendCancellableCoroutine]：
     * - body 在 OkHttp 回调线程读完，不阻塞主线程；
     * - 协程取消时立刻 `call.cancel()` 断开 socket，阻塞中的读会马上失败，前端随即收掉转圈。
     */
    private suspend fun Call.awaitResult(): CallResult = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isCancelled) {
                    response.close()
                    return
                }
                val result = try {
                    response.use { r ->
                        CallResult(r.isSuccessful, r.code, r.body?.string().orEmpty(), r.headers.toMap())
                    }
                } catch (e: IOException) {
                    // 读 body 期间被取消：不打到调用方，协程本身已经是取消状态。
                    if (!cont.isCancelled) cont.resumeWithException(e)
                    return
                }
                if (!cont.isCancelled) cont.resume(result)
            }
        })
    }

    private fun parseErrorMessage(body: String): String? = try {
        val obj = Json.parseToJsonElement(body).jsonObject
        obj["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

/** 规范化用户输入的服务器地址：补 http://、去尾部斜杠、容忍误加的 /panel 路径。 */
fun normalizeServerUrl(input: String): String {
    var s = input.trim()
    if (s.isEmpty()) return ""
    if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
    s = s.trimEnd('/')
    if (s.endsWith("/panel/api")) s = s.removeSuffix("/panel/api")
    else if (s.endsWith("/panel")) s = s.removeSuffix("/panel")
    return s.trimEnd('/')
}

/** 面板 API 根：`<server>/panel/api`。 */
fun apiBase(url: String): String = normalizeServerUrl(url).trimEnd('/') + "/panel/api"
