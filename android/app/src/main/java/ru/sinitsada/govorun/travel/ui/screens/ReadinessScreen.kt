package ru.sinitsada.govorun.travel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.sinitsada.govorun.travel.asr.DualAsrState
import ru.sinitsada.govorun.travel.data.OfflineAssetsState
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.OfflineAssetSpec
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TravelSettings
import ru.sinitsada.govorun.travel.model.TtsBackendMode
import ru.sinitsada.govorun.travel.translate.TranslatorState
import ru.sinitsada.govorun.travel.ui.theme.TravelJadeGreen

@Composable
fun ReadinessScreen(
    assetsState: OfflineAssetsState,
    asrState: DualAsrState,
    translatorState: TranslatorState,
    settings: TravelSettings,
    selfTestLog: String?,
    onDownloadAll: () -> Unit,
    onDownloadOne: (OfflineAssetSpec) -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteAsset: (OfflineAssetSpec) -> Unit,
    onRunSelfTest: () -> Unit,
    onTestVoice: (TravelLanguage) -> Unit,
    onUpdateSettings: ((TravelSettings) -> TravelSettings) -> Unit
) {
    val isDownloading = assetsState.activeDownloadId != null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "banner", contentType = "banner") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (assetsState.isFullyReadyForChina) {
                        TravelJadeGreen.copy(alpha = 0.16f)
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
                        Text(
                            text = if (assetsState.isFullyReadyForChina) {
                                "Готово к вылету в Санью (100% офлайн)"
                            } else {
                                "Подготовка к Китаю перед вылетом"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (assetsState.isFullyReadyForChina) {
                            "Все нейросети речи, перевода, озвучки и чтения меню находятся внутри телефона. Можно смело включать «Полностью офлайн» и лететь!"
                        } else {
                            "Скачайте дома по Wi-Fi нейросеть-переводчик (1,13 ГБ) и голоса озвучки (~128 МБ), чтобы в Китае всё работало без интернета и VPN."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (isDownloading) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = assetsState.stageMessage ?: "Загрузка…",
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
                                text = String.format("%.0f / %.0f МБ (%.0f%%)", mbDone, mbTot, assetsState.downloadFraction * 100f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            OutlinedButton(onClick = onCancelDownload) {
                                Text("Отменить")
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
                            Text("Скачать всё для поездки (~1,26 ГБ)", fontWeight = FontWeight.Bold)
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
                title = "Распознавание речи RU + ZH (tinyasr)",
                subtitle = if (asrState.bothReady) {
                    "Обе модели (en-ru-uk + zh) загружены в память одновременно — переключение 0 мс."
                } else {
                    "Вшито в приложение (~72 МБ). Статус: RU=${if (assetsState.asrRuReady) "OK" else "нет"}, ZH=${if (assetsState.asrZhReady) "OK" else "нет"}."
                },
                ready = assetsState.asrBothReady
            )
        }

        item(key = "builtin_ocr", contentType = "module_card") {
            BuiltInModuleCard(
                title = "Чтение иероглифов с фото (OCR)",
                subtitle = "Встроено в приложение (~4 МБ), работает без Google Play Services и без интернета.",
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
                val extraStatus = if (spec.id == OfflineModelManager.HY_MT_SPEC.id) {
                    when (translatorState) {
                        is TranslatorState.Ready -> " · В памяти и готов"
                        is TranslatorState.Loading -> " · Загрузка…"
                        is TranslatorState.Error -> " · Ошибка: ${translatorState.message}"
                        else -> ""
                    }
                } else ""

                DownloadableModuleCard(
                    spec = spec,
                    installed = installed,
                    extraStatus = extraStatus,
                    downloadDisabled = isDownloading || settings.offlineOnlyMode,
                    onDownload = { onDownloadOne(spec) },
                    onDelete = { onDeleteAsset(spec) }
                )
            }
        }

        // === SELF-TEST SECTION ===
        item(key = "selftest", contentType = "selftest") {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Проверка перед вылетом", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                            Text("Тест перевода")
                        }
                        OutlinedButton(onClick = { onTestVoice(TravelLanguage.ZH) }) {
                            Text("Голос ZH")
                        }
                        OutlinedButton(onClick = { onTestVoice(TravelLanguage.RU) }) {
                            Text("Голос RU")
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

        // === TRAVEL SETTINGS ===
        item(key = "settings", contentType = "settings") {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Настройки поездки", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    SettingToggleRow(
                        title = "Режим «Полностью офлайн»",
                        subtitle = "Запрещает любые сетевые запросы (включите перед вылетом)",
                        checked = settings.offlineOnlyMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(offlineOnlyMode = v) } }
                    )

                    SettingToggleRow(
                        title = "Автоозвучка китайского перевода",
                        subtitle = "Когда говорите вы — телефон сразу громко произносит по-китайски",
                        checked = settings.speakChineseForRussian,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(speakChineseForRussian = v) } }
                    )

                    SettingToggleRow(
                        title = "Автоозвучка русского ответа",
                        subtitle = "Озвучивать вслух перевод слов китайского собеседника",
                        checked = settings.speakRussianForChinese,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(speakRussianForChinese = v) } }
                    )

                    SettingToggleRow(
                        title = "Показывать пиньинь (транскрипцию)",
                        subtitle = "Подсказывает чтение иероглифов латиницей (0 МБ, системный ICU)",
                        checked = settings.showPinyin,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showPinyin = v) } }
                    )

                    Column {
                        Text(
                            text = "Скорость озвучки: ${String.format("%.2f×", settings.speechRate)}",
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
                            text = "Курс для калькулятора торга: ${String.format("%.1f", settings.yuanToRubleRate)} ₽ за 1 ¥",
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
                        Text("Движок озвучки", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        for (mode in TtsBackendMode.entries) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = mode.title,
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
    extraStatus: String,
    downloadDisabled: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (installed) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = if (installed) TravelJadeGreen else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(spec.title, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${spec.humanSize}${if (installed) " · Установлено" else " · Не скачано"}$extraStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (installed) TravelJadeGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (installed) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить модель")
                    }
                } else {
                    FilledTonalButton(onClick = onDownload, enabled = !downloadDisabled) {
                        Text("Скачать")
                    }
                }
            }
            Text(
                text = spec.subtitle,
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
