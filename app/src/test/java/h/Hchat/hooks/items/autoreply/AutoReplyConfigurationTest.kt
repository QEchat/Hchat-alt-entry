package h.Hchat.hooks.items.autoreply

import h.Hchat.preferences.HchatStorage
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoReplyConfigurationTest {
    @Test fun sharedRuleSplitsOnceWithoutChangingDisabledStateOrReplyType() {
        val legacy = """[{"id":"shared","enabled":false,"atTrigger":1,"steps":[{"id":"reply","mode":10}]}]"""
        val migrated = AutoReplySettings.parseRules(legacy)
        assertEquals(2, migrated.size)
        val group = migrated.single { it.chatScope == AutoReplySettings.TARGET_GROUP }
        val direct = migrated.single { it.chatScope == AutoReplySettings.TARGET_PRIVATE }
        assertNotEquals(group.id, direct.id)
        assertEquals(AutoReplySettings.AT_ME, group.atTrigger)
        assertEquals(AutoReplySettings.AT_NONE, direct.atTrigger)
        assertTrue(migrated.none { it.enabled })
        assertTrue(migrated.all { it.steps.single().mode == AutoReplySettings.REPLY_ZHILIA_AI })
        assertEquals(migrated, AutoReplySettings.parseRules(legacy))
        assertEquals(migrated, AutoReplySettings.parseRules(AutoReplySettings.encodeRules(migrated)))
    }

    @Test fun targetedLegacyRulesDoNotExpandToAnotherAudience() {
        val official = AutoReplySettings.TARGET_OFFICIAL
        val raw = """[{"id":"room","targetMode":${AutoReplySettings.TARGET_GROUP}},{"id":"official","targetMode":$official}]"""
        val rules = AutoReplySettings.parseRules(raw)
        assertEquals(2, rules.size)
        assertEquals(AutoReplySettings.TARGET_GROUP, rules.single { it.targetMode == AutoReplySettings.TARGET_GROUP }.chatScope)
        assertEquals(AutoReplySettings.TARGET_PRIVATE, rules.single { it.targetMode == official }.chatScope)
    }

    @Test fun hermesStartsEmptyAndPersistsWithoutModifyingExistingAiCredentials() {
        val context = RuntimeEnvironment.getApplication()
        val existing = HchatStorage.preferences(context, AutoReplySettings.PREFS_NAME)
        val isolated = HchatStorage.preferences(context, AutoReplyHermesSettings.PREFS_NAME)
        val oldKey = UUID.randomUUID().toString()
        existing.edit().putString(AutoReplySettings.KEY_AI_API_KEY, oldKey).commit()
        try {
            val settings = AutoReplyHermesSettings(context)
            assertTrue(settings.config().apiKey.isEmpty())
            assertTrue(settings.config().apiBaseUrl.isEmpty())
            val draft = AutoReplyHermesConfig(apiBaseUrl = "https://hermes.example.invalid/v1",
                apiKey = UUID.randomUUID().toString(), model = "test-model")
            settings.save(draft)
            assertEquals(draft, AutoReplyHermesSettings(context).config())
            assertEquals(oldKey, existing.getString(AutoReplySettings.KEY_AI_API_KEY, null))
            assertNotEquals(AutoReplySettings.REPLY_ZHILIA_AI, AutoReplySettings.REPLY_HERMES_AGENT)
        } finally {
            isolated.edit().clear().commit()
            existing.edit().remove(AutoReplySettings.KEY_AI_API_KEY).commit()
        }
    }
}
