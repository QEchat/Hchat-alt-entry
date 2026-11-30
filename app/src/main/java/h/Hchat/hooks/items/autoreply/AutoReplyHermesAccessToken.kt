package h.Hchat.hooks.items.autoreply

/** Gateway bearer tokens are single-line ASCII; clipboard wrapping is not part of a token. */
internal object AutoReplyHermesAccessToken {
    fun normalize(value: String): String = value.replace("\r", "").replace("\n", "").trim()

    fun requireValid(value: String): String {
        val token = normalize(value)
        require(token.isNotBlank()) { "访问令牌为空，请填写服务器 Hermes 的 API_SERVER_KEY" }
        require(token.all { it.code in 0x21..0x7e }) {
            "访问令牌含空格、控制字符或非 ASCII 字符，请粘贴完整 Gateway API_KEY"
        }
        return token
    }
}
