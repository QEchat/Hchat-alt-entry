package h.Hchat.hooks.items.autoreply

import android.content.Context
import h.Hchat.preferences.HchatStorage
import org.json.JSONObject
import java.net.URI

/** Hermes owns its credentials and conversation settings; never writes the ordinary AI fields. */
class AutoReplyHermesSettings(context: Context?) {
    private val prefs = context?.let { HchatStorage.preferences(it, PREFS_NAME) }

    fun config(): AutoReplyHermesConfig {
        return decode(prefs?.getString(KEY_CONFIG, "").orEmpty()).remoteOnly()
    }

    fun save(value: AutoReplyHermesConfig) {
        val normalized = value.normalized().remoteOnly()
        val editor = prefs?.edit()?.putString(KEY_CONFIG, encode(normalized))
        check(editor?.commit() == true) {
            "Hermes 配置保存失败"
        }
    }

    companion object {
        const val PREFS_NAME = "Hchat_auto_reply_hermes"
        internal const val KEY_CONFIG = "config_v1"
        internal fun encode(value: AutoReplyHermesConfig): String = JSONObject().apply {
            put("apiKey", value.apiKey); put("apiBaseUrl", value.apiBaseUrl); put("apiPath", value.apiPath)
            put("model", value.model); put("systemPrompt", value.systemPrompt); put("stream", value.stream)
            put("clearContextOnSave", value.clearContextOnSave)
        }.toString()
        internal fun decode(raw: String): AutoReplyHermesConfig {
            if (raw.isBlank()) return AutoReplyHermesConfig()
            val obj = JSONObject(raw)
            return AutoReplyHermesConfig(
                apiKey = obj.optString("apiKey", ""),
                apiBaseUrl = obj.optString("apiBaseUrl", ""),
                apiPath = obj.optString("apiPath", AutoReplySettings.DEFAULT_AI_API_PATH),
                model = obj.optString("model", ""), systemPrompt = obj.optString("systemPrompt", ""),
                stream = obj.optBoolean("stream", true), clearContextOnSave = obj.optBoolean("clearContextOnSave", true)
            ).normalized()
        }
    }
}

data class AutoReplyHermesConfig(
    val apiKey: String = "",
    val apiBaseUrl: String = "",
    val apiPath: String = AutoReplySettings.DEFAULT_AI_API_PATH,
    val model: String = "",
    val systemPrompt: String = "",
    val stream: Boolean = true,
    val clearContextOnSave: Boolean = true
) {
    fun normalized(): AutoReplyHermesConfig = copy(
        apiKey = AutoReplyHermesAccessToken.normalize(apiKey), apiBaseUrl = apiBaseUrl.trim(),
        apiPath = apiPath.trim().ifBlank { AutoReplySettings.DEFAULT_AI_API_PATH }, model = model.trim()
    )
    fun remoteOnly(): AutoReplyHermesConfig = normalized().let {
        val host = runCatching { URI(it.apiBaseUrl).host?.lowercase() }.getOrNull()
        val local = isDeviceHost(host)
        if (local) it.copy(apiBaseUrl = "", apiKey = "", model = "") else it
    }
    fun connectionFingerprint(): String = listOf(apiBaseUrl, apiPath, apiKey, model).joinToString("\u0000")
    fun toAiConfig(): AutoReplyAiConfig = normalized().let {
        AutoReplyAiConfig(it.apiKey, it.apiBaseUrl, it.apiPath, it.model, it.systemPrompt, 0, it.stream, true)
    }
}

/** Pure host check: never resolves DNS or opens a connection. */
internal fun isDeviceHost(host: String?): Boolean {
    val value = host?.lowercase()?.trim('[', ']')?.trimEnd('.') ?: return false
    return value == "localhost" || value.endsWith(".localhost") || value == "::1" ||
        value == "0:0:0:0:0:0:0:1" || value == "0.0.0.0" || value == "::" ||
        Regex("127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}").matches(value)
}
