package h.Hchat.ui.miuix

import android.content.Context
import h.Hchat.hooks.items.autoreply.AutoReplyHermesSettings
import h.Hchat.hooks.items.autoreply.AutoReplySettings

/** 只展示本地配置状态，不访问模型、不输出地址或凭据。 */
internal fun autoReplyAiSummaries(context: Context): Map<Int, String> {
    val settings = AutoReplySettings(context)
    val hermes = runCatching {
        val config = AutoReplyHermesSettings(context).config()
        val filled = config.apiBaseUrl.isNotBlank() && config.apiKey.isNotBlank() && config.model.isNotBlank()
        "Hermes Agent · ${config.model.ifBlank { "未选择模型" }} · " +
            if (filled) "配置已填写，连通性需测试" else "配置待完善"
    }.getOrDefault("Hermes Agent · 配置读取失败，请到 AI 配置检查")
    val zhilia = runCatching {
        val config = settings.aiConfig()
        val filled = config.apiBaseUrl.isNotBlank() && config.apiKey.isNotBlank() && config.model.isNotBlank()
        "智聊 AI · ${config.model.ifBlank { "未选择模型" }} · " +
            if (filled) "配置已填写，连通性需测试" else "配置待完善"
    }.getOrDefault("智聊 AI · 配置读取失败，请到 AI 配置检查")
    val xiaozhi = runCatching {
        val config = settings.xiaozhiConfig()
        val model = if (config.consoleModel.isBlank()) "模型由服务端决定" else "模型记录：${config.consoleModel}"
        "$model · " + if (config.serveUrl.isNotBlank()) "连接地址已填写，连通性需测试" else "连接地址待填写"
    }.getOrDefault("配置读取失败，请到 AI 配置检查")
    return mapOf(
        AutoReplySettings.REPLY_HERMES_AGENT to hermes,
        AutoReplySettings.REPLY_ZHILIA_AI to zhilia,
        AutoReplySettings.REPLY_XIAOZHI_AI to "小智文字 · $xiaozhi",
        AutoReplySettings.REPLY_XIAOZHI_VOICE to "小智语音 · $xiaozhi"
    )
}
