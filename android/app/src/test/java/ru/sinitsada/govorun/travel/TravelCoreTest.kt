package ru.sinitsada.govorun.travel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sinitsada.govorun.travel.asr.HandsFreePolicy
import ru.sinitsada.govorun.travel.asr.LidDetectionResult
import ru.sinitsada.govorun.travel.data.ModelSecurity
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.SanyaPhrasebook
import ru.sinitsada.govorun.travel.data.SemverUtils
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.sinitsada.govorun.travel.model.FoodPreference
import ru.sinitsada.govorun.travel.model.HandsFreePhase
import ru.sinitsada.govorun.travel.model.MicInputMode
import ru.sinitsada.govorun.travel.model.PhraseCategory
import ru.sinitsada.govorun.travel.model.QuickChineseReplies
import ru.sinitsada.govorun.travel.model.ThemeMode
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TravelSettings
import ru.sinitsada.govorun.travel.model.TtsBackendMode
import ru.sinitsada.govorun.travel.model.UiLanguage
import ru.sinitsada.govorun.travel.ocr.MenuPriceParser
import ru.sinitsada.govorun.travel.translate.HyMtPromptBuilder
import ru.sinitsada.govorun.travel.ui.i18n.AppStrings
import java.io.File

class TravelCoreTest {

    @Test
    fun hyMt3PromptFollowsOfficialTemplateWithStyleAndGlossary() {
        val ruToZh = HyMtPromptBuilder.buildTranslationPrompt(
            text = "Без острого, пожалуйста",
            sourceLang = TravelLanguage.RU,
            targetLang = TravelLanguage.ZH,
            style = TranslationStyle.CONCISE
        )
        assertTrue(ruToZh.startsWith("<｜hy_begin▁of▁sentence｜><｜hy_User｜>"))
        assertTrue(ruToZh.contains("将以下文本翻译为中文"))
        assertTrue(ruToZh.endsWith("<｜hy_Assistant｜>"))

        val politeWithGlossary = HyMtPromptBuilder.buildTranslationPrompt(
            text = "Довезите до Ялунвань",
            sourceLang = TravelLanguage.RU,
            targetLang = TravelLanguage.ZH,
            style = TranslationStyle.POLITE,
            glossary = listOf("Ялунвань" to "亚龙湾")
        )
        assertTrue(politeWithGlossary.contains("参考下面的翻译"))
        assertTrue(politeWithGlossary.contains("Ялунвань 翻译成 亚龙湾"))
        assertTrue(politeWithGlossary.contains("礼貌正式"))
        assertTrue(politeWithGlossary.endsWith("<｜hy_Assistant｜>"))

        val ocrPrompt = HyMtPromptBuilder.buildMenuOcrPrompt("宫保鸡丁 ¥48")
        assertTrue(ocrPrompt.contains("OCR"))
        assertTrue(ocrPrompt.endsWith("<｜hy_Assistant｜>"))
    }

    @Test
    fun hyMtOutputCleanerStripsSpecialMarkersAndQuotes() {
        val raw = "«不要辣»<｜hy_place▁holder▁no▁2｜>  "
        assertEquals("不要辣", HyMtPromptBuilder.cleanOutput(raw))
    }

    @Test
    fun menuPriceParserExtractsYuanAmounts() {
        assertEquals(68f, MenuPriceParser.extractYuanPrice("清蒸石斑鱼 ¥68") ?: 0f, 0.01f)
        assertEquals(128.5f, MenuPriceParser.extractYuanPrice("大龙虾 ￥128.5/斤") ?: 0f, 0.01f)
        assertEquals(45f, MenuPriceParser.extractYuanPrice("海南鸡饭 45元") ?: 0f, 0.01f)
        assertEquals(30f, MenuPriceParser.extractYuanPrice("RMB 30 套餐") ?: 0f, 0.01f)
        assertNull(MenuPriceParser.extractYuanPrice("不要辣 不要香菜"))
    }

