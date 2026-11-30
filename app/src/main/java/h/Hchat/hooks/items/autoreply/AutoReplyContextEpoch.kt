package h.Hchat.hooks.items.autoreply

import java.util.UUID

/** 每个后端独立失效；不持 monitor 调用宿主 API，已提交的调用无法撤回。 */
internal class AutoReplyContextEpoch {
    @Volatile private var epoch = UUID.randomUUID().toString()
    fun current(): String = epoch
    fun isCurrent(value: String): Boolean = value == epoch
    fun clear(release: () -> Unit = {}) {
        epoch = UUID.randomUUID().toString()
        release()
    }
    fun <T> ifCurrent(value: String, fallback: T, accountValid: () -> Boolean = { true }, action: () -> T): T =
        if (isCurrent(value) && accountValid() && isCurrent(value)) action() else fallback
}
