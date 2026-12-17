package ru.sinitsada.govorun.travel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sinitsada.govorun.travel.data.ModelSecurity
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.SanyaPhrasebook
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.translate.HyMtPromptBuilder
import java.io.File

class TravelCoreTest {

    @Test
    fun hyMtPromptFollowsOfficialTemplate() {
        val ruToZh = HyMtPromptBuilder.buildTranslationPrompt(
            text = "Без острого, пожалуйста",
            sourceLang = TravelLanguage.RU,
            targetLang = TravelLanguage.ZH
        )
        assertTrue(ruToZh.startsWith("<｜hy_begin▁of▁sentence｜><｜hy_User｜>"))
        assertTrue(ruToZh.contains("将以下文本翻译为中文"))
        assertTrue(ruToZh.endsWith("<｜hy_Assistant｜>"))

        val zhToRu = HyMtPromptBuilder.buildTranslationPrompt(
            text = "请打表",
            sourceLang = TravelLanguage.ZH,
            targetLang = TravelLanguage.RU
        )
        assertTrue(zhToRu.contains("将以下文本翻译为俄语"))
        assertTrue(zhToRu.endsWith("<｜hy_Assistant｜>"))
    }

    @Test
    fun hyMtOutputCleanerStripsSpecialMarkersAndQuotes() {
        val raw = "«不要辣»<｜hy_place▁holder▁no▁2｜>  "
        assertEquals("不要辣", HyMtPromptBuilder.cleanOutput(raw))
    }

    @Test
    fun phrasebookHasValidSanyaCardsAndInstantLookup() {
        assertTrue(SanyaPhrasebook.defaultCards.size >= 30)
        for (card in SanyaPhrasebook.defaultCards) {
            assertTrue("Missing RU in ${card.id}", card.ru.isNotBlank())
            assertTrue("Missing ZH in ${card.id}", card.zh.isNotBlank())
        }
        val hit = SanyaPhrasebook.quickExactMatchRuToZh("Счёт, пожалуйста!")
        assertNotNull(hit)
        assertEquals("服务员，买单！", hit?.zh)
    }

    @Test
    fun modelSecurityValidatesUrlsAndPaths() {
        assertTrue(ModelSecurity.isAllowedDownloadUrl(OfflineModelManager.HY_MT_SPEC.url))
        assertTrue(ModelSecurity.isAllowedDownloadUrl(OfflineModelManager.TTS_ZH_SPEC.url))
        assertTrue(ModelSecurity.isAllowedDownloadUrl(OfflineModelManager.TTS_RU_SPEC.url))
        assertFalse(ModelSecurity.isAllowedDownloadUrl("http://huggingface.co/model.gguf"))
        assertFalse(ModelSecurity.isAllowedDownloadUrl("https://evil.example.com/model.gguf"))

        val base = File("/tmp/govorun_test_dir")
        assertNotNull(ModelSecurity.safeChildFile(base, "voice/model.onnx"))
        assertNull(ModelSecurity.safeChildFile(base, "../escape.onnx"))
        assertNull(ModelSecurity.safeChildFile(base, "/etc/passwd"))
    }
}