    @Test
    fun handsFreePolicyResolvesRuAndZhTurns() {
        val sureZh = LidDetectionResult(TravelLanguage.ZH, probRu = 0.05f, probZh = 0.92f, probOther = 0.03f, speechSeconds = 1.1f)
        assertEquals(TravelLanguage.ZH, HandsFreePolicy.resolveLanguage(sureZh, TravelLanguage.RU, isFinal = false))
        assertEquals(TravelLanguage.ZH, HandsFreePolicy.shouldSwitchTranscriptEngine(TravelLanguage.RU, sureZh))

        val unsure = LidDetectionResult(TravelLanguage.RU, probRu = 0.42f, probZh = 0.39f, probOther = 0.19f, speechSeconds = 0.5f)
        assertNull(HandsFreePolicy.resolveLanguage(unsure, TravelLanguage.RU, isFinal = false))
        assertEquals(TravelLanguage.ZH, HandsFreePolicy.resolveLanguage(unsure, TravelLanguage.RU, isFinal = true))
        assertNull(HandsFreePolicy.shouldSwitchTranscriptEngine(TravelLanguage.RU, unsure))
    }

    @Test
    fun settingsPresetsConfigureToggleGroupsCleanly() {
        val minimal = TravelSettings().applyMinimalPreset()
        assertFalse(minimal.enableQuickChips)
        assertFalse(minimal.showQuickRepliesOnSignboard)

        val battery = TravelSettings().applyBatteryPreset()
        assertFalse(battery.enableWaveformAnimation)
        assertEquals(5, battery.autoUnloadMinutes)

        val full = minimal.applyFullPreset()
        assertTrue(full.enableQuickChips)
        assertTrue(full.enableInteractiveMenuOverlay)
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
    fun modelSecurityValidatesAllDownloadSpecsAndSha256() {
        for (spec in OfflineModelManager.ALL_DOWNLOADABLE) {
            assertTrue("Bad URL for ${spec.id}", ModelSecurity.isAllowedDownloadUrl(spec.url))
            for (mirror in spec.mirrorUrls) {
                assertTrue("Bad mirror URL for ${spec.id}: $mirror", ModelSecurity.isAllowedDownloadUrl(mirror))
            }
            assertNotNull("Missing SHA-256 for ${spec.id}", spec.expectedSha256)
            assertEquals("Invalid SHA-256 len for ${spec.id}", 64, spec.expectedSha256?.length)
        }
        assertTrue(SemverUtils.isNewer("v2.0.1", "2.0.0"))
        assertTrue(SemverUtils.isNewer("2.1.0", "2.0.9"))
        assertTrue(SemverUtils.isNewer("2.0.1", "2.0.1-debug"))
        assertFalse(SemverUtils.isNewer("2.0.1-beta.1", "2.0.1"))
        assertFalse(SemverUtils.isNewer("2.foo.1", "2.0.0"))
        assertFalse(SemverUtils.isNewer("2.0.0", "2.0.0"))
        assertTrue(ModelSecurity.isValidVersionName("2.0.2"))
        assertFalse(ModelSecurity.isValidVersionName("../2.0.2"))
        assertTrue(ModelSecurity.isValidSha1Hex("b3c9fc7d8f0270eaeae847dfb85d43e81450308f"))
        assertFalse(ModelSecurity.isValidSha1Hex("bad-sha"))
        assertEquals(
            "a".repeat(64),
            SemverUtils.parseExpectedSha256("${"a".repeat(64)}  GovorunTravel-arm64.apk\n", "GovorunTravel-arm64.apk")
        )
        assertFalse(ModelSecurity.isAllowedDownloadUrl("http://huggingface.co/model.gguf"))
        assertFalse(ModelSecurity.isAllowedDownloadUrl("https://evil.example.com/model.gguf"))
        assertTrue(ModelSecurity.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/test/app.apk"))

        val tmp = File.createTempFile("govorun_sha1_", ".bin")
        try {
            tmp.writeBytes("hello\n".toByteArray(Charsets.UTF_8))
            assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", ModelSecurity.computeGitBlobSha1(tmp))
        } finally {
            tmp.delete()
        }

        val base = File("/tmp/govorun_test_dir")
        assertNotNull(ModelSecurity.safeChildFile(base, "voice/model.onnx"))
        assertNull(ModelSecurity.safeChildFile(base, "../escape.onnx"))
        assertNull(ModelSecurity.safeChildFile(base, "/etc/passwd"))
    }

    @Test
    fun uiLanguageDefaultsSerializationAndAllStringsComplete() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val defaults = TravelSettings()
        assertEquals(UiLanguage.RU, defaults.uiLanguage)
        assertFalse(defaults.uiLanguageSelected)

        // Old settings JSON without uiLanguage / uiLanguageSelected must still trigger first-launch picker
        val upgraded = json.decodeFromString<TravelSettings>("""{"flipTopHalf":true}""")
        assertEquals(UiLanguage.RU, upgraded.uiLanguage)
        assertFalse(upgraded.uiLanguageSelected)

        val picked = defaults.copy(uiLanguage = UiLanguage.ZH, uiLanguageSelected = true)
        val roundTrip = json.decodeFromString<TravelSettings>(json.encodeToString(picked))
        assertEquals(UiLanguage.ZH, roundTrip.uiLanguage)
        assertTrue(roundTrip.uiLanguageSelected)

        for (lang in UiLanguage.entries) {
            val s = AppStrings.forLanguage(lang)
            assertEquals(lang, s.uiLanguage)
            assertTrue(s.tabDialogue.isNotBlank())
            assertTrue(s.tabCards.isNotBlank())
            assertTrue(s.tabPhoto.isNotBlank())
            assertTrue(s.tabReady.isNotBlank())
            assertTrue(s.tabModels.isNotBlank())
            assertTrue(s.handsFreeIdleReady.isNotBlank())
            assertTrue(s.handsFreeRetry.isNotBlank())
            assertTrue(s.languageCardTitle.isNotBlank())
            for (phase in HandsFreePhase.entries) {
                assertTrue(s.handsFreePhaseLabel(phase).isNotBlank())
            }
            for (mode in MicInputMode.entries) {
                assertTrue(s.micInputModeChip(mode).isNotBlank())
                assertTrue(s.micInputModeSubtitle(mode).isNotBlank())
            }
            for (tm in ThemeMode.entries) {
                assertTrue(s.themeModeTitle(tm).isNotBlank())
            }
            for (st in TranslationStyle.entries) {
                assertTrue(s.translationStyleTitle(st).isNotBlank())
                assertTrue(s.translationStyleShort(st).isNotBlank())
            }
            for (tts in TtsBackendMode.entries) {
                assertTrue(s.ttsModeTitle(tts).isNotBlank())
            }
            for (cat in PhraseCategory.entries) {
                assertTrue(s.phraseCategoryShort(cat).isNotBlank())
            }
            for (pref in FoodPreference.entries) {
                assertTrue(s.foodPrefLabel(pref).isNotBlank())
            }
            for (reply in QuickChineseReplies.items) {
                assertTrue(s.quickReplyLabel(reply).isNotBlank())
            }
            for (spec in OfflineModelManager.ALL_DOWNLOADABLE) {
                assertTrue(s.assetTitle(spec).isNotBlank())
                assertTrue(s.assetSubtitle(spec).isNotBlank())
            }
        }
    }

    @Test
    fun handsFreePolicyHandlesSilentAndLowConfidenceFrames() {
        val silent = LidDetectionResult(null, probRu = 0f, probZh = 0f, probOther = 1f, speechSeconds = 0f)
        assertNull(HandsFreePolicy.resolveLanguage(silent, TravelLanguage.RU, isFinal = false))
        assertEquals(TravelLanguage.ZH, HandsFreePolicy.resolveLanguage(silent, TravelLanguage.RU, isFinal = true))
        assertEquals(TravelLanguage.RU, HandsFreePolicy.resolveLanguage(silent, null, isFinal = true))
        assertNull(HandsFreePolicy.shouldSwitchTranscriptEngine(TravelLanguage.ZH, silent))
    }
}
