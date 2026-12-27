package com.example.twotouchkeyboard

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyboard_settings",
)

enum class LongPressDelay(val ms: Int) {
    MS_200(200),
    MS_300(300),
    DEFAULT(400),
    MS_500(500),
    MS_600(600),
    MS_800(800),
    DISABLED(0),
    ;

    companion object {
        fun fromMillis(value: Int?): LongPressDelay = entries.firstOrNull { it.ms == value } ?: DEFAULT
    }
}

data class LongPressSettings(
    val characterType: LongPressDelay = LongPressDelay.DEFAULT,
    val repeatStart: LongPressDelay = LongPressDelay.DEFAULT,
)

class SettingsRepository(
    private val context: Context,
) {
    val hiraganaInputMode: Flow<CharacterInputMethod> =
        context.settingsDataStore.data.map { preferences ->
            preferences[PREF_HIRAGANA_INPUT_MODE]?.toCharacterInputMethod()
                ?: CharacterInputMethod.TWOTOUCH
        }

    val hiraganaAlphanumericWidth: Flow<HiraganaAlphanumericWidth> =
        context.settingsDataStore.data.map { preferences ->
            val name = preferences[PREF_HIRAGANA_ALPHANUMERIC_WIDTH]
            HiraganaAlphanumericWidth.entries.firstOrNull { it.name == name }
                ?: HiraganaAlphanumericWidth.FULL_WIDTH
        }

    val alphabetInputMode: Flow<CharacterInputMethod> =
        context.settingsDataStore.data.map { preferences ->
            preferences[PREF_ALPHABET_INPUT_MODE]?.toCharacterInputMethod()
                ?: CharacterInputMethod.TOGGLE
        }

    val toggleAutoCommitTimeoutMs: Flow<Int> =
        context.settingsDataStore.data.map { preferences ->
            preferences[PREF_TOGGLE_AUTO_COMMIT_TIMEOUT_MS]
                ?: DEFAULT_TOGGLE_AUTO_COMMIT_TIMEOUT_MS
        }

    val candidateUsageLearningEnabled: Flow<Boolean> =
        context.settingsDataStore.data.map { preferences ->
            preferences[PREF_CANDIDATE_USAGE_LEARNING_ENABLED]
                ?: DEFAULT_CANDIDATE_USAGE_LEARNING_ENABLED
        }

    val longPressSettings: Flow<LongPressSettings> =
        context.settingsDataStore.data.map { preferences ->
            LongPressSettings(
                characterType = LongPressDelay.fromMillis(preferences[PREF_CHARACTER_TYPE_DELAY_MS]),
                repeatStart = LongPressDelay.fromMillis(preferences[PREF_REPEAT_START_DELAY_MS]),
            )
        }

    suspend fun setCharacterTypeDelay(delay: LongPressDelay) {
        context.settingsDataStore.edit { it[PREF_CHARACTER_TYPE_DELAY_MS] = delay.ms }
    }

    suspend fun setRepeatStartDelay(delay: LongPressDelay) {
        context.settingsDataStore.edit { it[PREF_REPEAT_START_DELAY_MS] = delay.ms }
    }

    suspend fun setHiraganaInputMode(method: CharacterInputMethod) {
        context.settingsDataStore.edit { preferences ->
            preferences[PREF_HIRAGANA_INPUT_MODE] = method.name
        }
    }

    suspend fun setHiraganaAlphanumericWidth(width: HiraganaAlphanumericWidth) {
        context.settingsDataStore.edit { preferences ->
            preferences[PREF_HIRAGANA_ALPHANUMERIC_WIDTH] = width.name
        }
    }

    suspend fun setAlphabetInputMode(method: CharacterInputMethod) {
        context.settingsDataStore.edit { preferences ->
            preferences[PREF_ALPHABET_INPUT_MODE] = method.name
        }
    }

    suspend fun setToggleAutoCommitTimeoutMs(timeoutMs: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[PREF_TOGGLE_AUTO_COMMIT_TIMEOUT_MS] = timeoutMs.coerceAtLeast(0)
        }
    }

    suspend fun setCandidateUsageLearningEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[PREF_CANDIDATE_USAGE_LEARNING_ENABLED] = enabled
        }
    }

    companion object {
        val PREF_HIRAGANA_INPUT_MODE = stringPreferencesKey("pref_hiragana_input_mode")
        val PREF_HIRAGANA_ALPHANUMERIC_WIDTH = stringPreferencesKey("pref_hiragana_alphanumeric_width")
        val PREF_ALPHABET_INPUT_MODE = stringPreferencesKey("pref_alphabet_input_mode")
        val PREF_TOGGLE_AUTO_COMMIT_TIMEOUT_MS =
            intPreferencesKey("pref_toggle_auto_commit_timeout_ms")
        val PREF_CANDIDATE_USAGE_LEARNING_ENABLED =
            booleanPreferencesKey("pref_candidate_usage_learning_enabled")
        val PREF_CHARACTER_TYPE_DELAY_MS = intPreferencesKey("pref_character_type_delay_ms")
        val PREF_REPEAT_START_DELAY_MS = intPreferencesKey("pref_repeat_start_delay_ms")

        const val DEFAULT_TOGGLE_AUTO_COMMIT_TIMEOUT_MS = 300
        const val DEFAULT_CANDIDATE_USAGE_LEARNING_ENABLED = true

        private fun String.toCharacterInputMethod(): CharacterInputMethod {
            return runCatching { CharacterInputMethod.valueOf(this) }
                .getOrDefault(CharacterInputMethod.TWOTOUCH)
        }
    }
}
