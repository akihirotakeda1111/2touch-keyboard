package com.example.twotouchkeyboard

import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.allViews
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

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
        val savedState = Bundle().apply { putBoolean("update_prompt_dismissed", true) }
        val controller = Robolectric.buildActivity(SettingsActivity::class.java)
            .create(savedState).start().resume().visible()
        try {
            val main = shadowOf(Looper.getMainLooper())
            main.idleFor(100, TimeUnit.MILLISECONDS)
            val root = controller.get().window.decorView.allViews.filterIsInstance<ViewRootForTest>().first()
            fun option(label: String) = root.semanticsOwner.getAllSemanticsNodes(true).firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
            }
            fun select(label: String) {
                val click = option(label)?.config?.getOrNull(SemanticsActions.OnClick)
                assertTrue(label, click?.action?.invoke() == true)
            }
            fun awaitSelection(label: String, visible: Boolean = true) {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (System.nanoTime() < deadline) {
                    val node = option(label)
                    if (visible && node?.config?.getOrNull(SemanticsProperties.Selected) == true) return
                    if (!visible && node == null) return
                    Thread.sleep(10)
                    main.idleFor(32, TimeUnit.MILLISECONDS)
                }
                error("Selection did not update for $label (visible=$visible)")
            }

            awaitSelection("全角（ＡＢＣ１２３）")
            select("数字のみ半角（ＡＢＣ123）")
            awaitSelection("数字のみ半角（ＡＢＣ123）")
            select("ケータイ打ち（トグル）")
            awaitSelection("数字のみ半角（ＡＢＣ123）", visible = false)
            select("2タッチ入力")
            awaitSelection("数字のみ半角（ＡＢＣ123）")
            select("半角（ABC123）")
            awaitSelection("半角（ABC123）")
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
