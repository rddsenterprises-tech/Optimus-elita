package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AssistantPersona
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "assistant_prefs")

data class UserPreferences(
    val activePersona: AssistantPersona = AssistantPersona.ELITA,
    val userName: String = "Friend",
    val autoSpeakReplies: Boolean = true,
    val liveInternetEnabled: Boolean = true,
    val elitaPitch: Float = AssistantPersona.ELITA.defaultPitch,
    val optimusPitch: Float = AssistantPersona.OPTIMUS.defaultPitch,
    val speechRate: Float = 1.0f
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val ACTIVE_PERSONA = stringPreferencesKey("active_persona")
        val USER_NAME = stringPreferencesKey("user_name")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        val LIVE_INTERNET = booleanPreferencesKey("live_internet_enabled")
        val ELITA_PITCH = floatPreferencesKey("elita_pitch")
        val OPTIMUS_PITCH = floatPreferencesKey("optimus_pitch")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val personaName = prefs[Keys.ACTIVE_PERSONA] ?: AssistantPersona.ELITA.name
        val persona = runCatching { AssistantPersona.valueOf(personaName) }
            .getOrDefault(AssistantPersona.ELITA)
        UserPreferences(
            activePersona = persona,
            userName = prefs[Keys.USER_NAME] ?: "Friend",
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            liveInternetEnabled = prefs[Keys.LIVE_INTERNET] ?: true,
            elitaPitch = prefs[Keys.ELITA_PITCH] ?: AssistantPersona.ELITA.defaultPitch,
            optimusPitch = prefs[Keys.OPTIMUS_PITCH] ?: AssistantPersona.OPTIMUS.defaultPitch,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f
        )
    }

    suspend fun setActivePersona(persona: AssistantPersona) {
        context.dataStore.edit { it[Keys.ACTIVE_PERSONA] = persona.name }
    }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { it[Keys.USER_NAME] = name.trim().ifBlank { "Friend" } }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setLiveInternetEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIVE_INTERNET] = enabled }
    }

    suspend fun setElitaPitch(pitch: Float) {
        context.dataStore.edit { it[Keys.ELITA_PITCH] = pitch.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setOptimusPitch(pitch: Float) {
        context.dataStore.edit { it[Keys.OPTIMUS_PITCH] = pitch.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.7f, 1.4f) }
    }
}
