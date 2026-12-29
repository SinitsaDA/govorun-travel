package ru.sinitsada.govorun.travel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.asr.HandsFreePolicy
import ru.sinitsada.govorun.travel.audio.AudioRecorder
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.DialogueMessage
import ru.sinitsada.govorun.travel.model.FoodPreference
import ru.sinitsada.govorun.travel.model.HandsFreePhase
import ru.sinitsada.govorun.travel.model.OcrBlockResult
import ru.sinitsada.govorun.travel.model.PhraseCategory
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.ocr.RecognizedPhotoText
import ru.sinitsada.govorun.travel.ui.components.FullscreenSignboardDialog
import ru.sinitsada.govorun.travel.ui.components.LanguagePickerDialog
import ru.sinitsada.govorun.travel.ui.components.PriceCalculatorSheet
import ru.sinitsada.govorun.travel.ui.i18n.AppStrings
import ru.sinitsada.govorun.travel.ui.i18n.LocalAppStrings
import ru.sinitsada.govorun.travel.ui.screens.DialogueScreen
import ru.sinitsada.govorun.travel.ui.screens.PhotoTranslateScreen
import ru.sinitsada.govorun.travel.ui.screens.PhrasebookScreen
import ru.sinitsada.govorun.travel.ui.screens.ReadinessScreen
import ru.sinitsada.govorun.travel.ui.theme.GovorunTravelTheme
import ru.sinitsada.govorun.travel.util.PinyinHelper
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

private data class SignboardPayload(
    val zh: String,
    val pinyin: String,
    val ru: String,
    val note: String = "",
    val attachFoodPrefs: Boolean = false
)

class MainActivity : ComponentActivity() {
    companion object {
        private const val MAX_EARLY_LID_SAMPLES = 16_000 * 3 + 3_200 // retry early LID up to ~3.2 s
        private const val EARLY_LID_RETRY_STEP = 12_800            // every ~0.8 s
        private const val HANDS_FREE_CHANNEL_CAPACITY = 48         // bounded (~6 s of audio frames)
    }

    private val app: GovorunTravelApp
        get() = application as GovorunTravelApp

    private val currentStrings: AppStrings
        get() = AppStrings.forLanguage(app.settingsRepository.settings.value.uiLanguage)

    private val recorder = AudioRecorder()
    private val hasMicPerm = MutableStateFlow(false)
    private val hasCamPerm = MutableStateFlow(false)

    // Unified generation token + tracked async cleanup prevents ALL fast-toggle / manual↔auto races
    private val voiceSessionGen = AtomicLong(0L)
    private var voiceCleanupJob: Job? = null

    // Manual recording state
    private val recordingLang = MutableStateFlow<TravelLanguage?>(null)
    private var manualStartJob: Job? = null
    private var manualFinishJob: Job? = null

    // Hands-free real-time auto RU <-> ZH state
    private val handsFreeActive = MutableStateFlow(false)
    private val handsFreePhase = MutableStateFlow(HandsFreePhase.IDLE)
    private val handsFreeLiveLang = MutableStateFlow<TravelLanguage?>(null)
    private var handsFreeJob: Job? = null
    @Volatile
    private var handsFreeChunkChannel: Channel<FloatArray>? = null
    @Volatile
    private var lastSpeakerLang: TravelLanguage? = null
    @Volatile
    private var handsFreeIgnoreMicUntilMs: Long = 0L

    private val isTranslatingDialogue = MutableStateFlow(false)
    private val dialogueStatus = MutableStateFlow<String?>(null)

    private val photoBitmap = MutableStateFlow<Bitmap?>(null)
    private val ocrBlocks = MutableStateFlow<List<OcrBlockResult>>(emptyList())
    private val isOcrBusy = MutableStateFlow(false)
    private val ocrStatus = MutableStateFlow<String?>(null)
    private val ocrError = MutableStateFlow<String?>(null)
    private var ocrJob: Job? = null

    private val selfTestLog = MutableStateFlow<String?>(null)
    private val micTestActive = MutableStateFlow(false)
    private val requestedTab = MutableStateFlow<Int?>(null)

