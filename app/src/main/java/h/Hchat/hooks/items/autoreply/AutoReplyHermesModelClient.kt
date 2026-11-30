package h.Hchat.hooks.items.autoreply

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/** Uses the same Android HTTP transport and protocol headers as the plugin Agent. */
internal object AutoReplyHermesModelClient {
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()

    fun normalizedGatewayBase(input: String): String {
        val url = input.trim().toHttpUrlOrNull() ?: error("服务器 Gateway 地址无效")
        require(url.scheme == "https" || url.scheme == "http") { "服务器地址仅支持 HTTP 或 HTTPS" }
        require(url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null) {
            "服务器地址不能包含账号、密码、查询参数或片段"
        }
        var path = url.encodedPath.trimEnd('/')
        path = when {
            path.endsWith("/chat/completions") -> path.removeSuffix("/chat/completions")
            path.endsWith("/models") -> path.removeSuffix("/models")
            path.isEmpty() -> "/v1"
            path == "/v1" || path.endsWith("/v1") -> path
            else -> "$path/v1"
        }
        return url.newBuilder().encodedPath(path).build().toString().trimEnd('/')
    }

    /** Reads model aliases from Hermes itself; this is not an upstream provider URL. */
    fun gatewayModels(base: String, gatewayKey: String): List<String> {
        val token = gatewayKey.trim()
        require(token.isNotBlank() && token.all { it.code in 33..126 }) { "服务器访问令牌含空白或无效字符" }
        val normalized = normalizedGatewayBase(base)
        val url = normalized.toHttpUrlOrNull()!!.newBuilder().addPathSegments("models").build()
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token")
            .header("Accept", "application/json").get().build()
        return try {
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) {
                    when (response.code) {
                        401, 403 -> "服务器拒绝访问（HTTP ${response.code}），请检查 Gateway API Key"
                        in 300..399 -> "服务器返回 HTTP ${response.code} 重定向，请填写最终 API 地址"
                        404, 405 -> "服务器未开放 Hermes /v1/models API，请检查 Gateway 配置和反向代理路径"
                        else -> "服务器返回 HTTP ${response.code}，无法获取模型列表"
                    }
                }
                val source = response.body?.source() ?: error("服务器未返回模型列表")
                source.request(2L * 1024 * 1024 + 1)
                val raw = source.buffer.readByteArray()
                check(raw.size <= 2 * 1024 * 1024) { "服务器模型列表响应过大" }
                val parsed = runCatching { JSONObject(raw.toString(Charsets.UTF_8)) }.getOrNull()
                    ?: error("服务器返回的模型列表不是有效 JSON")
                val data = parsed.optJSONArray("data") ?: error("Hermes Gateway 未返回模型列表")
                parseModels(data, token).also { require(it.isNotEmpty()) { "Hermes Gateway 返回的模型列表为空" } }
            }
        } catch (_: SocketTimeoutException) {
            error("连接服务器超时，请检查域名、网络和反向代理")
        } catch (_: IOException) {
            error("无法连接服务器，请检查地址、端口和网络；HTTPS 地址还需检查证书")
        }
    }

    private fun parseModels(entries: JSONArray, secret: String): List<String> = (0 until entries.length()).mapNotNull { index ->
        when (val item = entries.opt(index)) {
            is String -> item
            is JSONObject -> item.optString("id").ifBlank { item.optString("name") }
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() && it.length <= 512 && secret !in it && it.none { c -> c.code < 32 } }
    }.distinct().sorted()
}
