package h.Hchat.hooks.items.autoreply

/** 工作线程的嵌套有效条件；不持锁调用宿主 API，避免其切回主线程时死锁。 */
internal class AutoReplyWorkGuard {
    private val conditions = ThreadLocal<() -> Boolean>()

    fun isCurrent(): Boolean = conditions.get()?.invoke() != false

    /** 交给异步回调时保留原任务条件，而不是读取回调线程的 ThreadLocal。 */
    fun capture(): () -> Boolean = conditions.get() ?: { true }

    fun <T> withCondition(condition: () -> Boolean, action: () -> T): T {
        val previous = conditions.get()
        conditions.set { previous?.invoke() != false && condition() }
        return try {
            action()
        } finally {
            if (previous == null) conditions.remove() else conditions.set(previous)
        }
    }

    /** 只保证尚未提交的调用被阻止；宿主已接收的调用无法撤回。 */
    fun send(action: () -> Boolean): Boolean = isCurrent() && action()
}
