package h.Hchat.hooks.items.autoreply

import java.util.regex.Pattern

/** 配置入口的完整性检查；不代表模型连通、文件存在或实际消息一定命中。 */
object AutoReplyRuleReadiness {
    fun stepIssue(step: AutoReplyStep): String? = when (step.mode) {
        AutoReplySettings.REPLY_ZHILIA_AI,
        AutoReplySettings.REPLY_HERMES_AGENT,
        AutoReplySettings.REPLY_XIAOZHI_AI,
        AutoReplySettings.REPLY_XIAOZHI_VOICE -> null
        AutoReplySettings.REPLY_TEXT,
        AutoReplySettings.REPLY_IMAGE,
        AutoReplySettings.REPLY_VOICE,
        AutoReplySettings.REPLY_VOICE_RANDOM_FOLDER,
        AutoReplySettings.REPLY_EMOJI,
        AutoReplySettings.REPLY_VIDEO,
        AutoReplySettings.REPLY_FILE,
        AutoReplySettings.REPLY_FAVORITE,
        AutoReplySettings.REPLY_CARD,
        AutoReplySettings.REPLY_INVITE_GROUP,
        AutoReplySettings.REPLY_XML -> if (step.content.isBlank()) "请填写回复内容或选择要发送的内容" else null
        AutoReplyStepSelection.AI_UNSELECTED -> "尚未选择 AI 提供方，请先选择"
        AutoReplyStepSelection.OTHER_UNSELECTED -> "尚未选择具体回复类型，请先选择"
        else -> "尚未选择有效的回复方式，请先选择"
    }

    fun firstInvalidStep(steps: List<AutoReplyStep>): Int = steps.indexOfFirst { stepIssue(it) != null }

    fun ruleIssue(rule: AutoReplyRule): String? {
        if (rule.chatScope !in setOf(AutoReplySettings.TARGET_GROUP, AutoReplySettings.TARGET_PRIVATE)) {
            return "请先选择群聊或私聊规则"
        }
        if ((rule.chatScope == AutoReplySettings.TARGET_GROUP && rule.targetMode in setOf(AutoReplySettings.TARGET_PRIVATE, AutoReplySettings.TARGET_OFFICIAL)) ||
            (rule.chatScope == AutoReplySettings.TARGET_PRIVATE && rule.targetMode == AutoReplySettings.TARGET_GROUP)) {
            return "生效范围与规则聊天类型不一致，请重新选择"
        }
        if (rule.steps.isEmpty()) return "请先添加回复步骤"
        val invalid = firstInvalidStep(rule.steps)
        if (invalid >= 0) return "第 ${invalid + 1} 条回复：${stepIssue(rule.steps[invalid])}"
        if (rule.targetMode == AutoReplySettings.TARGET_SPECIFIC &&
            !(if (rule.chatScope == AutoReplySettings.TARGET_GROUP) AutoReplySettings.hasGroupTargets(rule)
              else AutoReplySettings.hasPrivateTargets(rule))) {
            return "请先选择生效名单"
        }
        if (rule.matchType != AutoReplySettings.MATCH_ANY && rule.patTrigger != AutoReplySettings.PAT_ME) {
            val keywords = rule.keyword.split('|', '，', ',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            if (rule.keyword.isBlank() || (rule.matchType != AutoReplySettings.MATCH_REGEX && keywords.isEmpty())) {
                return "请填写触发关键词，或选择任意消息"
            }
            if (rule.matchType == AutoReplySettings.MATCH_REGEX && runCatching { Pattern.compile(rule.keyword) }.isFailure) {
                return "正则表达式格式有误，请修改关键词"
            }
        }
        return null
    }

    fun enableIssue(rules: List<AutoReplyRule>): String? = when {
        rules.isEmpty() -> "请先新增回复规则，设置生效范围和回复步骤"
        rules.none { it.enabled } -> "请先启用至少一条回复规则"
        rules.none { it.enabled && ruleIssue(it) == null } -> "请先完善已启用规则的回复步骤和生效名单"
        else -> null
    }
}
