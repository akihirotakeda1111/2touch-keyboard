package com.example.twotouchkeyboard

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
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
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(RobolectricTestRunner::class)
class SettingsUiTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun resetDelays() {
        runBlocking {
            context.settingsDataStore.edit {
                it.remove(SettingsRepository.PREF_CHARACTER_TYPE_DELAY_MS)
                it.remove(SettingsRepository.PREF_REPEAT_START_DELAY_MS)
            }
        }
    }

    @Test
    fun longPressSettings_defaultTo400AndPersistIndependently() = runBlocking {
        val settings = SettingsRepository(context)
        assertEquals(LongPressSettings(), settings.longPressSettings.first())
        assertEquals(listOf(200, 300, 400, 500, 600, 800, 0), LongPressDelay.entries.map { it.ms })
        for (delay in LongPressDelay.entries) {
            settings.setCharacterTypeDelay(delay)
            val reopened = SettingsRepository(context)
            assertEquals(delay, reopened.longPressSettings.first().characterType)
        }
        settings.setRepeatStartDelay(LongPressDelay.MS_600)
        assertEquals(LongPressSettings(LongPressDelay.DISABLED, LongPressDelay.MS_600), settings.longPressSettings.first())
        context.settingsDataStore.edit {
            it[SettingsRepository.PREF_CHARACTER_TYPE_DELAY_MS] = -1
            it[SettingsRepository.PREF_REPEAT_START_DELAY_MS] = 499
        }
        assertEquals(LongPressSettings(), settings.longPressSettings.first())
    }

    @Test
    fun longPressMenu_updatesBothGuidesAndKeepsAutoCommitIndependent() {
        val settings = SettingsRepository(context)
        val before = runBlocking { settings.toggleAutoCommitTimeoutMs.first() }
        withSettingsUi(SettingsActivity::class.java) {
            awaitRow("文字種変換", "400 ms")
            awaitRow("連続操作の開始", "400 ms")
            click("文字種変換")
            click("300 ms")
            awaitRow("文字種変換", "300 ms")
            awaitRow("連続操作の開始", "400 ms")
            click("連続操作の開始")
            click("無効")
            awaitRow("連続操作の開始", "無効")
        }
        assertEquals(before, runBlocking { settings.toggleAutoCommitTimeoutMs.first() })
        withSettingsUi(InputTryActivity::class.java) {
            awaitRow("300 ms")
            awaitRow("無効")
            awaitRow("左右移動・削除は1回ずつ動作します")
        }
    }

    @Test
    fun trial_showsOneEditorAndRetainsSeparateTextForAllSevenProfiles() {
        withSettingsUi(InputTryActivity::class.java) {
            val scenarios = listOf(
                "通常テキスト" to "ひらがなで開始  ·  変換あり  ·  モード切替可",
                "パスワード" to "英字で開始  ·  変換なし  ·  モード切替可",
                "数字パスワード（PIN）" to "数字で開始  ·  変換なし  ·  モード切替可",
                "数値" to "数字で開始  ·  変換あり  ·  モード切替可",
                "電話番号" to "数字で開始  ·  変換あり  ·  モード切替可",
                "メールアドレス" to "英字で開始  ·  変換あり  ·  モード切替可",
                "URL" to "英字で開始  ·  変換あり  ·  モード切替可",
            )
            for ((index, pair) in scenarios.withIndex()) {
                if (index > 0) {
                    click(scenarios[index - 1].first)
                    click(pair.first)
                }
                awaitRow(pair.second)
                assertEquals(index == 1 || index == 2, SemanticsProperties.Password in editor().config)
                if (index == 1 || index == 2) {
                    awaitRow("対象外")
                    assertTrue(editor().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("1234")))
                    awaitRow("この欄をクリア")
                } else if (index > 0) {
                    awaitText("")
                }
                if (index == 0) setText("あいう")
            }
            setText("https://example.com")
            click("URL")
            click("通常テキスト")
            awaitText("あいう")
            click("この欄をクリア")
            awaitText("")
            click("通常テキスト")
            click("URL")
            awaitText("https://example.com")
        }
    }
}

internal fun <T : Activity> withSettingsUi(type: Class<T>, test: SettingsUi.() -> Unit) {
    // Popup の位置監視は毎フレーム続くため、idleFor で進めた分だけ描画する。
    val paused = ShadowChoreographer.isPaused()
    ShadowChoreographer.setPaused(true)
    val saved = Bundle().apply { putBoolean("update_prompt_dismissed", true) }
    val controller = Robolectric.buildActivity(type).create(saved).start().resume().visible()
    try {
        advanceFrames()
        SettingsUi(controller.get()).test()
    } finally {
        controller.pause().stop().destroy()
        advanceFrames()
        ShadowChoreographer.setPaused(paused)
    }
}

private fun advanceFrames() {
    // 一度の時刻更新では VSync は1回だけ。メニューが閉じるまで各フレームを進める。
    repeat(16) { shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }
}

internal class SettingsUi(val activity: Activity) {
    private val main = shadowOf(Looper.getMainLooper())

    // DropdownMenu は Activity 本体とは別のウィンドウに表示される。
    private fun nodes(): List<SemanticsNode> {
        val windows = (shadowOf(activity.windowManager) as ShadowWindowManagerImpl).views
        return (windows.asReversed() + activity.window.decorView).distinct()
            .flatMap { it.allViews.filterIsInstance<ViewRootForTest>().toList() }
            .flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }
    }

    private fun SemanticsNode.labels() =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun await(label: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4)
        while (System.nanoTime() < deadline) {
            main.idleFor(32, TimeUnit.MILLISECONDS)
            if (condition()) return
            Thread.sleep(10)
        }
        error("画面が更新されませんでした: $label / ${nodes().flatMap { it.labels() }}")
    }

    fun awaitRow(vararg labels: String) {
        await(labels.joinToString()) { nodes().any { it.labels().containsAll(labels.toList()) } }
    }

    fun awaitHidden(label: String) {
        await(label) { nodes().none { label in it.labels() } }
    }

    fun click(label: String) {
        await(label) {
            val target = nodes().firstOrNull { label in it.labels() && SemanticsActions.OnClick in it.config }
            target?.config?.getOrNull(SemanticsActions.OnClick)?.action?.invoke() == true
        }
        advanceFrames()
    }

    fun editor() = nodes().single { SemanticsActions.SetText in it.config }

    fun setText(text: String) {
        assertTrue(editor().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text)))
        awaitText(text)
    }

    fun awaitText(text: String) {
        await(text) { editor().config[SemanticsProperties.EditableText].text == text }
    }
}
