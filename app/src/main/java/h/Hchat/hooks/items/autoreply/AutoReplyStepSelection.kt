package h.Hchat.hooks.items.autoreply

import java.util.UUID

/** 仅用于新步骤草稿；旧步骤的数值类型和解析默认值保持兼容。 */
object AutoReplyStepSelection {
    const val UNSELECTED = -2
    const val AI_UNSELECTED = -3
    const val OTHER_UNSELECTED = -4
    const val CATEGORY_AI = 0
    const val CATEGORY_TEXT = 1
    const val CATEGORY_OTHER = 2

    fun newStep(): AutoReplyStep = AutoReplyStep(
        id = UUID.randomUUID().toString(), mode = UNSELECTED, content = ""
    )

    fun category(mode: Int): Int = when {
        mode == AI_UNSELECTED || AutoReplySettings.isAiReplyMode(mode) -> CATEGORY_AI
        mode == AutoReplySettings.REPLY_TEXT -> CATEGORY_TEXT
        mode == OTHER_UNSELECTED || mode in AutoReplySettings.REPLY_IMAGE..AutoReplySettings.REPLY_XML ||
            mode == AutoReplySettings.REPLY_FAVORITE -> CATEGORY_OTHER
        else -> -1
    }

    fun selectCategory(step: AutoReplyStep, value: Int): AutoReplyStep {
        if (value == category(step.mode)) return step
        val mode = when (value) {
            CATEGORY_AI -> AI_UNSELECTED
            CATEGORY_TEXT -> AutoReplySettings.REPLY_TEXT
            CATEGORY_OTHER -> OTHER_UNSELECTED
            else -> UNSELECTED
        }
        return step.copy(mode = mode, content = "")
    }

    fun selectMode(step: AutoReplyStep, mode: Int): AutoReplyStep =
        if (step.mode == mode) step else step.copy(mode = mode, content = "")
}
