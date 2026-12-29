package ru.sinitsada.govorun.travel.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.FoodPreference
import ru.sinitsada.govorun.travel.model.HandsFreePhase
import ru.sinitsada.govorun.travel.model.MicInputMode
import ru.sinitsada.govorun.travel.model.OfflineAssetSpec
import ru.sinitsada.govorun.travel.model.PhraseCategory
import ru.sinitsada.govorun.travel.model.QuickReplyOption
import ru.sinitsada.govorun.travel.model.ThemeMode
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TtsBackendMode
import ru.sinitsada.govorun.travel.model.UiLanguage

data class AppStrings(
    val uiLanguage: UiLanguage,
    // Navigation tabs
    val tabDialogue: String,
    val tabCards: String,
    val tabPhoto: String,
    val tabReady: String,
    val tabModels: String,
    // Language selector
    val languageCardTitle: String,
    val languageCardSubtitle: String,
    val languagePickerSubtitle: String,
    // Common buttons / actions
    val cancel: String,
    val close: String,
    val save: String,
    val delete: String,
    val retry: String,
    val download: String,
    val update: String,
    val speak: String,
    val showLarge: String,
    val show: String,
    val copy: String,
    val flip180: String,
    val edit: String,
    val translate: String,
    val retranslate: String,
    val secondsShort: String,
    val minutesShort: String,
    val never: String,
    // Dialogue screen
    val statusModels: String,
    val statusOffline: String,
    val statusLoading: String,
    val statusSleep: String,
    val interlocutorScreenCaption: String,
    val dialogueEmptyWithHandsFree: String,
    val dialogueEmptyManualOnly: String,
    val speakFreely: String,
    val listeningRussian: String,
    val listeningChinese: String,
    val translatingOffline: String,
    val translatingEdited: String,
    val hyMtMissingBanner: String,
    val typeTextDesc: String,
    val clearDialogueDesc: String,
    val addHotelChip: String,
    val handsFreeIdleReady: String,
    val handsFreeLoading: String,
    val handsFreeRetry: String,
    val stopAndTranslateFmt: String,
    val cancelRecordingDesc: String,
    val micTapHold: String,
    val micTap: String,
    val micHold: String,
    val micRuTitle: String,
    val typeDialogTitle: String,
    val typeLabelRu: String,
    val typeLabelZh: String,
    val editDialogTitle: String,
    val editSourceRu: String,
    val editSourceZh: String,
    // MainActivity statuses & toasts
    val micPermissionDenied: String,
    val tooShortPhrase: String,
    val speechNotRecognized: String,
    val recordingCancelled: String,
    val micStartError: String,
    val asrError: String,
    val handsFreeUnavailable: String,
    val handsFreeError: String,
    val translationError: String,
    val retranslationError: String,
    val ttsError: String,
    val freedMbFmt: String,
    val translatorUnloadedToast: String,
    val micTestPrompt: String,
    val micTestOkFmt: String,
    val micTestLowFmt: String,
    val selfTestChecking: String,
    val selfTestAsrLabel: String,
    val selfTestAsrOk: String,
    val selfTestAsrWarn: String,
    val selfTestLidLabel: String,
    val selfTestLidOk: String,
    val selfTestLidWarn: String,
    val selfTestOcrOk: String,
    val selfTestShaOk: String,
    val selfTestShaFail: String,
    val selfTestErrorLabel: String,
    val selfTestSampleRu: String,
    val selfTestSampleZh: String,
    val voiceSampleRu: String,
    val voiceSampleZh: String,
    // Phrasebook screen
    val phrasebookTitle: String,
    val hotelButton: String,
    val searchPlaceholder: String,
    val foodPrefsTitle: String,
    val foodPrefsSubtitle: String,
    val addPlaceTitle: String,
    val addPlaceHint: String,
    val addPlaceDefaultRu: String,
    val addPlaceLabelRu: String,
    val addPlaceLabelZh: String,
    val addPlacePlaceholderZh: String,
    val addPlaceLabelNote: String,
    // Photo translate screen
    val photoTitle: String,
    val photoSubtitle: String,
    val photoNew: String,
    val photoHyMtBanner: String,
    val photoFlashDesc: String,
    val photoAimHint: String,
    val photoCamPermText: String,
    val photoAllowCam: String,
    val photoFromGallery: String,
    val photoCapture: String,
    val photoCaptureDesc: String,
    val photoMenuDesc: String,
    val photoResetZoom: String,
    val photoTapBoxZoom: String,
    val photoNoText: String,
    val photoTranslating: String,
    val photoWantThis: String,
    val photoRecognizingStatus: String,
    val photoTranslatingLineFmt: String,
    val photoDoneLinesFmt: String,
    val photoNoHyMtLinesFmt: String,
    val photoNeedHyMtInline: String,
    val photoLineError: String,
    val photoProcessError: String,
    val photoDishTitleFallback: String,
    val photoDishShowWaiter: String,
    // Fullscreen signboard overlay
    val signboardTitle: String,
    val signboardCopied: String,
    val signboardVolumeMuted: String,
    val signboardReplyPrefix: String,
    val signboardQuickRepliesPrompt: String,
    val signboardSpeakChinese: String,
    // Price calculator
    val calcTitle: String,
    val calcRateFmt: String,
    val calcSpeakOfferFmt: String,
    // Readiness & Settings screen
    val readyBannerTitle: String,
    val prepareBannerTitle: String,
    val readyBannerDesc: String,
    val prepareBannerDesc: String,
    val loadingGeneric: String,
    val downloadAllBtn: String,
    val checkingUpdates: String,
    val checkUpdatesBtn: String,
    val updateToVersionFmt: String,
    val asrUpdatesAvailable: String,
    val legacyFoundTitle: String,
    val legacyFoundDesc: String,
    val builtinAsrTitle: String,
    val builtinAsrReady: String,
    val builtinAsrPartialFmt: String,
    val builtinOcrTitle: String,
    val builtinOcrDesc: String,
    val moduleInstalled: String,
    val moduleNotDownloaded: String,
    val moduleInMemory: String,
    val moduleLoading: String,
    val moduleErrorPrefix: String,
    val moduleSleeping: String,
    val moduleBlockedAfterCrash: String,
    val checklistTitle: String,
    val checklistFreeSpace: String,
    val checklistVolume: String,
    val checklistHotelSaved: String,
    val checklistYesCountFmt: String,
    val checklistAddInCards: String,
    val fullTestBtn: String,
    val micTestBtn: String,
    val voiceZhBtn: String,
    val voiceRuBtn: String,
    val unloadMemoryDesc: String,
    val presetsTitle: String,
    val presetsDesc: String,
    val presetFull: String,
    val presetMinimal: String,
    val presetBattery: String,
    val settingsGroup1: String,
    val micModeTitle: String,
    val handsFreeToggleTitle: String,
    val handsFreeToggleDesc: String,
    val autoSilenceFmt: String,
    val autoSpeakHfTitle: String,
    val autoSpeakHfDesc: String,
    val quickChipsTitle: String,
    val quickChipsDesc: String,
    val editTranscriptTitle: String,
    val editTranscriptDesc: String,
    val smartGlossaryTitle: String,
    val smartGlossaryDesc: String,
    val styleToggleTitle: String,
    val styleToggleDesc: String,
    val waveformTitle: String,
    val waveformDesc: String,
    val hapticTitle: String,
    val hapticDesc: String,
    val settingsGroup2: String,
    val brightnessTitle: String,
    val brightnessDesc: String,
    val keepScreenOnTitle: String,
    val keepScreenOnDesc: String,
    val autoSpeakSignboardTitle: String,
    val autoSpeakSignboardDesc: String,
    val quickRepliesTitle: String,
    val quickRepliesDesc: String,
    val volumeWarningTitle: String,
    val volumeWarningDesc: String,
    val attachFoodPrefsTitle: String,
    val attachFoodPrefsDesc: String,
    val menuOverlayTitle: String,
    val menuOverlayDesc: String,
    val priceConversionTitle: String,
    val priceConversionDesc: String,
    val settingsGroup3: String,
    val themeTitle: String,
    val offlineOnlyTitle: String,
    val offlineOnlyDesc: String,
    val speakZhForRuTitle: String,
    val speakZhForRuDesc: String,
    val speakRuForZhTitle: String,
    val speakRuForZhDesc: String,
    val showPinyinTitle: String,
    val showPinyinDesc: String,
    val speechRateFmt: String,
    val exchangeRateFmt: String,
    val autoUnloadTitle: String,
    val ttsEngineTitle: String,
    val gbUnit: String,
    val mbUnit: String,
    val yesWord: String,
    val noWord: String,
    val appDisplayName: String,
    val pleaseSuffixLong: String,
    val pleaseSuffixShort: String
) {
    fun themeModeTitle(mode: ThemeMode): String = when (uiLanguage) {
        UiLanguage.RU -> mode.title
        UiLanguage.EN -> when (mode) {
            ThemeMode.SYSTEM -> "System"
            ThemeMode.LIGHT -> "Light (sun)"
            ThemeMode.DARK -> "Dark (night)"
        }
        UiLanguage.ZH -> when (mode) {
            ThemeMode.SYSTEM -> "跟随系统"
            ThemeMode.LIGHT -> "浅色（强光）"
            ThemeMode.DARK -> "深色（夜间）"
        }
    }

    fun micInputModeChip(mode: MicInputMode): String = when (uiLanguage) {
        UiLanguage.RU -> when (mode) {
            MicInputMode.SMART -> "Умная"
            MicInputMode.TOGGLE -> "Нажатие"
            MicInputMode.HOLD -> "Удержание"
        }
        UiLanguage.EN -> when (mode) {
            MicInputMode.SMART -> "Smart"
            MicInputMode.TOGGLE -> "Tap"
            MicInputMode.HOLD -> "Hold"
        }
        UiLanguage.ZH -> when (mode) {
            MicInputMode.SMART -> "智能"
            MicInputMode.TOGGLE -> "点击"
            MicInputMode.HOLD -> "按住"
        }
    }

    fun micInputModeSubtitle(mode: MicInputMode): String = when (uiLanguage) {
        UiLanguage.RU -> mode.subtitle
        UiLanguage.EN -> when (mode) {
            MicInputMode.SMART -> "Tap once for hands-off recording until next tap. Hold to talk like a walkie-talkie."
            MicInputMode.TOGGLE -> "Tap to start speaking, tap again to translate."
            MicInputMode.HOLD -> "Hold the button while speaking, release to translate."
        }
        UiLanguage.ZH -> when (mode) {
            MicInputMode.SMART -> "轻点开始录音，再点结束翻译；长按即说，松开翻译。"
            MicInputMode.TOGGLE -> "点一下开始说话，再点一下开始翻译。"
            MicInputMode.HOLD -> "按住按钮说话，松开后立即翻译。"
        }
    }

    fun translationStyleTitle(style: TranslationStyle): String = when (uiLanguage) {
        UiLanguage.RU -> style.title
        UiLanguage.EN -> when (style) {
            TranslationStyle.CONCISE -> "Concise (taxi, market, cafe)"
            TranslationStyle.POLITE -> "Polite (hotel, pharmacy, help)"
        }
        UiLanguage.ZH -> when (style) {
            TranslationStyle.CONCISE -> "简洁（打车、市场、餐厅）"
            TranslationStyle.POLITE -> "礼貌（酒店、药店、求助）"
        }
    }

    fun translationStyleShort(style: TranslationStyle): String = when (uiLanguage) {
        UiLanguage.RU -> style.shortTitle
        UiLanguage.EN -> when (style) {
            TranslationStyle.CONCISE -> "Concise"
            TranslationStyle.POLITE -> "Polite"
        }
        UiLanguage.ZH -> when (style) {
            TranslationStyle.CONCISE -> "简洁"
            TranslationStyle.POLITE -> "礼貌"
        }
    }

    fun handsFreePhaseLabel(phase: HandsFreePhase): String = when (uiLanguage) {
        UiLanguage.RU -> phase.ruLabel
        UiLanguage.ZH -> phase.zhLabel
        UiLanguage.EN -> when (phase) {
            HandsFreePhase.IDLE -> "Off"
            HandsFreePhase.LISTENING -> "Listening… just speak"
            HandsFreePhase.DETECTING_LANG -> "Detecting language…"
            HandsFreePhase.TRANSCRIBING_RU -> "Listening to Russian…"
            HandsFreePhase.TRANSCRIBING_ZH -> "Listening to Chinese…"
            HandsFreePhase.TRANSLATING -> "Translating offline…"
            HandsFreePhase.SPEAKING -> "Speaking translation…"
            HandsFreePhase.COOLDOWN -> "Ready for reply…"
        }
    }

    fun ttsModeTitle(mode: TtsBackendMode): String = when (uiLanguage) {
        UiLanguage.RU -> mode.title
        UiLanguage.EN -> when (mode) {
            TtsBackendMode.AUTO_PREFER_SHERPA -> "Auto (built-in Piper voices, else system)"
            TtsBackendMode.SHERPA_ONLY -> "Built-in only (Piper int8 / Sherpa-ONNX)"
            TtsBackendMode.ANDROID_SYSTEM -> "Android system voice (Samsung / Google)"
        }
        UiLanguage.ZH -> when (mode) {
            TtsBackendMode.AUTO_PREFER_SHERPA -> "自动（优先内置 Piper 语音，否则系统语音）"
            TtsBackendMode.SHERPA_ONLY -> "仅内置语音（Piper int8 / Sherpa-ONNX）"
            TtsBackendMode.ANDROID_SYSTEM -> "Android 系统语音（三星 / 谷歌）"
        }
    }

    fun phraseCategoryShort(cat: PhraseCategory): String = when (uiLanguage) {
        UiLanguage.RU -> cat.shortTitle
        UiLanguage.EN -> when (cat) {
            PhraseCategory.MY_PLACES -> "Places"
            PhraseCategory.TAXI -> "Taxi"
            PhraseCategory.FOOD_MENU -> "Menu"
            PhraseCategory.HOTEL -> "Hotel"
            PhraseCategory.SHOPPING -> "Shop"
            PhraseCategory.HEALTH -> "Help"
        }
        UiLanguage.ZH -> when (cat) {
            PhraseCategory.MY_PLACES -> "常用地点"
            PhraseCategory.TAXI -> "打车"
            PhraseCategory.FOOD_MENU -> "点餐"
            PhraseCategory.HOTEL -> "酒店"
            PhraseCategory.SHOPPING -> "购物"
            PhraseCategory.HEALTH -> "求助"
        }
    }

    fun foodPrefLabel(pref: FoodPreference): String = when (uiLanguage) {
        UiLanguage.RU -> pref.ruLabel
        UiLanguage.ZH -> pref.zhLabel
        UiLanguage.EN -> when (pref) {
            FoodPreference.NO_SPICY -> "Not spicy at all"
            FoodPreference.NO_CILANTRO -> "No cilantro"
            FoodPreference.LESS_OIL_SALT -> "Less oil & salt"
            FoodPreference.ALLERGY_NUTS -> "Nut allergy"
            FoodPreference.ALLERGY_SEAFOOD -> "Seafood allergy"
        }
    }

    fun quickReplyLabel(opt: QuickReplyOption): String = when (uiLanguage) {
        UiLanguage.RU -> opt.ru
        UiLanguage.ZH -> opt.pinyin
        UiLanguage.EN -> when (opt.zh) {
            "可以" -> "Yes / OK"
            "不行" -> "No / Cannot"
            "请等一下" -> "Wait a moment"
            "请写价格" -> "Write the price"
            else -> opt.ru
        }
    }

    fun assetTitle(spec: OfflineAssetSpec): String = when (uiLanguage) {
        UiLanguage.RU -> spec.title
        UiLanguage.EN -> when (spec.id) {
            OfflineModelManager.HY_MT_SPEC.id -> "Hy-MT3-1.8B Translator (Q4_K_M)"
            OfflineModelManager.TTS_ZH_SPEC.id -> "Chinese Voice (Piper int8)"
            OfflineModelManager.TTS_RU_SPEC.id -> "Russian Voice (Piper int8)"
            else -> spec.title
        }
        UiLanguage.ZH -> when (spec.id) {
            OfflineModelManager.HY_MT_SPEC.id -> "Hy-MT3-1.8B 离线翻译模型 (Q4_K_M)"
            OfflineModelManager.TTS_ZH_SPEC.id -> "中文离线语音包 (Piper int8)"
            OfflineModelManager.TTS_RU_SPEC.id -> "俄语离线语音包 (Piper int8)"
            else -> spec.title
        }
    }

    fun assetSubtitle(spec: OfflineAssetSpec): String = when (uiLanguage) {
        UiLanguage.RU -> spec.subtitle
        UiLanguage.EN -> when (spec.id) {
            OfflineModelManager.HY_MT_SPEC.id -> "Offline RU ↔ ZH translation model for dialogue and menu OCR."
            OfflineModelManager.TTS_ZH_SPEC.id -> "Compact Mandarin neural voice (xiao_ya int8, works without Google services)."
            OfflineModelManager.TTS_RU_SPEC.id -> "Compact Russian neural voice (irina int8, works without Google services)."
            else -> spec.subtitle
        }
        UiLanguage.ZH -> when (spec.id) {
            OfflineModelManager.HY_MT_SPEC.id -> "用于对话和菜单拍照识别的离线俄汉双向翻译大模型。"
            OfflineModelManager.TTS_ZH_SPEC.id -> "轻量中文神经语音（xiao_ya int8，无需谷歌服务）。"
            OfflineModelManager.TTS_RU_SPEC.id -> "轻量俄语神经语音（irina int8，无需谷歌服务）。"
            else -> spec.subtitle
        }
    }

    fun humanSize(spec: OfflineAssetSpec): String = if (spec.expectedBytes >= 1_000_000_000L) {
        String.format("%.2f %s", spec.expectedBytes.toDouble() / 1_000_000_000.0, gbUnit)
    } else {
        String.format("%.0f %s", spec.expectedBytes.toDouble() / (1024.0 * 1024.0), mbUnit)
    }

    companion object {
        fun forLanguage(language: UiLanguage): AppStrings = when (language) {
            UiLanguage.RU -> StringsRu
            UiLanguage.EN -> StringsEn
            UiLanguage.ZH -> StringsZh
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { StringsRu }

val StringsRu = AppStrings(
    uiLanguage = UiLanguage.RU,
    tabDialogue = "Диалог",
    tabCards = "Карточки",
    tabPhoto = "Фото",
    tabReady = "Готово",
    tabModels = "Модели",
    languageCardTitle = "Язык интерфейса / Language / 界面语言",
    languageCardSubtitle = "Перевод работает офлайн между русским и китайским (RU ↔ ZH).",
    languagePickerSubtitle = "Вы можете поменять язык интерфейса позже в настройках.",
    cancel = "Отмена",
    close = "Закрыть",
    save = "Сохранить",
    delete = "Удалить",
    retry = "Повторить",
    download = "Скачать",
    update = "Обновить",
    speak = "Озвучить",
    showLarge = "Показать крупно",
    show = "Показать",
    copy = "Скопировать",
    flip180 = "Перевернуть 180°",
    edit = "Поправить",
    translate = "Перевести",
    retranslate = "Перевести заново",
    secondsShort = "с",
    minutesShort = "мин",
    never = "Никогда",
    statusModels = "Модели",
    statusOffline = "Офлайн",
    statusLoading = "Загрузка",
    statusSleep = "Сон",
    interlocutorScreenCaption = "Экран собеседника (中文)",
    dialogueEmptyWithHandsFree = "Нажмите «Авто — без кнопок» и просто говорите по очереди. Программа сама услышит паузу, определит язык, переведёт и озвучит!",
    dialogueEmptyManualOnly = "Нажмите RU или 中文 внизу — можно и коротким тапом, и удержанием.",
    speakFreely = "Говорите свободно…",
    listeningRussian = "Слушаю русский…",
    listeningChinese = "Слушаю китайский…",
    translatingOffline = "Перевожу офлайн…",
    translatingEdited = "Перевожу исправленную фразу…",
    hyMtMissingBanner = "Модель переводчика Hy-MT3 ещё не скачана. Нажмите сюда → вкладка «Модели», чтобы скачать по Wi-Fi.",
    typeTextDesc = "Ввести текстом",
    clearDialogueDesc = "Очистить диалог",
    addHotelChip = "+ Отель",
    handsFreeIdleReady = "Авто — без кнопок (RU ↔ ZH)",
    handsFreeLoading = "Авто (загрузка модели языка…)",
    handsFreeRetry = "Авто — ошибка загрузки, нажмите для повтора",
    stopAndTranslateFmt = "Стоп и перевод (%02d:%02d)",
    cancelRecordingDesc = "Отменить запись",
    micTapHold = "тап / удерж.",
    micTap = "нажмите",
    micHold = "держите",
    micRuTitle = "Русский",
    typeDialogTitle = "Перевести текстом",
    typeLabelRu = "Фраза на русском",
    typeLabelZh = "Фраза на китайском",
    editDialogTitle = "Поправить фразу и перевести",
    editSourceRu = "Исходник (русский)",
    editSourceZh = "Исходник (中文)",
    micPermissionDenied = "Разрешите микрофон для голосового перевода",
    tooShortPhrase = "Слишком коротко — скажите фразу чётче",
    speechNotRecognized = "Речь не распознана — попробуйте ещё раз",
    recordingCancelled = "Запись отменена",
    micStartError = "Ошибка запуска микрофона",
    asrError = "Ошибка распознавания речи",
    handsFreeUnavailable = "Авто-режим пока недоступен — проверьте вкладку «Модели»",
    handsFreeError = "Ошибка авто-режима",
    translationError = "Ошибка перевода",
    retranslationError = "Ошибка переперевода",
    ttsError = "Не удалось озвучить фразу",
    freedMbFmt = "Освобождено %d МБ",
    translatorUnloadedToast = "Модель Hy-MT3 выгружена из памяти",
    micTestPrompt = "Говорите в микрофон 3 секунды…",
    micTestOkFmt = "• Микрофон: ✓ сигнал отличный (пик %.2f, %.1f с)",
    micTestLowFmt = "• Микрофон: ⚠ слишком тихий сигнал (пик %.2f) — скажите громче или проверьте разрешения",
    selfTestChecking = "Проверяю все офлайн-движки и целостность…",
    selfTestAsrLabel = "• ASR RU+ZH: ",
    selfTestAsrOk = "✓ обе модели в памяти",
    selfTestAsrWarn = "⚠ не все загружены",
    selfTestLidLabel = "• Автоязык (tinylid + VAD): ",
    selfTestLidOk = "✓ готов (режим без кнопок работает)",
    selfTestLidWarn = "⚠ не готов",
    selfTestOcrOk = "• OCR китайский: ✓ встроен (ML Kit Bundled)",
    selfTestShaOk = "• SHA-256 Hy-MT3: ✓ файл не повреждён",
    selfTestShaFail = "• SHA-256 Hy-MT3: ✗ контрольная сумма не совпала!",
    selfTestErrorLabel = "• Перевод Hy-MT3: ✗ ",
    selfTestSampleRu = "Пожалуйста, сделайте это блюдо совсем не острым и без кинзы.",
    selfTestSampleZh = "请问到亚龙湾打车大概多少钱？",
    voiceSampleRu = "Привет! Офлайн переводчик Говорун Тревел готов к поездке в Санью.",
    voiceSampleZh = "你好！我们去三亚旅游，完全不要辣，谢谢！",
    phrasebookTitle = "Карточки для Саньи",
    hotelButton = "Отель",
    searchPlaceholder = "Поиск: острое, такси, счёт, аптека…",
    foodPrefsTitle = "Мои предпочтения и аллергии",
    foodPrefsSubtitle = "Отметьте — автоматически добавятся красной строкой на крупную карточку официанту.",
    addPlaceTitle = "Добавить свой отель / адрес",
    addPlaceHint = "Скопируйте название и адрес отеля иероглифами из брони до вылета — карточка всегда будет под рукой для таксиста и подсказывается движку речи.",
    addPlaceDefaultRu = "Наш отель в Санье",
    addPlaceLabelRu = "Название (по-русски)",
    addPlaceLabelZh = "Адрес иероглифами (中文)",
    addPlacePlaceholderZh = "例如：请带我去三亚亚龙湾...",
    addPlaceLabelNote = "Заметка (телефон отеля, корпус)",
    photoTitle = "Фото меню и вывесок",
    photoSubtitle = "Офлайн OCR + перевод Hy-MT3",
    photoNew = "Новое фото",
    photoHyMtBanner = "Чтение иероглифов с фото (OCR) уже работает, но для перевода на русский скачайте Hy-MT3 на вкладке «Модели».",
    photoFlashDesc = "Вспышка",
    photoAimHint = "Наведите на меню или табличку с иероглифами",
    photoCamPermText = "Разрешите доступ к камере, чтобы фотографировать китайское меню, или выберите готовое фото из галереи.",
    photoAllowCam = "Разрешить камеру",
    photoFromGallery = "Из галереи",
    photoCapture = "Снять и перевести",
    photoCaptureDesc = "Сфотографировать и перевести меню",
    photoMenuDesc = "Сфотографированное меню",
    photoResetZoom = "2× тап — сброс",
    photoTapBoxZoom = "Нажмите рамку / зум",
    photoNoText = "Иероглифы на фото не найдены. Попробуйте снять ближе и при лучшем свете.",
    photoTranslating = "Перевожу…",
    photoWantThis = "«Хочу это»",
    photoRecognizingStatus = "Распознаю иероглифы с фото (офлайн OCR)…",
    photoTranslatingLineFmt = "Перевожу строку %d из %d…",
    photoDoneLinesFmt = "Готово! Переведено позиций: %d",
    photoNoHyMtLinesFmt = "Распознано строк: %d (без перевода)",
    photoNeedHyMtInline = "Скачайте Hy-MT3 на вкладке «Модели» для перевода",
    photoLineError = "Ошибка перевода строки",
    photoProcessError = "Не удалось обработать фотографию",
    photoDishTitleFallback = "Блюдо с меню",
    photoDishShowWaiter = "Покажите эту карточку официанту",
    signboardTitle = "Показать собеседнику",
    signboardCopied = "Китайский текст скопирован",
    signboardVolumeMuted = "Звук выключен — собеседник не услышит",
    signboardReplyPrefix = "Ответ собеседника: ",
    signboardQuickRepliesPrompt = "Собеседник может нажать ответ (对方可点选回复):",
    signboardSpeakChinese = "Озвучить по-китайски (播放)",
    calcTitle = "Калькулятор торга (¥ ↔ ₽)",
    calcRateFmt = "≈ %d ₽  (курс %.1f ₽/¥)",
    calcSpeakOfferFmt = "Сказать «%d юаней?»",
    readyBannerTitle = "Готово к вылету в Санью (100% офлайн)",
    prepareBannerTitle = "Подготовка к Китаю перед вылетом",
    readyBannerDesc = "Все нейросети речи, автоопределения языка, перевода Hy-MT3, компактной озвучки int8 и чтения меню внутри телефона.",
    prepareBannerDesc = "Скачайте дома по Wi-Fi нейросеть-переводчик Hy-MT3 (1,35 ГБ) и компактные голоса int8 (~34 МБ вместо 128 МБ).",
    loadingGeneric = "Загрузка…",
    downloadAllBtn = "Скачать всё для поездки (~1,38 ГБ)",
    checkingUpdates = "Проверяю…",
    checkUpdatesBtn = "Проверить обновления",
    updateToVersionFmt = "Обновить v%s",
    asrUpdatesAvailable = "Доступны обновления моделей речи (ABI v9)",
    legacyFoundTitle = "Найдены старые модели v1.0",
    legacyFoundDesc = "Можно удалить старый HY-MT1.5 и большие голоса TTS, чтобы освободить ~1,2 ГБ.",
    builtinAsrTitle = "Распознавание речи RU + ZH + Автоязык",
    builtinAsrReady = "RU, ZH, Silero VAD и tinylid загружены в память — 0 мс переключения и авто-режим без кнопок.",
    builtinAsrPartialFmt = "Вшито в приложение. RU=%s, ZH=%s, Авто=%s.",
    builtinOcrTitle = "Чтение иероглифов с фото (OCR)",
    builtinOcrDesc = "Встроено (~4 МБ), работает без Google Play Services и без интернета.",
    moduleInstalled = "Установлено",
    moduleNotDownloaded = "Не скачано",
    moduleInMemory = "В памяти",
    moduleLoading = "Загрузка…",
    moduleErrorPrefix = "Ошибка: ",
    moduleSleeping = "Выгружена (сон)",
    moduleBlockedAfterCrash = "Загрузка заблокирована после сбоя",
    checklistTitle = "Полётный чеклист перед вылетом",
    checklistFreeSpace = "Свободно места на телефоне",
    checklistVolume = "Громкость мультимедиа",
    checklistHotelSaved = "Сохранён адрес отеля в «Мои места»",
    checklistYesCountFmt = "Да (%d)",
    checklistAddInCards = "Добавьте на «Карточках»",
    fullTestBtn = "Полный тест",
    micTestBtn = "Тест микрофона",
    voiceZhBtn = "Голос ZH",
    voiceRuBtn = "Голос RU",
    unloadMemoryDesc = "Выгрузить из памяти",
    presetsTitle = "Быстрые наборы функций",
    presetsDesc = "Выберите готовый профиль или настройте каждую функцию вручную ниже.",
    presetFull = "Всё включено",
    presetMinimal = "Минимализм",
    presetBattery = "Экономия батареи",
    settingsGroup1 = "1. Разговор и микрофон",
    micModeTitle = "Режим кнопок микрофона",
    handsFreeToggleTitle = "Кнопка «Авто — без кнопок»",
    handsFreeToggleDesc = "Слушает обоих, сама замечает паузу, определяет язык (RU/ZH) и переводит",
    autoSilenceFmt = "Пауза тишины в авто-режиме: %.1f с",
    autoSpeakHfTitle = "Автоозвучка в обе стороны (в авто-режиме)",
    autoSpeakHfDesc = "Чтобы никому не приходилось нажимать кнопки (микрофон сам молчит во время речи)",
    quickChipsTitle = "Полоса быстрых фраз над кнопками",
    quickChipsDesc = "«Отель», «Не острое», «Без кинзы», «Счёт», «По счётчику» в 1 нажатие",
    editTranscriptTitle = "Правка распознанной фразы (✎)",
    editTranscriptDesc = "Позволяет исправить одно слово и перевести заново без повтора",
    smartGlossaryTitle = "Умный словарь поездки",
    smartGlossaryDesc = "Подсказывает ваш отель и места движку речи и переводчику Hy-MT3",
    styleToggleTitle = "Переключатель стиля («Кратко / Вежливо»)",
    styleToggleDesc = "Показывать на главном экране выбор стиля перевода",
    waveformTitle = "Живая анимация волны голоса",
    waveformDesc = "Плавная матрица точек во время речи (как в Говоруне)",
    hapticTitle = "Виброотклик при записи",
    hapticDesc = "Лёгкая вибрация на старт, стоп и отмену",
    settingsGroup2 = "2. Табличка и фото меню",
    brightnessTitle = "Яркость 100% на табличке",
    brightnessDesc = "Автоматически повышает яркость для чтения на солнце и возвращает обратно",
    keepScreenOnTitle = "Не гасить экран на табличке",
    keepScreenOnDesc = "Экран не уснёт, пока таксист или официант читает адрес",
    autoSpeakSignboardTitle = "Автоозвучка при открытии таблички",
    autoSpeakSignboardDesc = "Сразу произносит китайскую фразу вслух",
    quickRepliesTitle = "Кнопки быстрого ответа для китайца",
    quickRepliesDesc = "«Да / Нет / Подождите / Напишите цену» внизу таблички",
    volumeWarningTitle = "Предупреждать о выключенном звуке",
    volumeWarningDesc = "Кнопка «80%», если громкость мультимедиа на нуле",
    attachFoodPrefsTitle = "Прикреплять аллергии и «не острое»",
    attachFoodPrefsDesc = "Добавлять выбранные предпочтения к карточкам меню",
    menuOverlayTitle = "Интерактивные рамки и зум на фото меню",
    menuOverlayDesc = "Нажмите на блюдо прямо на снимке, чтобы увидеть перевод",
    priceConversionTitle = "Автопересчёт цен ¥ → ₽ в меню",
    priceConversionDesc = "Показывает примерную цену в рублях рядом с блюдами",
    settingsGroup3 = "3. Озвучка, тема и батарея",
    themeTitle = "Тема оформления",
    offlineOnlyTitle = "Режим «Полностью офлайн»",
    offlineOnlyDesc = "Запрещает любые сетевые запросы (включите перед вылетом)",
    speakZhForRuTitle = "Автоозвучка китайского перевода",
    speakZhForRuDesc = "Когда говорите вы — сразу произносит по-китайски",
    speakRuForZhTitle = "Автоозвучка русского ответа",
    speakRuForZhDesc = "Озвучивать вслух перевод слов китайского собеседника",
    showPinyinTitle = "Показывать пиньинь (транскрипцию)",
    showPinyinDesc = "Подсказывает чтение иероглифов латиницей (0 МБ, системный ICU)",
    speechRateFmt = "Скорость озвучки: %.2f×",
    exchangeRateFmt = "Курс для калькулятора и меню: %.1f ₽ за 1 ¥",
    autoUnloadTitle = "Автовыгрузка переводчика (экономия батареи)",
    ttsEngineTitle = "Движок озвучки",
    gbUnit = "ГБ",
    mbUnit = "МБ",
    yesWord = "OK",
    noWord = "нет",
    appDisplayName = "Говорун Тревел",
    pleaseSuffixLong = ", пожалуйста!",
    pleaseSuffixShort = ", пожалуйста"
)

val StringsEn = AppStrings(
    uiLanguage = UiLanguage.EN,
    tabDialogue = "Dialogue",
    tabCards = "Cards",
    tabPhoto = "Photo",
    tabReady = "Ready",
    tabModels = "Models",
    languageCardTitle = "App language / Язык / 界面语言",
    languageCardSubtitle = "Offline translation currently translates between Russian and Chinese (RU ↔ ZH).",
    languagePickerSubtitle = "You can change the app language anytime in Settings.",
    cancel = "Cancel",
    close = "Close",
    save = "Save",
    delete = "Delete",
    retry = "Retry",
    download = "Download",
    update = "Update",
    speak = "Speak",
    showLarge = "Show large",
    show = "Show",
    copy = "Copy",
    flip180 = "Flip 180°",
    edit = "Edit",
    translate = "Translate",
    retranslate = "Retranslate",
    secondsShort = "s",
    minutesShort = "min",
    never = "Never",
    statusModels = "Models",
    statusOffline = "Offline",
    statusLoading = "Loading",
    statusSleep = "Sleep",
    interlocutorScreenCaption = "Partner screen (中文)",
    dialogueEmptyWithHandsFree = "Tap \"Auto — hands-free\" and just take turns speaking. The app detects pauses, identifies the language, translates, and speaks aloud!",
    dialogueEmptyManualOnly = "Tap RU or 中文 below — both quick tap and hold work.",
    speakFreely = "Speak freely…",
    listeningRussian = "Listening to Russian…",
    listeningChinese = "Listening to Chinese…",
    translatingOffline = "Translating offline…",
    translatingEdited = "Retranslating edited phrase…",
    hyMtMissingBanner = "Hy-MT3 translator model is not downloaded yet. Tap here → Models tab to download over Wi-Fi.",
    typeTextDesc = "Type text",
    clearDialogueDesc = "Clear dialogue",
    addHotelChip = "+ Hotel",
    handsFreeIdleReady = "Auto — hands-free (RU ↔ ZH)",
    handsFreeLoading = "Auto (loading speech models…)",
    handsFreeRetry = "Auto — load error, tap to retry",
    stopAndTranslateFmt = "Stop & translate (%02d:%02d)",
    cancelRecordingDesc = "Cancel recording",
    micTapHold = "tap / hold",
    micTap = "tap",
    micHold = "hold",
    micRuTitle = "Russian",
    typeDialogTitle = "Translate text",
    typeLabelRu = "Russian phrase",
    typeLabelZh = "Chinese phrase",
    editDialogTitle = "Edit phrase and retranslate",
    editSourceRu = "Source (Russian)",
    editSourceZh = "Source (中文)",
    micPermissionDenied = "Allow microphone access for voice translation",
    tooShortPhrase = "Too short — please speak a bit longer",
    speechNotRecognized = "Speech not recognized — please try again",
    recordingCancelled = "Recording cancelled",
    micStartError = "Failed to start microphone",
    asrError = "Speech recognition error",
    handsFreeUnavailable = "Auto mode is unavailable — check the Models tab",
    handsFreeError = "Auto mode error",
    translationError = "Translation error",
    retranslationError = "Retranslation error",
    ttsError = "Failed to play voice",
    freedMbFmt = "Freed %d MB",
    translatorUnloadedToast = "Hy-MT3 unloaded from memory",
    micTestPrompt = "Speak into the microphone for 3 seconds…",
    micTestOkFmt = "• Microphone: ✓ strong signal (peak %.2f, %.1f s)",
    micTestLowFmt = "• Microphone: ⚠ signal too quiet (peak %.2f) — speak louder or check permissions",
    selfTestChecking = "Checking offline engines and file integrity…",
    selfTestAsrLabel = "• ASR RU+ZH: ",
    selfTestAsrOk = "✓ both models loaded",
    selfTestAsrWarn = "⚠ not all loaded",
    selfTestLidLabel = "• Auto language (tinylid + VAD): ",
    selfTestLidOk = "✓ ready (hands-free enabled)",
    selfTestLidWarn = "⚠ not ready",
    selfTestOcrOk = "• Chinese OCR: ✓ built in (ML Kit Bundled)",
    selfTestShaOk = "• Hy-MT3 SHA-256: ✓ file intact",
    selfTestShaFail = "• Hy-MT3 SHA-256: ✗ checksum mismatch!",
    selfTestErrorLabel = "• Hy-MT3 translation: ✗ ",
    selfTestSampleRu = "Пожалуйста, сделайте это блюдо совсем не острым и без кинзы.",
    selfTestSampleZh = "请问到亚龙湾打车大概多少钱？",
    voiceSampleRu = "Привет! Офлайн переводчик Говорун Тревел готов к поездке в Санью.",
    voiceSampleZh = "你好！我们去三亚旅游，完全不要辣，谢谢！",
    phrasebookTitle = "Sanya phrase cards",
    hotelButton = "Hotel",
    searchPlaceholder = "Search: spicy, taxi, bill, pharmacy…",
    foodPrefsTitle = "My preferences & allergies",
    foodPrefsSubtitle = "Selected items are added in red on the fullscreen card for waiters.",
    addPlaceTitle = "Add hotel / custom address",
    addPlaceHint = "Paste your hotel name and address in Chinese from your booking — it stays handy for taxi drivers and boosts speech recognition.",
    addPlaceDefaultRu = "Our hotel in Sanya",
    addPlaceLabelRu = "Label (Russian / English)",
    addPlaceLabelZh = "Chinese address (中文)",
    addPlacePlaceholderZh = "例如：请带我去三亚亚龙湾...",
    addPlaceLabelNote = "Note (hotel phone, building)",
    photoTitle = "Menu & sign photo",
    photoSubtitle = "Offline OCR + Hy-MT3 translation",
    photoNew = "New photo",
    photoHyMtBanner = "Chinese OCR already works offline. Download Hy-MT3 in the Models tab to translate recognized text.",
    photoFlashDesc = "Flash",
    photoAimHint = "Point at a menu or sign with Chinese text",
    photoCamPermText = "Allow camera access to scan Chinese menus, or pick a photo from your gallery.",
    photoAllowCam = "Allow camera",
    photoFromGallery = "From gallery",
    photoCapture = "Capture & translate",
    photoCaptureDesc = "Take photo and translate menu",
    photoMenuDesc = "Captured menu",
    photoResetZoom = "2× tap — reset",
    photoTapBoxZoom = "Tap box / zoom",
    photoNoText = "No Chinese text found. Try shooting closer with better lighting.",
    photoTranslating = "Translating…",
    photoWantThis = "\"I want this\"",
    photoRecognizingStatus = "Recognizing Chinese text offline (OCR)…",
    photoTranslatingLineFmt = "Translating line %d of %d…",
    photoDoneLinesFmt = "Done! Translated items: %d",
    photoNoHyMtLinesFmt = "Lines found: %d (no translation)",
    photoNeedHyMtInline = "Download Hy-MT3 in the Models tab to translate",
    photoLineError = "Line translation error",
    photoProcessError = "Failed to process photo",
    photoDishTitleFallback = "Menu dish",
    photoDishShowWaiter = "Show this card to the waiter",
    signboardTitle = "Show to partner",
    signboardCopied = "Chinese text copied",
    signboardVolumeMuted = "Media volume is muted — partner won't hear it",
    signboardReplyPrefix = "Partner's reply: ",
    signboardQuickRepliesPrompt = "Partner can tap a quick reply (对方可点选回复):",
    signboardSpeakChinese = "Speak Chinese (播放)",
    calcTitle = "Bargain calculator (¥ ↔ ₽)",
    calcRateFmt = "≈ %d ₽  (rate %.1f ₽/¥)",
    calcSpeakOfferFmt = "Say \"%d yuan?\"",
    readyBannerTitle = "Ready for Sanya (100% offline)",
    prepareBannerTitle = "Prepare offline packs before flight",
    readyBannerDesc = "All speech, auto-language, Hy-MT3 translation, compact int8 voices, and menu OCR engines are on your phone.",
    prepareBannerDesc = "Download Hy-MT3 (1.35 GB) and compact int8 voices (~34 MB) over Wi-Fi before leaving.",
    loadingGeneric = "Loading…",
    downloadAllBtn = "Download everything (~1.38 GB)",
    checkingUpdates = "Checking…",
    checkUpdatesBtn = "Check updates",
    updateToVersionFmt = "Update v%s",
    asrUpdatesAvailable = "Speech model updates available (ABI v9)",
    legacyFoundTitle = "Legacy v1.0 models found",
    legacyFoundDesc = "Remove old HY-MT1.5 and large TTS voices to free ~1.2 GB.",
    builtinAsrTitle = "Speech recognition RU + ZH + Auto-lang",
    builtinAsrReady = "RU, ZH, Silero VAD, and tinylid are in memory — 0 ms switching and hands-free auto mode.",
    builtinAsrPartialFmt = "Bundled in app. RU=%s, ZH=%s, Auto=%s.",
    builtinOcrTitle = "Photo text recognition (OCR)",
    builtinOcrDesc = "Built in (~4 MB), works offline without Google Play Services.",
    moduleInstalled = "Installed",
    moduleNotDownloaded = "Not downloaded",
    moduleInMemory = "In memory",
    moduleLoading = "Loading…",
    moduleErrorPrefix = "Error: ",
    moduleSleeping = "Unloaded (sleep)",
    moduleBlockedAfterCrash = "Load paused after repeated crash",
    checklistTitle = "Pre-flight checklist",
    checklistFreeSpace = "Free storage",
    checklistVolume = "Media volume",
    checklistHotelSaved = "Hotel saved in Places",
    checklistYesCountFmt = "Yes (%d)",
    checklistAddInCards = "Add in Cards",
    fullTestBtn = "Full test",
    micTestBtn = "Mic test",
    voiceZhBtn = "Voice ZH",
    voiceRuBtn = "Voice RU",
    unloadMemoryDesc = "Unload from memory",
    presetsTitle = "Quick feature presets",
    presetsDesc = "Pick a profile or customize individual switches below.",
    presetFull = "Everything on",
    presetMinimal = "Minimal",
    presetBattery = "Battery saver",
    settingsGroup1 = "1. Conversation & microphone",
    micModeTitle = "Microphone button mode",
    handsFreeToggleTitle = "\"Auto — hands-free\" button",
    handsFreeToggleDesc = "Listens to both sides, detects pauses, identifies RU/ZH, and translates",
    autoSilenceFmt = "Silence pause in auto mode: %.1f s",
    autoSpeakHfTitle = "Auto-speak both ways (auto mode)",
    autoSpeakHfDesc = "Nobody has to press buttons (mic mutes automatically while speaking)",
    quickChipsTitle = "Quick phrase bar above buttons",
    quickChipsDesc = "Hotel, Not spicy, No cilantro, Bill, By meter in one tap",
    editTranscriptTitle = "Edit recognized phrase (✎)",
    editTranscriptDesc = "Fix a misheard word and retranslate without repeating",
    smartGlossaryTitle = "Smart trip glossary",
    smartGlossaryDesc = "Hints your hotel and places to speech recognition and Hy-MT3",
    styleToggleTitle = "Style switch (Concise / Polite)",
    styleToggleDesc = "Show translation tone toggle on the main screen",
    waveformTitle = "Live voice wave animation",
    waveformDesc = "Smooth dot matrix responding to speech volume",
    hapticTitle = "Haptic feedback",
    hapticDesc = "Subtle vibration on start, stop, and cancel",
    settingsGroup2 = "2. Signboard & menu photo",
    brightnessTitle = "100% brightness on signboard",
    brightnessDesc = "Temporarily maximizes brightness in sunlight and restores on close",
    keepScreenOnTitle = "Keep screen awake on signboard",
    keepScreenOnDesc = "Prevents screen timeout while someone reads your address",
    autoSpeakSignboardTitle = "Auto-speak when opening signboard",
    autoSpeakSignboardDesc = "Speaks the Chinese phrase immediately",
    quickRepliesTitle = "Quick reply buttons for partner",
    quickRepliesDesc = "Yes / No / Wait / Write price at bottom of signboard",
    volumeWarningTitle = "Warn when muted",
    volumeWarningDesc = "Shows an 80% button if media volume is zero",
    attachFoodPrefsTitle = "Attach allergies & spice level",
    attachFoodPrefsDesc = "Appends selected food preferences to menu cards",
    menuOverlayTitle = "Interactive boxes & zoom on menu photo",
    menuOverlayDesc = "Tap a dish right on the photo to jump to its translation",
    priceConversionTitle = "Auto price conversion ¥ → ₽",
    priceConversionDesc = "Shows approximate ruble prices next to dishes",
    settingsGroup3 = "3. Audio, theme & battery",
    themeTitle = "Theme",
    offlineOnlyTitle = "Strict offline mode",
    offlineOnlyDesc = "Blocks all network requests (enable before your flight)",
    speakZhForRuTitle = "Auto-speak Chinese translation",
    speakZhForRuDesc = "Speaks aloud in Chinese right after you finish",
    speakRuForZhTitle = "Auto-speak Russian reply",
    speakRuForZhDesc = "Speaks aloud when your Chinese partner responds",
    showPinyinTitle = "Show Pinyin",
    showPinyinDesc = "Latin pronunciation guide (0 MB, system ICU)",
    speechRateFmt = "Speech rate: %.2f×",
    exchangeRateFmt = "Exchange rate: %.1f ₽ per 1 ¥",
    autoUnloadTitle = "Auto-unload translator (battery saver)",
    ttsEngineTitle = "Speech synthesis engine",
    gbUnit = "GB",
    mbUnit = "MB",
    yesWord = "OK",
    noWord = "no",
    appDisplayName = "Govorun Travel",
    pleaseSuffixLong = ", пожалуйста!",
    pleaseSuffixShort = ", пожалуйста"
)

val StringsZh = AppStrings(
    uiLanguage = UiLanguage.ZH,
    tabDialogue = "对话",
    tabCards = "常用卡",
    tabPhoto = "拍照",
    tabReady = "已就绪",
    tabModels = "模型",
    languageCardTitle = "界面语言 / Language / Язык",
    languageCardSubtitle = "当前离线翻译支持中文与俄语双向互译（RU ↔ ZH）。",
    languagePickerSubtitle = "您之后随时可以在设置中切换界面语言。",
    cancel = "取消",
    close = "关闭",
    save = "保存",
    delete = "删除",
    retry = "重试",
    download = "下载",
    update = "更新",
    speak = "朗读",
    showLarge = "全屏展示",
    show = "展示",
    copy = "复制",
    flip180 = "旋转 180°",
    edit = "编辑",
    translate = "翻译",
    retranslate = "重新翻译",
    secondsShort = "秒",
    minutesShort = "分钟",
    never = "从不",
    statusModels = "模型",
    statusOffline = "离线",
    statusLoading = "加载中",
    statusSleep = "休眠",
    interlocutorScreenCaption = "对方屏幕 (中文)",
    dialogueEmptyWithHandsFree = "点击“自动 — 免按键”后双方轮流直接说话即可。应用会自动检测停顿、识别语种、离线翻译并播报！",
    dialogueEmptyManualOnly = "点击下方 RU 或 中文 按钮，支持轻点或按住说话。",
    speakFreely = "请直接说话…",
    listeningRussian = "正在听俄语…",
    listeningChinese = "正在听中文…",
    translatingOffline = "正在离线翻译…",
    translatingEdited = "正在重新翻译…",
    hyMtMissingBanner = "尚未下载 Hy-MT3 翻译模型。点击此处前往“模型”页，在 Wi-Fi 下下载。",
    typeTextDesc = "输入文字",
    clearDialogueDesc = "清空对话",
    addHotelChip = "+ 酒店",
    handsFreeIdleReady = "自动 — 免按键 (RU ↔ ZH)",
    handsFreeLoading = "自动（正在加载语音模型…）",
    handsFreeRetry = "自动 — 加载失败，点击重试",
    stopAndTranslateFmt = "停止并翻译 (%02d:%02d)",
    cancelRecordingDesc = "取消录音",
    micTapHold = "轻点 / 长按",
    micTap = "轻点",
    micHold = "按住",
    micRuTitle = "Русский",
    typeDialogTitle = "文字翻译",
    typeLabelRu = "俄语内容",
    typeLabelZh = "中文内容",
    editDialogTitle = "修改内容并重新翻译",
    editSourceRu = "原文（俄语）",
    editSourceZh = "原文（中文）",
    micPermissionDenied = "请允许使用麦克风以进行语音翻译",
    tooShortPhrase = "说话时间太短，请清晰再说一次",
    speechNotRecognized = "未识别到语音，请再试一次",
    recordingCancelled = "已取消录音",
    micStartError = "麦克风启动失败",
    asrError = "语音识别出错",
    handsFreeUnavailable = "自动模式暂不可用，请检查“模型”页面",
    handsFreeError = "自动模式出错",
    translationError = "翻译出错",
    retranslationError = "重新翻译出错",
    ttsError = "语音播报失败",
    freedMbFmt = "已释放 %d MB",
    translatorUnloadedToast = "已从内存卸载 Hy-MT3",
    micTestPrompt = "请对着麦克风说话 3 秒…",
    micTestOkFmt = "• 麦克风：✓ 信号正常（峰值 %.2f，%.1f 秒）",
    micTestLowFmt = "• 麦克风：⚠ 音量偏低（峰值 %.2f），请大声一点或检查权限",
    selfTestChecking = "正在检测全部离线引擎与文件完整性…",
    selfTestAsrLabel = "• 语音识别 RU+ZH：",
    selfTestAsrOk = "✓ 两个模型均已加载",
    selfTestAsrWarn = "⚠ 未全部加载",
    selfTestLidLabel = "• 自动语种 (tinylid + VAD)：",
    selfTestLidOk = "✓ 已就绪（免按键可用）",
    selfTestLidWarn = "⚠ 未就绪",
    selfTestOcrOk = "• 中文 OCR：✓ 已内置 (ML Kit Bundled)",
    selfTestShaOk = "• Hy-MT3 SHA-256：✓ 文件完整",
    selfTestShaFail = "• Hy-MT3 SHA-256：✗ 校验不匹配！",
    selfTestErrorLabel = "• Hy-MT3 翻译：✗ ",
    selfTestSampleRu = "Пожалуйста, сделайте это блюдо совсем не острым и без кинзы.",
    selfTestSampleZh = "请问到亚龙湾打车大概多少钱？",
    voiceSampleRu = "Привет! Офлайн переводчик Говорун Тревел готов к поездке в Санью.",
    voiceSampleZh = "你好！我们去三亚旅游，完全不要辣，谢谢！",
    phrasebookTitle = "三亚常用短语卡",
    hotelButton = "酒店",
    searchPlaceholder = "搜索：不辣、打车、买单、药店…",
    foodPrefsTitle = "饮食偏好与过敏提示",
    foodPrefsSubtitle = "勾选后会自动以红底醒目文字附在给服务员看的展示卡上。",
    addPlaceTitle = "添加酒店 / 常用地址",
    addPlaceHint = "出发前粘贴酒店中文名称与地址，方便给司机展示，也能提高语音识别准确度。",
    addPlaceDefaultRu = "我们在三亚的酒店",
    addPlaceLabelRu = "名称（俄语 / 备注）",
    addPlaceLabelZh = "中文地址 (中文)",
    addPlacePlaceholderZh = "例如：请带我去三亚亚龙湾…",
    addPlaceLabelNote = "备注（酒店电话、楼号）",
    photoTitle = "菜单与招牌拍照翻译",
    photoSubtitle = "离线 OCR + Hy-MT3 翻译",
    photoNew = "重拍",
    photoHyMtBanner = "中文文字识别（OCR）已可离线使用；如需翻译，请先在“模型”页下载 Hy-MT3。",
    photoFlashDesc = "闪光灯",
    photoAimHint = "请对准菜单或中文指示牌",
    photoCamPermText = "请允许相机权限以拍摄菜单，或从相册选择图片。",
    photoAllowCam = "允许相机",
    photoFromGallery = "从相册选择",
    photoCapture = "拍照并翻译",
    photoCaptureDesc = "拍摄菜单并翻译",
    photoMenuDesc = "已拍摄的菜单",
    photoResetZoom = "双击重置缩放",
    photoTapBoxZoom = "点击方框 / 双指缩放",
    photoNoText = "未识别到中文，请靠近一些并在光线充足处重拍。",
    photoTranslating = "翻译中…",
    photoWantThis = "“我要这个”",
    photoRecognizingStatus = "正在离线识别图片文字 (OCR)…",
    photoTranslatingLineFmt = "正在翻译第 %d / %d 行…",
    photoDoneLinesFmt = "完成！已翻译 %d 项",
    photoNoHyMtLinesFmt = "已识别 %d 行（未翻译）",
    photoNeedHyMtInline = "请在“模型”页下载 Hy-MT3 以启用翻译",
    photoLineError = "该行翻译失败",
    photoProcessError = "图片处理失败",
    photoDishTitleFallback = "菜单菜品",
    photoDishShowWaiter = "请将此卡片展示给服务员",
    signboardTitle = "展示给对方看",
    signboardCopied = "已复制中文文本",
    signboardVolumeMuted = "媒体音量为静音，对方可能听不到",
    signboardReplyPrefix = "对方回复：",
    signboardQuickRepliesPrompt = "对方可点选回复：",
    signboardSpeakChinese = "播放中文语音",
    calcTitle = "议价计算器 (¥ ↔ ₽)",
    calcRateFmt = "≈ %d ₽（汇率 %.1f ₽/¥）",
    calcSpeakOfferFmt = "播报“%d 块可以吗？”",
    readyBannerTitle = "已做好离线准备（100% 离线可用）",
    prepareBannerTitle = "出行前准备离线包",
    readyBannerDesc = "语音识别、自动语种、Hy-MT3 翻译、轻量 int8 语音包与拍照识别均已在本地。",
    prepareBannerDesc = "请在有 Wi-Fi 时下载 Hy-MT3（1.35 GB）和轻量 int8 语音包（约 34 MB）。",
    loadingGeneric = "加载中…",
    downloadAllBtn = "一键下载全部离线包（约 1.38 GB）",
    checkingUpdates = "检查中…",
    checkUpdatesBtn = "检查更新",
    updateToVersionFmt = "更新至 v%s",
    asrUpdatesAvailable = "检测到可用的语音模型更新 (ABI v9)",
    legacyFoundTitle = "发现旧版 v1.0 模型",
    legacyFoundDesc = "可删除旧的 HY-MT1.5 与大体积语音包以释放约 1.2 GB 空间。",
    builtinAsrTitle = "俄中双语语音识别 + 自动语种",
    builtinAsrReady = "RU、ZH、Silero VAD 与 tinylid 均已常驻内存，切换 0 延迟且支持免按键自动对话。",
    builtinAsrPartialFmt = "已内置于应用。RU=%s，ZH=%s，自动=%s。",
    builtinOcrTitle = "拍照文字识别 (OCR)",
    builtinOcrDesc = "已内置（约 4 MB），无需谷歌服务且完全离线。",
    moduleInstalled = "已安装",
    moduleNotDownloaded = "未下载",
    moduleInMemory = "已加载到内存",
    moduleLoading = "加载中…",
    moduleErrorPrefix = "错误：",
    moduleSleeping = "已卸载（休眠）",
    moduleBlockedAfterCrash = "连续崩溃后已暂停加载",
    checklistTitle = "出行前自检清单",
    checklistFreeSpace = "手机可用空间",
    checklistVolume = "媒体音量",
    checklistHotelSaved = "已保存酒店地址",
    checklistYesCountFmt = "已保存 (%d)",
    checklistAddInCards = "请在“常用卡”添加",
    fullTestBtn = "全面自检",
    micTestBtn = "测试麦克风",
    voiceZhBtn = "中文语音",
    voiceRuBtn = "俄语语音",
    unloadMemoryDesc = "卸载内存",
    presetsTitle = "快捷功能预设",
    presetsDesc = "选择推荐组合，或在下方逐项自定义开关。",
    presetFull = "全部开启",
    presetMinimal = "极简模式",
    presetBattery = "省电模式",
    settingsGroup1 = "1. 对话与麦克风",
    micModeTitle = "麦克风按钮方式",
    handsFreeToggleTitle = "显示“自动 — 免按键”按钮",
    handsFreeToggleDesc = "同时聆听双方，自动检测停顿、识别中俄语并翻译",
    autoSilenceFmt = "自动模式停顿时长：%.1f 秒",
    autoSpeakHfTitle = "自动模式双向播报",
    autoSpeakHfDesc = "双方都无需按键（播报时自动屏蔽麦克风防回声）",
    quickChipsTitle = "按钮上方快捷短语栏",
    quickChipsDesc = "一键展示“酒店、不辣、不要香菜、买单、打表”",
    editTranscriptTitle = "允许编辑识别文本 (✎)",
    editTranscriptDesc = "改错字后直接重新翻译，无需再说一遍",
    smartGlossaryTitle = "智能旅行词表",
    smartGlossaryDesc = "将酒店与常用地点提示给识别引擎和 Hy-MT3",
    styleToggleTitle = "风格切换按钮（简洁 / 礼貌）",
    styleToggleDesc = "在主界面显示翻译语气切换",
    waveformTitle = "语音波形动画",
    waveformDesc = "说话时随音量平滑跳动的点阵",
    hapticTitle = "振动反馈",
    hapticDesc = "开始、停止和取消录音时轻微振动",
    settingsGroup2 = "2. 全屏展示卡与拍照菜单",
    brightnessTitle = "全屏卡自动最大亮度",
    brightnessDesc = "户外强光下自动调亮，关闭后恢复原亮度",
    keepScreenOnTitle = "展示时屏幕常亮",
    keepScreenOnDesc = "避免司机或服务员阅读时息屏",
    autoSpeakSignboardTitle = "打开展示卡时自动播报",
    autoSpeakSignboardDesc = "立即朗读中文句子",
    quickRepliesTitle = "对方快捷回复按钮",
    quickRepliesDesc = "底部显示“可以 / 不行 / 请等一下 / 请写价格”",
    volumeWarningTitle = "静音提醒",
    volumeWarningDesc = "媒体音量为 0 时提示一键调至 80%",
    attachFoodPrefsTitle = "附带忌口与过敏提示",
    attachFoodPrefsDesc = "在菜单展示卡上自动附上所选饮食偏好",
    menuOverlayTitle = "菜单照片交互方框与缩放",
    menuOverlayDesc = "点击图片上的菜名即可定位对应翻译",
    priceConversionTitle = "自动换算价格 ¥ → ₽",
    priceConversionDesc = "在菜价旁显示约合卢布金额",
    settingsGroup3 = "3. 语音、主题与省电",
    themeTitle = "界面主题",
    offlineOnlyTitle = "纯离线模式",
    offlineOnlyDesc = "禁止一切联网请求（起飞前建议开启）",
    speakZhForRuTitle = "俄译中自动播报中文",
    speakZhForRuDesc = "俄语说完后立即播报中文译文",
    speakRuForZhTitle = "中译俄自动播报俄语",
    speakRuForZhDesc = "中文说完后立即播报俄语译文",
    showPinyinTitle = "显示拼音",
    showPinyinDesc = "在汉字下显示拼音注音（0 MB，系统内置）",
    speechRateFmt = "朗读语速：%.2f×",
    exchangeRateFmt = "汇率设置：1 ¥ = %.1f ₽",
    autoUnloadTitle = "闲置自动卸载翻译模型（省电）",
    ttsEngineTitle = "语音合成引擎",
    gbUnit = "GB",
    mbUnit = "MB",
    yesWord = "正常",
    noWord = "无",
    appDisplayName = "Говорун Travel",
    pleaseSuffixLong = ", пожалуйста!",
    pleaseSuffixShort = ", пожалуйста"
)
