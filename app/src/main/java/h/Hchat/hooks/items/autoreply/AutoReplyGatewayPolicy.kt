package h.Hchat.hooks.items.autoreply

import java.security.MessageDigest

/** Pure request identity policy; never put raw account/contact identifiers on the wire. */
internal object AutoReplyGatewayPolicy {
    data class Identity(val sessionKey: String, val sessionId: String, val idempotencyKey: String)

    fun identity(
        account: String,
        talker: String,
        messageId: Long,
        cycle: String,
        backend: String,
        serverMessageId: Long = 0L
    ): Identity? {
        if (account.isBlank() || talker.isBlank() || cycle.isBlank()) return null
        // AddMsg 实时事件尚未落库，本地 ID 为 0；优先服务器 ID 保持入库前后身份一致。
        val messageKey = when {
            serverMessageId > 0L -> "svr:$serverMessageId"
            messageId > 0L -> "local:$messageId"
            else -> return null
        }
        val key = digest("hchat-channel", account, talker)
        val sessionId = digest("hchat-transcript", key, backend, cycle)
        return Identity(
            key,
            sessionId,
            digest("hchat-message", key, sessionId, messageKey)
        )
    }

    fun scope(account: String, talker: String, backend: String): String =
        digest("hchat-history", account, talker, backend)

    /** Keep the current user question even when history retention is disabled. */
    fun <T> trim(history: MutableList<T>, contextLimit: Int, role: (T) -> String) {
        val hasSystem = history.firstOrNull()?.let(role) == "system"
        val max = if (contextLimit <= 0) {
            (if (history.lastOrNull()?.let(role) == "user") 1 else 0) + if (hasSystem) 1 else 0
        } else contextLimit * 2 + if (hasSystem) 1 else 0
        while (history.size > max) history.removeAt(if (hasSystem) 1 else 0)
    }

    fun shouldSkip(outgoing: Boolean, accountReady: Boolean, senderIsSelf: Boolean): Boolean =
        outgoing || !accountReady || senderIsSelf

    fun acceptsCompletion(reason: String?, completed: Boolean?, partial: Boolean, failed: Boolean): Boolean =
        reason == "stop" && completed != false && !partial && !failed

    fun shouldSendReply(requestCycle: String, currentCycle: String): Boolean = requestCycle == currentCycle

    /** Buffer text until the complete SSE envelope has arrived; partial tool runs are not replies. */
    class StreamReply(private val requireComplete: Boolean) {
        private val text = StringBuilder()
        private var stopped = false
        private var done = false
        private var failed = false

        fun append(content: String?, reason: String?, completed: Boolean?, partial: Boolean, error: Boolean) {
            if (content != null) text.append(content)
            if (!reason.isNullOrBlank() && reason != "null") {
                if (reason == "stop") stopped = true else failed = true
            }
            if (completed == false || partial || error) failed = true
        }

        fun malformed() { failed = true }
        fun finish() { done = true }

        fun result(): String? = text.toString().takeIf {
            it.isNotBlank() && (!requireComplete || (done && stopped && !failed))
        }
    }

    private fun digest(vararg values: String): String {
        val text = values.joinToString("") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
}
