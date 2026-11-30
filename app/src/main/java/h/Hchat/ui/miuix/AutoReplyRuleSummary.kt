package h.Hchat.ui.miuix

import h.Hchat.hooks.items.autoreply.AutoReplyRule
import h.Hchat.hooks.items.autoreply.AutoReplySettings

internal fun autoReplyChatScopeLabel(chatScope: Int): String =
    if (chatScope == AutoReplySettings.TARGET_GROUP) "群聊" else "私聊"

internal fun autoReplyRuleCountSummary(rules: List<AutoReplyRule>, chatScope: Int): String {
    val scoped = rules.filter { it.chatScope == chatScope }
    return if (scoped.isEmpty()) "暂无规则" else "${scoped.size} 条规则，${scoped.count { it.enabled }} 条启用"
}

/** 列表只描述本条规则的渠道和条件，不借用另一类规则的默认值。 */
internal fun autoReplyRuleTriggerSummary(rule: AutoReplyRule): String = buildList {
    val keyword = if (rule.matchType == AutoReplySettings.MATCH_ANY) "任意消息"
        else rule.keyword.ifBlank { "未填关键词" }
    add("${autoReplyChatScopeLabel(rule.chatScope)}：$keyword")
    if (rule.excludedKeywords.isNotBlank()) {
        add("排除词：${rule.excludedKeywords}")
    }
    if (rule.chatScope == AutoReplySettings.TARGET_GROUP) {
        when (rule.atTrigger) {
            AutoReplySettings.AT_ME -> add("@我触发")
            AutoReplySettings.AT_ALL -> add("@全体触发")
        }
    }
    if (rule.patTrigger == AutoReplySettings.PAT_ME) add("被拍一拍触发")
}.joinToString(" · ")
