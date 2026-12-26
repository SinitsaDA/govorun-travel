package ru.sinitsada.govorun.travel.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.sinitsada.govorun.travel.model.DialogueMessage
import ru.sinitsada.govorun.travel.model.PhraseCard
import ru.sinitsada.govorun.travel.model.PhraseCategory
import ru.sinitsada.govorun.travel.model.TravelSettings
import ru.sinitsada.govorun.travel.util.PinyinHelper
import java.io.File

class SettingsRepository(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val settingsFile = File(context.filesDir, "travel_settings.json")
    private val dialogueFile = File(context.filesDir, "travel_dialogue.json")
    private val maxMessages = 150

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<TravelSettings> = _settings.asStateFlow()

    private val _dialogue = MutableStateFlow(loadDialogue())
    val dialogue: StateFlow<List<DialogueMessage>> = _dialogue.asStateFlow()

    fun updateSettings(transform: (TravelSettings) -> TravelSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        writeAtomic(settingsFile, json.encodeToString(updated))
    }

    fun addCustomPlace(ruTitle: String, zhAddress: String, note: String = "") {
        val title = ruTitle.trim()
        val addr = zhAddress.trim()
        if (title.isEmpty() || addr.isEmpty()) return
        val card = PhraseCard(
            category = PhraseCategory.MY_PLACES,
            ru = title,
            zh = addr,
            pinyin = PinyinHelper.toPinyin(addr),
            note = note.trim(),
            isCustom = true
        )
        updateSettings { s -> s.copy(customPlaces = listOf(card) + s.customPlaces) }
    }

    fun deleteCustomPlace(id: String) {
        updateSettings { s -> s.copy(customPlaces = s.customPlaces.filterNot { it.id == id }) }
    }

    fun toggleFoodPreference(prefId: String) {
        updateSettings { s ->
            val next = if (prefId in s.activeFoodPrefIds) {
                s.activeFoodPrefIds - prefId
            } else {
                s.activeFoodPrefIds + prefId
            }
            s.copy(activeFoodPrefIds = next)
        }
    }

    fun addDialogueMessage(msg: DialogueMessage) {
        val next = (_dialogue.value + msg).takeLast(maxMessages)
        _dialogue.value = next
        writeAtomic(dialogueFile, json.encodeToString(next))
    }

    fun replaceDialogueMessage(msg: DialogueMessage) {
        val next = _dialogue.value.map { if (it.id == msg.id) msg else it }
        _dialogue.value = next
        writeAtomic(dialogueFile, json.encodeToString(next))
    }

    fun deleteDialogueMessage(id: String) {
        val next = _dialogue.value.filterNot { it.id == id }
        _dialogue.value = next
        writeAtomic(dialogueFile, json.encodeToString(next))
    }

    fun clearDialogue() {
        _dialogue.value = emptyList()
        writeAtomic(dialogueFile, json.encodeToString(emptyList<DialogueMessage>()))
    }

    private fun loadSettings(): TravelSettings {
        if (!settingsFile.exists()) return TravelSettings()
        return runCatching {
            json.decodeFromString<TravelSettings>(settingsFile.readText())
        }.getOrDefault(TravelSettings())
    }

    private fun loadDialogue(): List<DialogueMessage> {
        if (!dialogueFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DialogueMessage>>(dialogueFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun writeAtomic(target: File, content: String) {
        runCatching {
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(content)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