    private val micPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPerm.value = granted
        if (!granted) {
            Toast.makeText(this, currentStrings.micPermissionDenied, Toast.LENGTH_LONG).show()
        }
    }

    private val camPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCamPerm.value = granted
    }

    private val galleryPicker = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            processPhotoUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPermissions()
        handleIncomingImageIntent(intent)

        setContent {
            val settings by app.settingsRepository.settings.collectAsState()
            val messages by app.settingsRepository.dialogue.collectAsState()
            val assetsState by app.modelManager.state.collectAsState()
            val updateState by app.appUpdater.state.collectAsState()
            val asrState by app.dualAsr.state.collectAsState()
            val translatorState by app.translator.state.collectAsState()
            val recLang by recordingLang.collectAsState()
            val hfActive by handsFreeActive.collectAsState()
            val hfPhase by handsFreePhase.collectAsState()
            val hfLang by handsFreeLiveLang.collectAsState()
            val recLevel by recorder.level.collectAsState()
            val ruLive by app.dualAsr.ruLiveTranscript.collectAsState()
            val zhLive by app.dualAsr.zhLiveTranscript.collectAsState()
            val translating by isTranslatingDialogue.collectAsState()
            val dStatus by dialogueStatus.collectAsState()
            val camOk by hasCamPerm.collectAsState()
            val pBitmap by photoBitmap.collectAsState()
            val pBlocks by ocrBlocks.collectAsState()
            val pBusy by isOcrBusy.collectAsState()
            val pStatus by ocrStatus.collectAsState()
            val pErr by ocrError.collectAsState()
            val testLog by selfTestLog.collectAsState()
            val mTestActive by micTestActive.collectAsState()
            val pendingTab by requestedTab.collectAsState()

            val strings = remember(settings.uiLanguage) { AppStrings.forLanguage(settings.uiLanguage) }

            // Battery saver: unload Hy-MT3 if idle beyond configured timeout
            LaunchedEffect(settings.autoUnloadMinutes) {
                while (true) {
                    delay(60_000L)
                    if (!isTranslatingDialogue.value && !handsFreeActive.value && !isOcrBusy.value) {
                        app.translator.unloadIfIdle(settings.autoUnloadMinutes)
                    }
                }
            }

            GovorunTravelTheme(themeMode = settings.themeMode) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                    var signboard by remember { mutableStateOf<SignboardPayload?>(null) }
                    var showCalculator by remember { mutableStateOf(false) }

                    if (pendingTab != null) {
                        selectedTab = pendingTab!!
                        requestedTab.value = null
                    }

                    // Pause hands-free cleanly if user switches away from Dialogue tab
                    LaunchedEffect(selectedTab) {
                        if (selectedTab != 0 && handsFreeActive.value) {
                            stopHandsFree()
                        }
                    }

                    val liveText = when (recLang ?: hfLang) {
                        TravelLanguage.RU -> ruLive.fullText
                        TravelLanguage.ZH -> zhLive.fullText
                        null -> ""
                    }

                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
                                    label = { Text(strings.tabDialogue) }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = { Icon(Icons.Rounded.Book, contentDescription = null) },
                                    label = { Text(strings.tabCards) }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = null) },
                                    label = { Text(strings.tabPhoto) }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (updateState.availableRelease != null || assetsState.remoteAsrUpdates.isNotEmpty()) {
                                                    Badge()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null)
                                        }
                                    },
                                    label = {
                                        Text(if (assetsState.isFullyReadyForChina) strings.tabReady else strings.tabModels)
                                    }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                0 -> DialogueScreen(
                                    settings = settings,
                                    messages = messages,
                                    recordingLang = recLang,
                                    handsFreePhase = hfPhase,
                                    handsFreeActive = hfActive,
                                    handsFreeReady = asrState.handsFreeReady,
                                    asrError = asrState.error,
                                    levelProvider = { recLevel },
                                    liveTranscriptText = liveText,
                                    isTranslating = translating,
                                    statusBanner = dStatus,
                                    hyMtReady = assetsState.hyMtReady,
                                    translatorState = translatorState,
                                    onStartRecording = { lang -> startManualVoice(lang) },
                                    onStopRecording = { finishManualVoice() },
                                    onCancelRecording = { cancelManualVoice() },
                                    onToggleHandsFree = {
                                        if (handsFreeActive.value) stopHandsFree() else startHandsFree()
                                    },
                                    onTranslateTypedText = { text, lang -> translateAndAppend(text, lang) },
                                    onRetranslateEditedMessage = { msg, edited -> retranslateMessage(msg, edited) },
                                    onSpeak = { text, lang -> speakText(text, lang) },
                                    onShowFullscreen = { msg ->
                                        signboard = SignboardPayload(
                                            zh = msg.chineseText,
                                            pinyin = msg.chinesePinyin,
                                            ru = msg.russianText
                                        )
                                    },
                                    onShowQuickCard = { card ->
                                        signboard = SignboardPayload(
                                            zh = card.zh,
                                            pinyin = card.pinyin.ifBlank { PinyinHelper.toPinyin(card.zh) },
                                            ru = card.ru,
                                            note = card.note,
                                            attachFoodPrefs = card.category == PhraseCategory.FOOD_MENU
                                        )
                                    },
                                    onToggleFlipTop = {
                                        app.settingsRepository.updateSettings { it.copy(flipTopHalf = !it.flipTopHalf) }
                                    },
                                    onToggleStyle = {
                                        app.settingsRepository.updateSettings {
                                            val next = if (it.translationStyle == TranslationStyle.CONCISE) {
                                                TranslationStyle.POLITE
                                            } else {
                                                TranslationStyle.CONCISE
                                            }
                                            it.copy(translationStyle = next)
                                        }
                                    },
                                    onClearDialogue = { app.settingsRepository.clearDialogue() },
                                    onOpenReadiness = { selectedTab = 3 },
                                    onOpenPhrasebook = { selectedTab = 1 }
                                )

                                1 -> PhrasebookScreen(
                                    settings = settings,
                                    onSpeakChinese = { zh -> speakText(zh, TravelLanguage.ZH) },
                                    onShowFullscreen = { card ->
                                        signboard = SignboardPayload(
                                            zh = card.zh,
                                            pinyin = card.pinyin.ifBlank { PinyinHelper.toPinyin(card.zh) },
                                            ru = card.ru,
                                            note = card.note,
                                            attachFoodPrefs = card.category == PhraseCategory.FOOD_MENU
                                        )
                                    },
                                    onAddCustomPlace = { ru, zh, note ->
                                        app.settingsRepository.addCustomPlace(ru, zh, note)
                                    },
                                    onDeleteCustomPlace = { id ->
                                        app.settingsRepository.deleteCustomPlace(id)
                                    },
                                    onToggleFoodPref = { prefId ->
                                        app.settingsRepository.toggleFoodPreference(prefId)
                                    },
                                    onOpenCalculator = { showCalculator = true }
                                )

                                2 -> PhotoTranslateScreen(
                                    hasCameraPermission = camOk,
                                    hyMtReady = assetsState.hyMtReady,
                                    previewBitmap = pBitmap,
                                    ocrResults = pBlocks,
                                    isBusy = pBusy,
                                    statusMessage = pStatus,
                                    errorMessage = pErr,
                                    showPinyin = settings.showPinyin,
                                    enableInteractiveOverlay = settings.enableInteractiveMenuOverlay,
                                    enableAutoPriceConversion = settings.enableAutoPriceConversion,
                                    yuanToRubleRate = settings.yuanToRubleRate,
                                    onRequestCameraPermission = {
                                        camPermLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    onCapturedFile = { file -> processPhotoFile(file) },
                                    onPickFromGallery = {
                                        galleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearPhoto = { clearPhotoState() },
                                    onSpeakWantThisDish = { block ->
                                        val prefsSuffix = if (settings.attachFoodPrefsToSignboard && settings.activeFoodPrefIds.isNotEmpty()) {
                                            val prefZh = settings.activeFoodPrefIds
                                                .mapNotNull { FoodPreference.fromId(it)?.zhLabel }
                                                .joinToString("，")
                                            if (prefZh.isNotEmpty()) "，$prefZh" else ""
                                        } else ""
                                        speakText("我们要这个：${block.originalZh}$prefsSuffix", TravelLanguage.ZH)
                                    },
                                    onShowDishFullscreen = { block ->
                                        signboard = SignboardPayload(
                                            zh = block.originalZh,
                                            pinyin = block.pinyin,
                                            ru = block.translatedRu.ifBlank { strings.photoDishTitleFallback },
                                            note = strings.photoDishShowWaiter,
                                            attachFoodPrefs = true
                                        )
                                    },
                                    onOpenReadiness = { selectedTab = 3 }
                                )

                                3 -> ReadinessScreen(
                                    assetsState = assetsState,
                                    updateState = updateState,
                                    asrState = asrState,
                                    translatorState = translatorState,
                                    settings = settings,
                                    selfTestLog = testLog,
                                    micTestActive = mTestActive,
                                    onCheckUpdates = {
                                        app.appScope.launch {
                                            app.appUpdater.checkForUpdates(
                                                offlineOnly = settings.offlineOnlyMode,
                                                silent = false
                                            )
                                            app.modelManager.checkAsrModelUpdates(
                                                offlineOnly = settings.offlineOnlyMode,
                                                silent = false
                                            )
                                        }
                                    },
                                    onInstallUpdate = { rel ->
                                        app.appScope.launch {
                                            app.appUpdater.downloadAndInstall(rel, settings.offlineOnlyMode)
                                        }
                                    },
                                    onUpdateAsrModel = { update ->
                                        app.appScope.launch {
                                            val ok = app.modelManager.downloadAndInstallAsrUpdate(
                                                update = update,
                                                offlineOnly = settings.offlineOnlyMode,
                                                validatePair = { asr, vad -> app.dualAsr.validatePair(asr, vad) }
                                            )
                                            if (ok) {
                                                app.dualAsr.loadBothIfAvailable(forceReload = true)
                                            }
                                        }
                                    },
                                    onRetryBlockedAsset = { spec ->
                                        app.appScope.launch {
                                            when (spec.id) {
                                                OfflineModelManager.HY_MT_SPEC.id -> {
                                                    app.modelManager.clearNativeLoadGuard("hymt")
                                                    app.translator.ensureLoaded(forceReload = true)
                                                }
                                                OfflineModelManager.TTS_ZH_SPEC.id -> {
                                                    app.modelManager.clearNativeLoadGuard(spec.id)
                                                    app.tts.reloadLanguage(TravelLanguage.ZH)
                                                }
                                                OfflineModelManager.TTS_RU_SPEC.id -> {
                                                    app.modelManager.clearNativeLoadGuard(spec.id)
                                                    app.tts.reloadLanguage(TravelLanguage.RU)
                                                }
                                            }
                                        }
                                    },
                                    onDownloadAll = {
                                        app.appScope.launch {
                                            val ok = app.modelManager.downloadAllMissing(settings.offlineOnlyMode)
                                            if (ok) {
                                                app.tts.reloadLanguage(TravelLanguage.ZH)
                                                app.tts.reloadLanguage(TravelLanguage.RU)
                                                app.translator.ensureLoaded(forceReload = true)
                                            }
                                        }
                                    },
                                    onDownloadOne = { spec ->
                                        app.appScope.launch {
                                            val ok = app.modelManager.downloadAsset(spec, settings.offlineOnlyMode)
                                            if (ok) {
                                                when (spec.id) {
                                                    OfflineModelManager.HY_MT_SPEC.id -> app.translator.ensureLoaded(forceReload = true)
                                                    OfflineModelManager.TTS_ZH_SPEC.id -> app.tts.reloadLanguage(TravelLanguage.ZH)
                                                    OfflineModelManager.TTS_RU_SPEC.id -> app.tts.reloadLanguage(TravelLanguage.RU)
                                                }
                                            }
                                        }
                                    },
                                    onCancelDownload = { app.modelManager.cancelActiveDownload() },
                                    onDeleteAsset = { spec ->
                                        app.appScope.launch {
                                            when (spec.id) {
                                                OfflineModelManager.HY_MT_SPEC.id -> app.translator.unloadAndAwait()
                                                OfflineModelManager.TTS_ZH_SPEC.id -> app.tts.unloadLanguage(TravelLanguage.ZH)
                                                OfflineModelManager.TTS_RU_SPEC.id -> app.tts.unloadLanguage(TravelLanguage.RU)
                                            }
                                            app.modelManager.deleteAsset(spec)
                                        }
                                    },
                                    onDeleteLegacyModels = {
                                        val freedBytes = app.modelManager.deleteLegacyModels()
                                        val freedMb = freedBytes / (1024 * 1024)
                                        Toast.makeText(
                                            this@MainActivity,
                                            String.format(currentStrings.freedMbFmt, freedMb),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onUnloadTranslatorNow = {
                                        app.translator.unload()
                                        Toast.makeText(
                                            this@MainActivity,
                                            currentStrings.translatorUnloadedToast,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onRunSelfTest = { runOfflineSelfTest() },
                                    onRunMicTest = { runMicTest3Sec() },
                                    onTestVoice = { lang ->
                                        val sample = if (lang == TravelLanguage.ZH) {
                                            currentStrings.voiceSampleZh
                                        } else {
                                            currentStrings.voiceSampleRu
                                        }
                                        speakText(sample, lang)
                                    },
                                    onUpdateSettings = { transform ->
                                        app.settingsRepository.updateSettings(transform)
                                    }
                                )
                            }
                        }
                    }

                    signboard?.let { sb ->
                        val prefs = if (sb.attachFoodPrefs && settings.attachFoodPrefsToSignboard) {
                            settings.activeFoodPrefIds.mapNotNull { FoodPreference.fromId(it) }
                        } else {
                            emptyList()
                        }
                        FullscreenSignboardDialog(
                            chineseText = sb.zh,
                            pinyin = sb.pinyin,
                            russianText = sb.ru,
                            note = sb.note,
                            foodPrefs = prefs,
                            autoMaxBrightness = settings.autoMaxBrightnessOnSignboard,
                            keepScreenOn = settings.keepScreenOnSignboard,
                            autoSpeakOnOpen = settings.autoSpeakOnSignboard,
                            showQuickReplies = settings.showQuickRepliesOnSignboard,
                            showVolumeWarning = settings.showVolumeWarning,
                            onSpeakChinese = { textZh -> speakText(textZh, TravelLanguage.ZH) },
                            onQuickReplySelected = { option -> speakText(option.ru, TravelLanguage.RU) },
                            onDismiss = { signboard = null }
                        )
                    }

                    if (showCalculator) {
                        PriceCalculatorSheet(
                            yuanToRubleRate = settings.yuanToRubleRate,
                            onSpeakOfferChinese = { amount ->
                                speakText("${amount}块可以吗？", TravelLanguage.ZH)
                            },
                            onDismiss = { showCalculator = false }
                        )
                    }

                    if (!settings.uiLanguageSelected) {
                        LanguagePickerDialog(
                            onSelectLanguage = { chosen ->
                                app.settingsRepository.updateSettings {
                                    it.copy(uiLanguage = chosen, uiLanguageSelected = true)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingImageIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        app.modelManager.refreshStatus()
        app.appUpdater.retryPendingInstallIfPermitted()
    }

    override fun onPause() {
        super.onPause()
        // Stop mic cleanly if a call, overlay, or another app takes focus (prevents zombie LISTENING state)
        if (handsFreeActive.value || recordingLang.value != null) {
            stopAllVoiceInput()
        }
    }

    override fun onStop() {
        super.onStop()
        if (handsFreeActive.value || recordingLang.value != null) {
            stopAllVoiceInput()
        }
    }

    private fun refreshPermissions() {
        hasMicPerm.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasCamPerm.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun handleIncomingImageIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (uri != null) {
            requestedTab.value = 2
            processPhotoUri(uri)
        }
    }

    private fun buildContextPhrases(): List<String> {
        val s = app.settingsRepository.settings.value
        if (!s.enableSmartGlossary) return emptyList()
        val list = mutableListOf(
            "Санья", "Ялунвань", "Дадунхай", "Саньавань", "Наньшань", "Учжичжоу",
            "三亚", "亚龙湾", "大东海", "南山", "蜈支洲岛", "不要辣", "香菜", "买单", "打表"
        )
        s.customPlaces.forEach { place ->
            list.add(place.ru)
            list.add(place.zh)
        }
        return list
    }

    private fun buildTranslationGlossary(): List<Pair<String, String>> {
        val s = app.settingsRepository.settings.value
        if (!s.enableSmartGlossary) return emptyList()
        val glossary = mutableListOf(
            "цзинь" to "斤（500克）",
            "Ялунвань" to "亚龙湾",
            "Дадунхай" to "大东海",
            "Санья" to "三亚",
            "Наньшань" to "南山"
        )
        s.customPlaces.forEach { place ->
            if (place.ru.isNotBlank() && place.zh.isNotBlank()) {
                glossary.add(place.ru to place.zh)
            }
        }
        return glossary
    }

    private fun vibrateTick() {
        if (!app.settingsRepository.settings.value.enableHapticFeedback) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(22L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun stopAllVoiceInput() {
        voiceSessionGen.incrementAndGet()
        val oldHfJob = handsFreeJob
        handsFreeJob = null
        val oldStart = manualStartJob
        manualStartJob = null
        val oldFinish = manualFinishJob
        manualFinishJob = null
        handsFreeChunkChannel?.close()
        handsFreeChunkChannel = null
        handsFreeActive.value = false
        handsFreePhase.value = HandsFreePhase.IDLE
        handsFreeLiveLang.value = null
        recordingLang.value = null
        app.translator.cancelCurrent()
        app.tts.stop()
        enqueueVoiceCleanup(oldHfJob, oldStart, oldFinish)
    }

    private fun enqueueVoiceCleanup(vararg jobs: Job?): Job {
        val prevCleanup = voiceCleanupJob
        val cleanup = lifecycleScope.launch(Dispatchers.IO) {
            withContext(NonCancellable) {
                prevCleanup?.join()
                for (j in jobs) {
                    j?.cancelAndJoin()
                }
                recorder.cancel()
                app.dualAsr.cancelListening()
            }
        }
        voiceCleanupJob = cleanup
        return cleanup
    }

    private fun handleRecorderError(gen: Long, message: String) {
        lifecycleScope.launch(Dispatchers.Main) {
            if (voiceSessionGen.get() != gen) return@launch
            stopAllVoiceInput()
            dialogueStatus.value = "${currentStrings.micStartError}: $message"
        }
    }

    // === MANUAL SMART / TOGGLE / HOLD RECORDING ===

    private fun startManualVoice(lang: TravelLanguage) {
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (recordingLang.value != null) return

        val prevHfJob = if (handsFreeActive.value || handsFreeJob != null) {
            val j = handsFreeJob
            handsFreeJob = null
            handsFreeChunkChannel?.close()
            handsFreeChunkChannel = null
            handsFreeActive.value = false
            handsFreePhase.value = HandsFreePhase.IDLE
            handsFreeLiveLang.value = null
            j
        } else null

        val prevStart = manualStartJob
        val prevFinish = manualFinishJob
        val prevCleanup = if (prevHfJob != null || prevStart != null || prevFinish != null) {
            enqueueVoiceCleanup(prevHfJob, prevStart, prevFinish)
        } else {
            voiceCleanupJob
        }

        val gen = voiceSessionGen.incrementAndGet()
        app.translator.cancelCurrent()
        app.tts.stop()
        dialogueStatus.value = null
        recordingLang.value = lang
        vibrateTick()

        manualStartJob = lifecycleScope.launch {
            try {
                prevCleanup?.join()
                if (!isActive || voiceSessionGen.get() != gen || recordingLang.value == null) return@launch

                if (!app.dualAsr.state.value.bothReady) {
                    app.dualAsr.loadBothIfAvailable()
                }
                if (!isActive || voiceSessionGen.get() != gen || recordingLang.value == null) return@launch

                app.dualAsr.startListening(lang, contextPhrases = buildContextPhrases())
                if (!isActive || voiceSessionGen.get() != gen || recordingLang.value == null) {
                    app.dualAsr.cancelListening()
                    return@launch
                }
                recorder.start(
                    context = this@MainActivity,
                    continuousMode = false,
                    onChunk = { chunk ->
                        if (voiceSessionGen.get() == gen) app.dualAsr.pushChunk(chunk)
                    },
                    onAutoStop = {
                        lifecycleScope.launch(Dispatchers.Main) {
                            if (voiceSessionGen.get() == gen) finishManualVoice()
                        }
                    },
                    onError = { msg -> handleRecorderError(gen, msg) }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (voiceSessionGen.get() == gen) {
                    recordingLang.value = null
                    dialogueStatus.value = t.message ?: currentStrings.micStartError
                }
            }
        }
    }

    private fun finishManualVoice() {
        val lang = recordingLang.value ?: return
        val gen = voiceSessionGen.incrementAndGet()
        val startJob = manualStartJob
        manualStartJob = null
        recordingLang.value = null
        vibrateTick()

        manualFinishJob = lifecycleScope.launch {
            try {
                startJob?.join()
                val rec = recorder.stop()
                if (voiceSessionGen.get() != gen) {
                    app.dualAsr.cancelListening()
                    return@launch
                }
                if (rec.durationSec < 0.25) {
                    app.dualAsr.cancelListening()
                    dialogueStatus.value = currentStrings.tooShortPhrase
                    return@launch
                }
                val asrResult = app.dualAsr.finishListening()
                val text = asrResult.text.trim()
                if (text.isEmpty()) {
                    dialogueStatus.value = currentStrings.speechNotRecognized
                    return@launch
                }
                if (voiceSessionGen.get() == gen) {
                    translateAndAppend(text, lang)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (voiceSessionGen.get() == gen) {
                    dialogueStatus.value = t.message ?: currentStrings.asrError
                }
            }
        }
    }

    private fun cancelManualVoice() {
        voiceSessionGen.incrementAndGet()
        val oldStart = manualStartJob
        val oldFinish = manualFinishJob
        manualStartJob = null
        manualFinishJob = null
        recordingLang.value = null
        vibrateTick()
        enqueueVoiceCleanup(oldStart, oldFinish)
        dialogueStatus.value = currentStrings.recordingCancelled
    }

    // === HANDS-FREE AUTO RU <-> ZH MODE (NO BUTTONS) ===

    private fun startHandsFree() {
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (handsFreeActive.value) return

        val oldStart = manualStartJob
        val oldFinish = manualFinishJob
        val oldHf = handsFreeJob
        manualStartJob = null
        manualFinishJob = null
        handsFreeJob = null
        recordingLang.value = null

        val cleanup = enqueueVoiceCleanup(oldHf, oldStart, oldFinish)

        val gen = voiceSessionGen.incrementAndGet()
        app.translator.cancelCurrent()
        app.tts.stop()
        dialogueStatus.value = null
        handsFreeActive.value = true
        handsFreePhase.value = HandsFreePhase.LISTENING
        handsFreeLiveLang.value = null
        handsFreeIgnoreMicUntilMs = 0L
        vibrateTick()

        val channel = Channel<FloatArray>(
            capacity = HANDS_FREE_CHANNEL_CAPACITY,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        handsFreeChunkChannel = channel

        handsFreeJob = lifecycleScope.launch {
            try {
                // Ensure any previous AudioRecord/ASR cleanup completed BEFORE opening mic again
                cleanup.join()
                if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) return@launch

                if (!app.dualAsr.state.value.handsFreeReady) {
                    val retryLoad = app.dualAsr.state.value.error != null
                    app.dualAsr.loadBothIfAvailable(forceReload = retryLoad)
                }
                if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) return@launch

                if (!app.dualAsr.state.value.handsFreeReady) {
                    dialogueStatus.value = currentStrings.handsFreeUnavailable
                    stopHandsFree()
                    return@launch
                }

                app.dualAsr.resetVad()
                if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) return@launch

                recorder.start(
                    context = this@MainActivity,
                    continuousMode = true,
                    onChunk = { chunk ->
                        if (voiceSessionGen.get() == gen && handsFreeActive.value) {
                            channel.trySend(chunk)
                        }
                    },
                    onError = { msg -> handleRecorderError(gen, msg) }
                )

                val preRoll = ArrayDeque<FloatArray>()
                var preRollSamples = 0
                val utteranceChunks = ArrayList<FloatArray>()
                var utteranceSamples = 0
                var silenceSamples = 0
                var speechSamples = 0
                var inSpeech = false
                var streamingLang: TravelLanguage? = null
                var nextLidAttemptSamples = HandsFreePolicy.EARLY_LID_SAMPLES

                for (chunk in channel) {
                    if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break

                    val now = SystemClock.elapsedRealtime()
                    if (app.tts.isSpeaking.value || now < handsFreeIgnoreMicUntilMs) {
                        if (inSpeech) {
                            inSpeech = false
                            utteranceChunks.clear()
                            utteranceSamples = 0
                            silenceSamples = 0
                            speechSamples = 0
                            nextLidAttemptSamples = HandsFreePolicy.EARLY_LID_SAMPLES
                            if (streamingLang != null) {
                                app.dualAsr.cancelListening()
                                streamingLang = null
                                handsFreeLiveLang.value = null
                            }
                        }
                        preRoll.clear()
                        preRollSamples = 0
                        continue
                    }

                    val vadProb = app.dualAsr.processVad(chunk)
                    val threshold = if (inSpeech) {
                        HandsFreePolicy.VAD_CONTINUE_THRESHOLD
                    } else {
                        HandsFreePolicy.VAD_START_THRESHOLD
                    }

                    if (!inSpeech) {
                        preRoll.addLast(chunk)
                        preRollSamples += chunk.size
                        while (preRollSamples > HandsFreePolicy.PRE_ROLL_SAMPLES && preRoll.size > 1) {
                            preRollSamples -= preRoll.removeFirst().size
                        }

                        if (vadProb >= threshold) {
                            inSpeech = true
                            silenceSamples = 0
                            speechSamples = chunk.size
                            utteranceChunks.clear()
                            utteranceSamples = 0
                            for (p in preRoll) {
                                utteranceChunks.add(p)
                                utteranceSamples += p.size
                            }
                            preRoll.clear()
                            preRollSamples = 0
                            nextLidAttemptSamples = HandsFreePolicy.EARLY_LID_SAMPLES
                            streamingLang = null
                            handsFreeLiveLang.value = null
                            handsFreePhase.value = HandsFreePhase.DETECTING_LANG
                        } else if (handsFreePhase.value != HandsFreePhase.LISTENING) {
                            handsFreePhase.value = HandsFreePhase.LISTENING
                        }
                    } else {
                        utteranceChunks.add(chunk)
                        utteranceSamples += chunk.size

                        if (vadProb >= threshold) {
                            silenceSamples = 0
                            speechSamples += chunk.size
                        } else {
                            silenceSamples += chunk.size
                        }

                        if (streamingLang != null) {
                            app.dualAsr.pushChunk(chunk)
                        } else if (
                            utteranceSamples >= nextLidAttemptSamples &&
                            nextLidAttemptSamples <= MAX_EARLY_LID_SAMPLES
                        ) {
                            nextLidAttemptSamples += EARLY_LID_RETRY_STEP
                            val snapshot = mergeChunks(utteranceChunks, utteranceSamples)
                            val lidRes = app.dualAsr.detectLanguageRuZh(snapshot)
                            if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break
                            val picked = HandsFreePolicy.resolveLanguage(
                                lid = lidRes,
                                lastSpeakerLang = lastSpeakerLang,
                                isFinal = false
                            )
                            if (picked != null) {
                                streamingLang = picked
                                handsFreeLiveLang.value = picked
                                handsFreePhase.value = if (picked == TravelLanguage.RU) {
                                    HandsFreePhase.TRANSCRIBING_RU
                                } else {
                                    HandsFreePhase.TRANSCRIBING_ZH
                                }
                                app.dualAsr.startListening(picked, contextPhrases = buildContextPhrases())
                                app.dualAsr.pushChunk(snapshot)
                            }
                        }

                        val silenceMs = (silenceSamples * 1000L) / AudioRecorder.SAMPLE_RATE
                        val durationMs = (utteranceSamples * 1000L) / AudioRecorder.SAMPLE_RATE
                        val speechApproxMs = (speechSamples * 1000L) / AudioRecorder.SAMPLE_RATE
                        val silenceLimit = app.settingsRepository.settings.value.autoSilenceMs

                        if (silenceMs >= silenceLimit || durationMs >= HandsFreePolicy.MAX_UTTERANCE_MS) {
                            val totalAudio = mergeChunks(utteranceChunks, utteranceSamples)
                            val prevStreamLang = streamingLang

                            inSpeech = false
                            utteranceChunks.clear()
                            utteranceSamples = 0
                            silenceSamples = 0
                            speechSamples = 0
                            nextLidAttemptSamples = HandsFreePolicy.EARLY_LID_SAMPLES
                            streamingLang = null
                            handsFreeLiveLang.value = null

                            if (speechApproxMs < HandsFreePolicy.MIN_SPEECH_MS) {
                                if (prevStreamLang != null) app.dualAsr.cancelListening()
                                drainChannelAndResetVad(channel, preRoll)
                                preRollSamples = 0
                                if (handsFreeActive.value && voiceSessionGen.get() == gen) {
                                    handsFreePhase.value = HandsFreePhase.LISTENING
                                }
                                continue
                            }

                            if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break
                            handsFreePhase.value = HandsFreePhase.TRANSLATING

                            val finalLid = app.dualAsr.detectLanguageRuZh(totalAudio)
                            if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break

                            val resolvedLang = if (prevStreamLang != null) {
                                val switchTo = HandsFreePolicy.shouldSwitchTranscriptEngine(prevStreamLang, finalLid)
                                switchTo ?: prevStreamLang
                            } else {
                                HandsFreePolicy.resolveLanguage(finalLid, lastSpeakerLang, isFinal = true)
                                    ?: TravelLanguage.RU
                            }

                            val transcript = when {
                                prevStreamLang == null -> {
                                    app.dualAsr.transcribeFull(totalAudio, resolvedLang)
                                }
                                prevStreamLang != resolvedLang -> {
                                    app.dualAsr.cancelListening()
                                    app.dualAsr.transcribeFull(totalAudio, resolvedLang)
                                }
                                else -> {
                                    app.dualAsr.finishListening()
                                }
                            }
                            if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break

                            val cleanText = transcript.text.trim()
                            if (cleanText.length < 2) {
                                drainChannelAndResetVad(channel, preRoll)
                                preRollSamples = 0
                                if (handsFreeActive.value && voiceSessionGen.get() == gen) {
                                    handsFreePhase.value = HandsFreePhase.LISTENING
                                }
                                continue
                            }

                            lastSpeakerLang = resolvedLang
                            val speakBothWays = app.settingsRepository.settings.value.autoSpeakInHandsFree
                            translateAndAppendBlocking(
                                sourceText = cleanText,
                                sourceLang = resolvedLang,
                                forceSpeak = speakBothWays
                            )

                            if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break
                            handsFreePhase.value = HandsFreePhase.COOLDOWN
                            handsFreeIgnoreMicUntilMs = SystemClock.elapsedRealtime() + HandsFreePolicy.ECHO_COOLDOWN_MS
                            delay(HandsFreePolicy.ECHO_COOLDOWN_MS)
                            if (!isActive || !handsFreeActive.value || voiceSessionGen.get() != gen) break

                            // Drain stale audio recorded during TTS playback so the app never hears itself
                            drainChannelAndResetVad(channel, preRoll)
                            preRollSamples = 0
                            if (handsFreeActive.value && voiceSessionGen.get() == gen) {
                                handsFreePhase.value = HandsFreePhase.LISTENING
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (voiceSessionGen.get() == gen) {
                    dialogueStatus.value = t.message ?: currentStrings.handsFreeError
                    stopHandsFree()
                }
            }
        }
    }

    private suspend fun drainChannelAndResetVad(
        channel: Channel<FloatArray>,
        preRoll: ArrayDeque<FloatArray>
    ) {
        while (channel.tryReceive().isSuccess) {
            // discard stale/echo frame
        }
        preRoll.clear()
        app.dualAsr.resetVad()
    }

    private fun stopHandsFree() {
        if (!handsFreeActive.value && handsFreeJob == null) return
        voiceSessionGen.incrementAndGet()
        handsFreeActive.value = false
        handsFreePhase.value = HandsFreePhase.IDLE
        handsFreeLiveLang.value = null
        handsFreeChunkChannel?.close()
        handsFreeChunkChannel = null
        val job = handsFreeJob
        handsFreeJob = null
        app.translator.cancelCurrent()
        app.tts.stop()
        enqueueVoiceCleanup(job)
    }

    private fun mergeChunks(chunks: List<FloatArray>, total: Int): FloatArray {
        val out = FloatArray(total)
        var pos = 0
        for (c in chunks) {
            System.arraycopy(c, 0, out, pos, c.size)
            pos += c.size
        }
        return out
    }

    // === TRANSLATION & EDIT ===

    private fun translateAndAppend(sourceText: String, sourceLang: TravelLanguage) {
        lifecycleScope.launch {
            translateAndAppendBlocking(sourceText, sourceLang, forceSpeak = null)
        }
    }

    private suspend fun translateAndAppendBlocking(
        sourceText: String,
        sourceLang: TravelLanguage,
        forceSpeak: Boolean?
    ) {
        val targetLang = sourceLang.opposite()
        val s = app.settingsRepository.settings.value
        isTranslatingDialogue.value = true
        dialogueStatus.value = currentStrings.translatingOffline
        try {
            val res = app.translator.translate(
                text = sourceText,
                sourceLang = sourceLang,
                targetLang = targetLang,
                isMenuOcr = false,
                style = s.translationStyle,
                glossary = buildTranslationGlossary()
            )
            if (res.translatedText.isBlank()) {
                dialogueStatus.value = null
                return
            }
            val zhText = if (sourceLang == TravelLanguage.ZH) sourceText else res.translatedText
            val msg = DialogueMessage(
                speakerLang = sourceLang,
                sourceText = sourceText,
                translatedText = res.translatedText,
                chinesePinyin = PinyinHelper.toPinyin(zhText),
                elapsedMs = res.elapsedMs
            )
            app.settingsRepository.addDialogueMessage(msg)
            lastSpeakerLang = sourceLang
            dialogueStatus.value = null

            val shouldSpeak = forceSpeak ?: ((targetLang == TravelLanguage.ZH && s.speakChineseForRussian) ||
                (targetLang == TravelLanguage.RU && s.speakRussianForChinese))
            if (shouldSpeak && res.translatedText.isNotBlank()) {
                if (handsFreeActive.value) handsFreePhase.value = HandsFreePhase.SPEAKING
                speakTextBlocking(res.translatedText, targetLang)
            }
        } catch (ce: CancellationException) {
            dialogueStatus.value = null
            throw ce
        } catch (t: Throwable) {
            dialogueStatus.value = t.message ?: currentStrings.translationError
        } finally {
            isTranslatingDialogue.value = false
        }
    }

    private fun retranslateMessage(original: DialogueMessage, fixedSourceText: String) {
        lifecycleScope.launch {
            val targetLang = original.speakerLang.opposite()
            val s = app.settingsRepository.settings.value
            isTranslatingDialogue.value = true
            dialogueStatus.value = currentStrings.translatingEdited
            try {
                val res = app.translator.translate(
                    text = fixedSourceText,
                    sourceLang = original.speakerLang,
                    targetLang = targetLang,
                    style = s.translationStyle,
                    glossary = buildTranslationGlossary()
                )
                val zhText = if (original.speakerLang == TravelLanguage.ZH) fixedSourceText else res.translatedText
                val updated = original.copy(
                    sourceText = fixedSourceText,
                    translatedText = res.translatedText,
                    chinesePinyin = PinyinHelper.toPinyin(zhText),
                    elapsedMs = res.elapsedMs
                )
                app.settingsRepository.replaceDialogueMessage(updated)
                dialogueStatus.value = null
            } catch (ce: CancellationException) {
                dialogueStatus.value = null
                throw ce
            } catch (t: Throwable) {
                dialogueStatus.value = t.message ?: currentStrings.retranslationError
            } finally {
                isTranslatingDialogue.value = false
            }
        }
    }

    private fun speakText(text: String, lang: TravelLanguage) {
        lifecycleScope.launch {
            speakTextBlocking(text, lang)
        }
    }

    private suspend fun speakTextBlocking(text: String, lang: TravelLanguage) {
        val s = app.settingsRepository.settings.value
        val res = app.tts.speak(
            text = text,
            language = lang,
            speed = s.speechRate,
            mode = s.ttsMode
        )
        res.onFailure { err ->
            Toast.makeText(
                this@MainActivity,
                err.message ?: currentStrings.ttsError,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // === PHOTO OCR PIPELINE ===

    private fun processPhotoUri(uri: Uri) {
        startPhotoPipeline { app.photoOcr.recognizeFromUri(uri) }
    }

    private fun processPhotoFile(file: File) {
        startPhotoPipeline {
            try {
                app.photoOcr.recognizeFromFile(file)
            } finally {
                file.delete()
            }
        }
    }

    private fun startPhotoPipeline(recognize: suspend () -> RecognizedPhotoText) {
        ocrJob?.cancel()
        ocrJob = lifecycleScope.launch {
            isOcrBusy.value = true
            ocrError.value = null
            ocrStatus.value = currentStrings.photoRecognizingStatus
            try {
                val rec = recognize()
                photoBitmap.value = rec.previewBitmap
                if (rec.blocks.isEmpty()) {
                    ocrBlocks.value = emptyList()
                    ocrStatus.value = null
                    isOcrBusy.value = false
                    return@launch
                }

                val initial = rec.blocks.map { item ->
                    OcrBlockResult(
                        id = UUID.randomUUID().toString(),
                        originalZh = item.text,
                        translatedRu = "",
                        pinyin = PinyinHelper.toPinyin(item.text),
                        bounds = item.bounds,
                        detectedPriceYuan = item.detectedPriceYuan,
                        isTranslating = true
                    )
                }
                ocrBlocks.value = initial

                if (!app.modelManager.state.value.hyMtReady) {
                    ocrBlocks.value = initial.map {
                        it.copy(
                            isTranslating = false,
                            error = currentStrings.photoNeedHyMtInline
                        )
                    }
                    ocrStatus.value = String.format(currentStrings.photoNoHyMtLinesFmt, initial.size)
                    isOcrBusy.value = false
                    return@launch
                }

                val total = initial.size
                for (index in initial.indices) {
                    val item = initial[index]
                    ocrStatus.value = String.format(currentStrings.photoTranslatingLineFmt, index + 1, total)
                    val updated = try {
                        val tr = app.translator.translate(
                            text = item.originalZh,
                            sourceLang = TravelLanguage.ZH,
                            targetLang = TravelLanguage.RU,
                            isMenuOcr = true
                        )
                        item.copy(translatedRu = tr.translatedText, isTranslating = false)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (err: Throwable) {
                        item.copy(
                            isTranslating = false,
                            error = err.message ?: currentStrings.photoLineError
                        )
                    }
                    val currentList = ocrBlocks.value.toMutableList()
                    if (index < currentList.size) {
                        currentList[index] = updated
                        ocrBlocks.value = currentList
                    }
                }
                ocrStatus.value = String.format(currentStrings.photoDoneLinesFmt, total)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                ocrError.value = t.message ?: currentStrings.photoProcessError
            } finally {
                isOcrBusy.value = false
            }
        }
    }

    private fun clearPhotoState() {
        ocrJob?.cancel()
        app.translator.cancelCurrent()
        photoBitmap.value = null
        ocrBlocks.value = emptyList()
        ocrStatus.value = null
        ocrError.value = null
        isOcrBusy.value = false
    }

    // === FLIGHT CHECKLIST TESTS ===

    private fun runMicTest3Sec() {
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (handsFreeActive.value || recordingLang.value != null) stopAllVoiceInput()
        val cleanup = voiceCleanupJob
        val gen = voiceSessionGen.incrementAndGet()
        lifecycleScope.launch {
            micTestActive.value = true
            selfTestLog.value = currentStrings.micTestPrompt
            try {
                cleanup?.join()
                if (voiceSessionGen.get() != gen) return@launch
                var peak = 0f
                recorder.start(
                    context = this@MainActivity,
                    continuousMode = false,
                    onChunk = { chunk ->
                        for (s in chunk) {
                            val a = kotlin.math.abs(s)
                            if (a > peak) peak = a
                        }
                    },
                    onError = { msg ->
                        selfTestLog.value = "• Mic: ✗ $msg"
                    }
                )
                delay(3000L)
                val res = recorder.stop()
                val ok = peak > 0.03f && res.durationSec > 1.5
                selfTestLog.value = if (ok) {
                    String.format(currentStrings.micTestOkFmt, peak, res.durationSec)
                } else {
                    String.format(currentStrings.micTestLowFmt, peak)
                }
            } catch (ce: CancellationException) {
                withContext(NonCancellable) { recorder.cancel() }
                throw ce
            } catch (t: Throwable) {
                selfTestLog.value = "• Mic: ✗ ${t.message}"
            } finally {
                micTestActive.value = false
            }
        }
    }

    private fun runOfflineSelfTest() {
        lifecycleScope.launch {
            val s = currentStrings
            selfTestLog.value = s.selfTestChecking
            val sb = StringBuilder()
            val asr = app.dualAsr.state.value
            sb.appendLine("${s.selfTestAsrLabel}${if (asr.bothReady) s.selfTestAsrOk else s.selfTestAsrWarn}")
            sb.appendLine("${s.selfTestLidLabel}${if (asr.handsFreeReady) s.selfTestLidOk else s.selfTestLidWarn}")
            sb.appendLine(s.selfTestOcrOk)
            if (app.modelManager.resolveHyMtFile() != null) {
                val shaOk = withContext(Dispatchers.IO) { app.modelManager.verifyInstalledHyMtIntegrity() }
                sb.appendLine(if (shaOk) s.selfTestShaOk else s.selfTestShaFail)
            }
            try {
                val t1 = app.translator.translate(
                    text = s.selfTestSampleRu,
                    sourceLang = TravelLanguage.RU,
                    targetLang = TravelLanguage.ZH,
                    style = app.settingsRepository.settings.value.translationStyle,
                    glossary = buildTranslationGlossary()
                )
                sb.appendLine("• RU→ZH (${t1.elapsedMs} ms): ${t1.translatedText}")
                val t2 = app.translator.translate(
                    text = s.selfTestSampleZh,
                    sourceLang = TravelLanguage.ZH,
                    targetLang = TravelLanguage.RU
                )
                sb.appendLine("• ZH→RU (${t2.elapsedMs} ms): ${t2.translatedText}")
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                sb.appendLine("${s.selfTestErrorLabel}${t.message}")
            }
            selfTestLog.value = sb.toString().trim()
        }
    }
}
