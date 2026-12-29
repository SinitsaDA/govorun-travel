package ru.sinitsada.govorun.travel

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.sinitsada.govorun.travel.asr.DualAsrManager
import ru.sinitsada.govorun.travel.data.AppUpdater
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.SettingsRepository
import ru.sinitsada.govorun.travel.ocr.PhotoOcrEngine
import ru.sinitsada.govorun.travel.translate.HyMtTranslatorEngine
import ru.sinitsada.govorun.travel.tts.OfflineTtsEngine

class GovorunTravelApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var modelManager: OfflineModelManager
        private set
    lateinit var appUpdater: AppUpdater
        private set
    lateinit var dualAsr: DualAsrManager
        private set
    lateinit var translator: HyMtTranslatorEngine
        private set
    lateinit var tts: OfflineTtsEngine
        private set
    lateinit var photoOcr: PhotoOcrEngine
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        modelManager = OfflineModelManager(this)
        appUpdater = AppUpdater(this)
        dualAsr = DualAsrManager(modelManager)
        translator = HyMtTranslatorEngine(this, modelManager)
        tts = OfflineTtsEngine(this, modelManager)
        photoOcr = PhotoOcrEngine(this)

        // Load local offline engines immediately without waiting on network update checks (important in China)
        appScope.launch {
            modelManager.ensureBundledAsrExtracted()
            dualAsr.loadBothIfAvailable()
            if (modelManager.resolveHyMtFile() != null) {
                translator.ensureLoaded()
            }
            tts.warmUpSherpaIfAvailable()
        }
        // Check for app and ABI v9 ASR model updates in parallel in the background
        appScope.launch {
            val offline = settingsRepository.settings.value.offlineOnlyMode
            appUpdater.checkForUpdates(offlineOnly = offline, silent = true)
            modelManager.checkAsrModelUpdates(offlineOnly = offline, silent = true)
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        dualAsr.release()
        translator.shutdown()
        tts.release()
        photoOcr.close()
    }
}
