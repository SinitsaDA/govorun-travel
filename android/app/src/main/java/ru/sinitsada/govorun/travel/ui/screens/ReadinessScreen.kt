package ru.sinitsada.govorun.travel.ui.screens

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.sinitsada.govorun.travel.BuildConfig
import ru.sinitsada.govorun.travel.asr.DualAsrState
import ru.sinitsada.govorun.travel.data.AppReleaseInfo
import ru.sinitsada.govorun.travel.data.AppUpdateState
import ru.sinitsada.govorun.travel.data.AsrRemoteUpdate
import ru.sinitsada.govorun.travel.data.OfflineAssetsState
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.MicInputMode
import ru.sinitsada.govorun.travel.model.OfflineAssetSpec
import ru.sinitsada.govorun.travel.model.ThemeMode
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TravelSettings
import ru.sinitsada.govorun.travel.model.TtsBackendMode
import ru.sinitsada.govorun.travel.model.UiLanguage
import ru.sinitsada.govorun.travel.translate.TranslatorState
import ru.sinitsada.govorun.travel.ui.i18n.LocalAppStrings
import ru.sinitsada.govorun.travel.ui.theme.TravelAmber
import ru.sinitsada.govorun.travel.ui.theme.TravelJadeGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadinessScreen(
    assetsState: OfflineAssetsState,
    updateState: AppUpdateState,
    asrState: DualAsrState,
    translatorState: TranslatorState,
    settings: TravelSettings,
    selfTestLog: String?,
    micTestActive: Boolean,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (AppReleaseInfo) -> Unit,
    onUpdateAsrModel: (AsrRemoteUpdate) -> Unit,
    onRetryBlockedAsset: (OfflineAssetSpec) -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadOne: (OfflineAssetSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteAsset: (OfflineAssetSpec) -> Unit,
    onDeleteLegacyModels: () -> Unit,
    onUnloadTranslatorNow: () -> Unit,
    onRunSelfTest: () -> Unit,
    onRunMicTest: () -> Unit,
    onTestVoice: (TravelLanguage) -> Unit,
    onUpdateSettings: ((TravelSettings) -> TravelSettings) -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val isDownloading = assetsState.activeDownloadId != null
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val volumePct = remember(selfTestLog) {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val max = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        (cur * 100) / max
    }
    val freeGb = assetsState.freeStorageBytes / (1024.0 * 1024.0 * 1024.0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // === UI LANGUAGE SELECTOR ===
        item(key = "ui_language", contentType = "settings") {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = s.languageCardTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (lang in UiLanguage.entries) {
                            FilterChip(
                                selected = settings.uiLanguage == lang,
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(uiLanguage = lang, uiLanguageSelected = true)
                                    }
                                },
                                label = { Text(lang.nativeName, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }
                    Text(
                        text = s.languageCardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // === READY BANNER ===
        item(key = "banner", contentType = "banner") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (assetsState.isFullyReadyForChina) {
                        TravelJadeGreen.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (assetsState.isFullyReadyForChina) Icons.Rounded.CheckCircle else Icons.Rounded.AirplanemodeActive,
                            contentDescription = null,
                            tint = if (assetsState.isFullyReadyForChina) TravelJadeGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (assetsState.isFullyReadyForChina) {
                                    s.readyBannerTitle
                                } else {
                                    s.prepareBannerTitle
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${s.appDisplayName} v${BuildConfig.VERSION_NAME} · tinyasr 27a9038 (ABI v9)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = if (assetsState.isFullyReadyForChina) {
                            s.readyBannerDesc
                        } else {
                            s.prepareBannerDesc
                        },
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (isDownloading) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = assetsState.stageMessage ?: s.loadingGeneric,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { assetsState.downloadFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val mbDone = assetsState.downloadedBytes / (1024.0 * 1024.0)
                            val mbTot = assetsState.totalBytes / (1024.0 * 1024.0)
                            Text(
                                text = String.format("%.0f / %.0f %s (%.0f%%)", mbDone, mbTot, s.mbUnit, assetsState.downloadFraction * 100f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            OutlinedButton(onClick = onCancelDownload) {
                                Text(s.cancel)
                            }
                        }
                    } else if (!assetsState.isFullyReadyForChina) {
                        Button(
                            onClick = onDownloadAll,
                            enabled = !settings.offlineOnlyMode,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(s.downloadAllBtn, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            enabled = !updateState.isChecking && !assetsState.isCheckingAsrUpdates && !updateState.isDownloading && !settings.offlineOnlyMode,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (updateState.isChecking || assetsState.isCheckingAsrUpdates) s.checkingUpdates else s.checkUpdatesBtn)
                        }
                        val avail = updateState.availableRelease
                        if (avail != null && !updateState.isDownloading) {
                            Button(onClick = { onInstallUpdate(avail) }, enabled = !settings.offlineOnlyMode) {
                                Text(String.format(s.updateToVersionFmt, avail.version))
                            }
                        }
                    }

                    if (updateState.isDownloading) {
                        if (updateState.downloadFraction < 0f) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(
                                progress = { updateState.downloadFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (updateState.statusMessage != null) {
                        Text(
                            text = updateState.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = TravelJadeGreen
                        )
                    }
                    if (assetsState.asrUpdateBanner != null) {
                        Text(
                            text = assetsState.asrUpdateBanner,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (assetsState.remoteAsrUpdates.isNotEmpty()) TravelAmber else TravelJadeGreen
                        )
                    }
                    if (updateState.error != null) {
                        Text(
                            text = updateState.error,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        if (assetsState.remoteAsrUpdates.isNotEmpty()) {
            item(key = "asr_updates", contentType = "banner") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.asrUpdatesAvailable, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        for (upd in assetsState.remoteAsrUpdates) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val mb = upd.sizeBytes / (1024.0 * 1024.0)
                                Text(
                                    text = String.format("%s (%.1f %s)", upd.id, mb, s.mbUnit),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = { onUpdateAsrModel(upd) },
                                    enabled = !isDownloading && !settings.offlineOnlyMode
                                ) {
                                    Text(s.update)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (assetsState.legacyModelsPresent) {
            item(key = "legacy_cleanup", contentType = "banner") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(s.legacyFoundTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            Text(s.legacyFoundDesc, style = MaterialTheme.typography.bodySmall)
                        }
                        FilledTonalButton(onClick = onDeleteLegacyModels) {
                            Text(s.delete)
                        }
                    }
                }
            }
        }

        if (assetsState.lastError != null) {
            item(key = "err", contentType = "err") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = assetsState.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // === BUILT-IN MODULES ===
        item(key = "builtin_asr", contentType = "module_card") {
            BuiltInModuleCard(
                title = s.builtinAsrTitle,
                subtitle = if (asrState.handsFreeReady) {
                    s.builtinAsrReady
                } else {
                    String.format(
                        s.builtinAsrPartialFmt,
                        if (assetsState.asrRuReady) s.yesWord else s.noWord,
                        if (assetsState.asrZhReady) s.yesWord else s.noWord,
                        if (assetsState.lidReady) s.yesWord else s.noWord
                    )
                },
                ready = assetsState.handsFreeModelsReady
            )
        }

        item(key = "builtin_ocr", contentType = "module_card") {
            BuiltInModuleCard(
                title = s.builtinOcrTitle,
                subtitle = s.builtinOcrDesc,
                ready = true
            )
        }

        // === DOWNLOADABLE MODULES ===
        for (spec in OfflineModelManager.ALL_DOWNLOADABLE) {
            item(key = spec.id, contentType = "download_card") {
                val installed = when (spec.id) {
                    OfflineModelManager.HY_MT_SPEC.id -> assetsState.hyMtReady
                    OfflineModelManager.TTS_ZH_SPEC.id -> assetsState.ttsZhReady
                    OfflineModelManager.TTS_RU_SPEC.id -> assetsState.ttsRuReady
                    else -> false
                }
                val isBlocked = spec.id in assetsState.blockedNativeKeys
                val extraStatus = if (spec.id == OfflineModelManager.HY_MT_SPEC.id) {
                    when (translatorState) {
                        is TranslatorState.Ready -> " · ${s.moduleInMemory}"
                        is TranslatorState.Loading -> " · ${s.moduleLoading}"
                        is TranslatorState.Error -> " · ${s.moduleErrorPrefix}${translatorState.message}"
                        else -> " · ${s.moduleSleeping}"
                    }
                } else if (isBlocked) {
                    " · ${s.moduleBlockedAfterCrash}"
                } else ""

                DownloadableModuleCard(
                    spec = spec,
                    installed = installed,
                    isBlocked = isBlocked,
                    extraStatus = extraStatus,
                    downloadDisabled = isDownloading || settings.offlineOnlyMode,
                    onDownload = { onDownloadOne(spec) },
                    onRetryBlocked = { onRetryBlockedAsset(spec) },
                    onDelete = { onDeleteAsset(spec) }
                )
            }
        }

        // === FLIGHT CHECKLIST ===
        item(key = "selftest", contentType = "selftest") {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(s.checklistTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    ChecklistLine(s.checklistFreeSpace, String.format("%.1f %s", freeGb, s.gbUnit), freeGb >= 2.0)
                    ChecklistLine(s.checklistVolume, "$volumePct%", volumePct >= 30)
                    ChecklistLine(
                        s.checklistHotelSaved,
                        if (settings.customPlaces.isNotEmpty()) String.format(s.checklistYesCountFmt, settings.customPlaces.size) else s.checklistAddInCards,
                        settings.customPlaces.isNotEmpty()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onRunSelfTest,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.fullTestBtn)
                        }
                        OutlinedButton(
                            onClick = onRunMicTest,
                            enabled = !micTestActive
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(if (micTestActive) "3 ${s.secondsShort}…" else s.micTestBtn)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { onTestVoice(TravelLanguage.ZH) }, modifier = Modifier.weight(1f)) {
                            Text(s.voiceZhBtn)
                        }
                        OutlinedButton(onClick = { onTestVoice(TravelLanguage.RU) }, modifier = Modifier.weight(1f)) {
                            Text(s.voiceRuBtn)
                        }
                        OutlinedButton(
                            onClick = onUnloadTranslatorNow,
                            enabled = translatorState is TranslatorState.Ready
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = s.unloadMemoryDesc, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (selfTestLog != null) {
                        Text(
                            text = selfTestLog,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // === QUICK PRESETS ===
        item(key = "presets", contentType = "settings") {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.presetsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = s.presetsDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(onClick = { onUpdateSettings { it.applyFullPreset() } }) {
                            Text(s.presetFull)
                        }
                        OutlinedButton(onClick = { onUpdateSettings { it.applyMinimalPreset() } }) {
                            Text(s.presetMinimal)
                        }
                        OutlinedButton(onClick = { onUpdateSettings { it.applyBatteryPreset() } }) {
                            Text(s.presetBattery)
                        }
                    }
                }
            }
        }

        // === GROUP 1: CONVERSATION & MICROPHONE ===
        item(key = "settings_dialogue", contentType = "settings") {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.settingsGroup1, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Text(s.micModeTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (mode in MicInputMode.entries) {
                            FilterChip(
                                selected = settings.micInputMode == mode,
                                onClick = { onUpdateSettings { it.copy(micInputMode = mode) } },
                                label = { Text(s.micInputModeChip(mode)) }
                            )
                        }
                    }
                    Text(
                        text = s.micInputModeSubtitle(settings.micInputMode),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    SettingToggleRow(
                        title = s.handsFreeToggleTitle,
                        subtitle = s.handsFreeToggleDesc,
                        checked = settings.enableHandsFreeButton,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableHandsFreeButton = v) } }
                    )

                    if (settings.enableHandsFreeButton) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = String.format(s.autoSilenceFmt, settings.autoSilenceMs / 1000.0),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(1200L, 1600L, 2200L, 3000L).forEach { ms ->
                                    FilterChip(
                                        selected = settings.autoSilenceMs == ms,
                                        onClick = { onUpdateSettings { it.copy(autoSilenceMs = ms) } },
                                        label = { Text(String.format("%.1f %s", ms / 1000.0, s.secondsShort)) }
                                    )
                                }
                            }
                        }

                        SettingToggleRow(
                            title = s.autoSpeakHfTitle,
                            subtitle = s.autoSpeakHfDesc,
                            checked = settings.autoSpeakInHandsFree,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoSpeakInHandsFree = v) } }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                    SettingToggleRow(
                        title = s.quickChipsTitle,
                        subtitle = s.quickChipsDesc,
                        checked = settings.enableQuickChips,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableQuickChips = v) } }
                    )
                    SettingToggleRow(
                        title = s.editTranscriptTitle,
                        subtitle = s.editTranscriptDesc,
                        checked = settings.enableEditTranscript,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableEditTranscript = v) } }
                    )
                    SettingToggleRow(
                        title = s.smartGlossaryTitle,
                        subtitle = s.smartGlossaryDesc,
                        checked = settings.enableSmartGlossary,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableSmartGlossary = v) } }
                    )
                    SettingToggleRow(
                        title = s.styleToggleTitle,
                        subtitle = s.styleToggleDesc,
                        checked = settings.showStyleToggleInDialogue,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showStyleToggleInDialogue = v) } }
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (st in TranslationStyle.entries) {
                            FilterChip(
                                selected = settings.translationStyle == st,
                                onClick = { onUpdateSettings { it.copy(translationStyle = st) } },
                                label = { Text(s.translationStyleTitle(st)) }
                            )
                        }
                    }
                    SettingToggleRow(
                        title = s.waveformTitle,
                        subtitle = s.waveformDesc,
                        checked = settings.enableWaveformAnimation,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableWaveformAnimation = v) } }
                    )
                    SettingToggleRow(
                        title = s.hapticTitle,
                        subtitle = s.hapticDesc,
                        checked = settings.enableHapticFeedback,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableHapticFeedback = v) } }
                    )
                }
            }
        }

        // === GROUP 2: FULLSCREEN SIGNBOARD & PHOTO OCR ===
        item(key = "settings_display", contentType = "settings") {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.settingsGroup2, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    SettingToggleRow(
                        title = s.brightnessTitle,
                        subtitle = s.brightnessDesc,
                        checked = settings.autoMaxBrightnessOnSignboard,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoMaxBrightnessOnSignboard = v) } }
                    )
                    SettingToggleRow(
                        title = s.keepScreenOnTitle,
                        subtitle = s.keepScreenOnDesc,
                        checked = settings.keepScreenOnSignboard,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(keepScreenOnSignboard = v) } }
                    )
                    SettingToggleRow(
                        title = s.autoSpeakSignboardTitle,
                        subtitle = s.autoSpeakSignboardDesc,
                        checked = settings.autoSpeakOnSignboard,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoSpeakOnSignboard = v) } }
                    )
                    SettingToggleRow(
                        title = s.quickRepliesTitle,
                        subtitle = s.quickRepliesDesc,
                        checked = settings.showQuickRepliesOnSignboard,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showQuickRepliesOnSignboard = v) } }
                    )
                    SettingToggleRow(
                        title = s.volumeWarningTitle,
                        subtitle = s.volumeWarningDesc,
                        checked = settings.showVolumeWarning,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showVolumeWarning = v) } }
                    )
                    SettingToggleRow(
                        title = s.attachFoodPrefsTitle,
                        subtitle = s.attachFoodPrefsDesc,
                        checked = settings.attachFoodPrefsToSignboard,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(attachFoodPrefsToSignboard = v) } }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                    SettingToggleRow(
                        title = s.menuOverlayTitle,
                        subtitle = s.menuOverlayDesc,
                        checked = settings.enableInteractiveMenuOverlay,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableInteractiveMenuOverlay = v) } }
                    )
                    SettingToggleRow(
                        title = s.priceConversionTitle,
                        subtitle = s.priceConversionDesc,
                        checked = settings.enableAutoPriceConversion,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(enableAutoPriceConversion = v) } }
                    )
                }
            }
        }

        // === GROUP 3: AUDIO, THEME, BATTERY & OFFLINE ===
        item(key = "settings_core", contentType = "settings") {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.settingsGroup3, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Text(s.themeTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (tm in ThemeMode.entries) {
                            FilterChip(
                                selected = settings.themeMode == tm,
                                onClick = { onUpdateSettings { it.copy(themeMode = tm) } },
                                label = { Text(s.themeModeTitle(tm)) }
                            )
                        }
                    }

                    SettingToggleRow(
                        title = s.offlineOnlyTitle,
                        subtitle = s.offlineOnlyDesc,
                        checked = settings.offlineOnlyMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(offlineOnlyMode = v) } }
                    )
                    SettingToggleRow(
                        title = s.speakZhForRuTitle,
                        subtitle = s.speakZhForRuDesc,
                        checked = settings.speakChineseForRussian,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(speakChineseForRussian = v) } }
                    )
                    SettingToggleRow(
                        title = s.speakRuForZhTitle,
                        subtitle = s.speakRuForZhDesc,
                        checked = settings.speakRussianForChinese,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(speakRussianForChinese = v) } }
                    )
                    SettingToggleRow(
                        title = s.showPinyinTitle,
                        subtitle = s.showPinyinDesc,
                        checked = settings.showPinyin,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showPinyin = v) } }
                    )

                    Column {
                        Text(
                            text = String.format(s.speechRateFmt, settings.speechRate),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Slider(
                            value = settings.speechRate,
                            onValueChange = { r -> onUpdateSettings { it.copy(speechRate = r) } },
                            valueRange = 0.70f..1.25f
                        )
                    }

                    Column {
                        Text(
                            text = String.format(s.exchangeRateFmt, settings.yuanToRubleRate),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Slider(
                            value = settings.yuanToRubleRate,
                            onValueChange = { rate -> onUpdateSettings { it.copy(yuanToRubleRate = rate) } },
                            valueRange = 8.0f..20.0f
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = s.autoUnloadTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                0 to s.never,
                                5 to "5 ${s.minutesShort}",
                                15 to "15 ${s.minutesShort}",
                                30 to "30 ${s.minutesShort}"
                            ).forEach { (min, label) ->
                                FilterChip(
                                    selected = settings.autoUnloadMinutes == min,
                                    onClick = { onUpdateSettings { it.copy(autoUnloadMinutes = min) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.ttsEngineTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        for (mode in TtsBackendMode.entries) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = s.ttsModeTitle(mode),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = settings.ttsMode == mode,
                                    onCheckedChange = { on -> if (on) onUpdateSettings { it.copy(ttsMode = mode) } }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistLine(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(
            text = "${if (ok) "✓" else "⚠"} $value",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) TravelJadeGreen else TravelAmber
        )
    }
}

@Composable
private fun BuiltInModuleCard(
    title: String,
    subtitle: String,
    ready: Boolean
) {
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (ready) TravelJadeGreen else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DownloadableModuleCard(
    spec: OfflineAssetSpec,
    installed: Boolean,
    isBlocked: Boolean,
    extraStatus: String,
    downloadDisabled: Boolean,
    onDownload: () -> Unit,
    onRetryBlocked: () -> Unit,
    onDelete: () -> Unit
) {
    val s = LocalAppStrings.current
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (installed && !isBlocked) Icons.Rounded.CheckCircle else if (isBlocked) Icons.Rounded.ErrorOutline else Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = if (installed && !isBlocked) TravelJadeGreen else if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.assetTitle(spec), fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${s.humanSize(spec)}${if (installed) " · ${s.moduleInstalled}" else " · ${s.moduleNotDownloaded}"}$extraStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBlocked) MaterialTheme.colorScheme.error else if (installed) TravelJadeGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (installed) {
                    if (isBlocked) {
                        FilledTonalButton(onClick = onRetryBlocked) {
                            Text(s.retry)
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = s.delete)
                    }
                } else {
                    FilledTonalButton(onClick = onDownload, enabled = !downloadDisabled) {
                        Text(s.download)
                    }
                }
            }
            Text(
                text = s.assetSubtitle(spec),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
