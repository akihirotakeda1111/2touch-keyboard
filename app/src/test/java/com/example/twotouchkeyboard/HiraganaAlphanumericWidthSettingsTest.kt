package com.example.twotouchkeyboard

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HiraganaAlphanumericWidthSettingsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun resetHiraganaPreferences() {
        runBlocking {
            context.settingsDataStore.edit {
                it.remove(SettingsRepository.PREF_HIRAGANA_INPUT_MODE)
                it.remove(SettingsRepository.PREF_HIRAGANA_ALPHANUMERIC_WIDTH)
            }
        }
    }

    @Test
    fun repository_defaultsToFullForMissingAndUnknownWidths() = runBlocking {
        val settings = SettingsRepository(context)
        assertEquals(HiraganaAlphanumericWidth.FULL_WIDTH, settings.hiraganaAlphanumericWidth.first())
        context.settingsDataStore.edit {
            it[SettingsRepository.PREF_HIRAGANA_ALPHANUMERIC_WIDTH] = "UNKNOWN"
        }
        assertEquals(HiraganaAlphanumericWidth.FULL_WIDTH, settings.hiraganaAlphanumericWidth.first())
    }

    @Test
    fun repository_persistsWidthAcrossInputMethodChanges() = runBlocking {
        val settings = SettingsRepository(context)
        for (width in HiraganaAlphanumericWidth.entries) {
            settings.setHiraganaAlphanumericWidth(width)
            settings.setHiraganaInputMode(CharacterInputMethod.TOGGLE)
            val reopened = SettingsRepository(context)
            assertEquals(width, reopened.hiraganaAlphanumericWidth.first())
            reopened.setHiraganaInputMode(CharacterInputMethod.TWOTOUCH)
            assertEquals(width, reopened.hiraganaAlphanumericWidth.first())
        }
    }

    @Test
    fun settingsScreen_keepsSelectedWidthWhenHiraganaToggleHidesOptions() {
        withSettingsUi(SettingsActivity::class.java) {
            awaitRow("拡張キーの英数字", "全角")
            click("拡張キーの英数字")
            click("数字のみ半角（ＡＢＣ123）")
            awaitRow("拡張キーの英数字", "数字のみ半角", "ＡＢＣ123")
            click("ひらがな、ケータイ打ち")
            awaitHidden("拡張キーの英数字")
            click("ひらがな、2タッチ")
            awaitRow("拡張キーの英数字", "数字のみ半角")
            click("拡張キーの英数字")
            click("半角（ABC123）")
            awaitRow("拡張キーの英数字", "半角", "ABC123")
        }
    }
}
