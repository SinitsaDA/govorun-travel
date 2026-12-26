package ru.sinitsada.govorun.travel.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.sinitsada.govorun.travel.data.SanyaPhrasebook
import ru.sinitsada.govorun.travel.model.FoodPreference
import ru.sinitsada.govorun.travel.model.PhraseCard
import ru.sinitsada.govorun.travel.model.PhraseCategory
import ru.sinitsada.govorun.travel.model.TravelSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhrasebookScreen(
    settings: TravelSettings,
    onSpeakChinese: (String) -> Unit,
    onShowFullscreen: (PhraseCard) -> Unit,
    onAddCustomPlace: (ruTitle: String, zhAddress: String, note: String) -> Unit,
    onDeleteCustomPlace: (String) -> Unit,
    onToggleFoodPref: (String) -> Unit,
    onOpenCalculator: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf(PhraseCategory.FOOD_MENU) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddPlaceDialog by remember { mutableStateOf(false) }

    val allCards = remember(settings.customPlaces) {
        settings.customPlaces + SanyaPhrasebook.defaultCards
    }

    val filteredCards = remember(allCards, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            allCards.filter {
                it.ru.lowercase().contains(q) ||
                    it.zh.contains(q) ||
                    it.pinyin.lowercase().contains(q) ||
                    it.note.lowercase().contains(q)
            }
        } else {
            allCards.filter { it.category == selectedCategory }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Карточки для Саньи",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = onOpenCalculator,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("¥ ↔ ₽")
                }
                FilledTonalButton(
                    onClick = { showAddPlaceDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Отель")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Поиск: острое, такси, счёт, аптека…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = PhraseCategory.entries,
                key = { it.name },
                contentType = { "cat_chip" }
            ) { cat ->
                FilterChip(
                    selected = searchQuery.isBlank() && selectedCategory == cat,
                    onClick = {
                        searchQuery = ""
                        selectedCategory = cat
                    },
                    label = { Text(cat.shortTitle) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (selectedCategory == PhraseCategory.FOOD_MENU && searchQuery.isBlank()) {
                item(key = "food_prefs", contentType = "food_prefs") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Restaurant,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Мои предпочтения и аллергии",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Отметьте — автоматически добавятся красной строкой на крупную карточку официанту.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (pref in FoodPreference.entries) {
                                    FilterChip(
                                        selected = pref.id in settings.activeFoodPrefIds,
                                        onClick = { onToggleFoodPref(pref.id) },
                                        label = { Text(pref.ruLabel) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(
                items = filteredCards,
                key = { it.id },
                contentType = { if (it.isCustom) "custom_card" else "phrase_card" }
            ) { card ->
                PhraseItemCard(
                    card = card,
                    showPinyin = settings.showPinyin,
                    onSpeak = { onSpeakChinese(card.zh) },
                    onFullscreen = { onShowFullscreen(card) },
                    onDelete = if (card.isCustom) {
                        { onDeleteCustomPlace(card.id) }
                    } else null
                )
            }
        }
    }

    if (showAddPlaceDialog) {
        AddCustomPlaceDialog(
            onConfirm = { ru, zh, note ->
                onAddCustomPlace(ru, zh, note)
                selectedCategory = PhraseCategory.MY_PLACES
                showAddPlaceDialog = false
            },
            onDismiss = { showAddPlaceDialog = false }
        )
    }
}

@Composable
private fun PhraseItemCard(
    card: PhraseCard,
    showPinyin: Boolean,
    onSpeak: () -> Unit,
    onFullscreen: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        onClick = onFullscreen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (card.isCustom) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = card.ru,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = card.zh,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary
            )
            if (showPinyin && card.pinyin.isNotBlank()) {
                Text(
                    text = card.pinyin,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (card.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = card.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить")
                    }
                }
                TextButton(onClick = onSpeak) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Озвучить")
                }
                TextButton(onClick = onFullscreen) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Показать крупно")
                }
            }
        }
    }
}

@Composable
private fun AddCustomPlaceDialog(
    onConfirm: (ruTitle: String, zhAddress: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var ruTitle by remember { mutableStateOf("Наш отель в Санье") }
    var zhAddress by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить свой отель / адрес") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Скопируйте название и адрес отеля иероглифами из брони до вылета — карточка всегда будет под рукой для таксиста и подсказывается движку речи.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = ruTitle,
                    onValueChange = { ruTitle = it },
                    label = { Text("Название (по-русски)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = zhAddress,
                    onValueChange = { zhAddress = it },
                    label = { Text("Адрес иероглифами (中文)") },
                    placeholder = { Text("例如：请带我去三亚亚龙湾...") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Заметка (телефон отеля, корпус)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(ruTitle, zhAddress, note) },
                enabled = ruTitle.isNotBlank() && zhAddress.isNotBlank()
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
