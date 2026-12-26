package com.example.twotouchkeyboard

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.twotouchkeyboard.test.OtherAppActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 2Touch Keyboard を選択した、Mozc を使える縦画面の端末で実行する。 */
@RunWith(AndroidJUnit4::class)
class CompletionInputTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext
    private val settings = SettingsRepository(context)
    private val bubble = By.res(context.packageName, "completion_text")

    @Test
    fun completionOnlyInterceptsItsOwnBoundsAndCommitsTheEntirePhrase() {
        withInputMethod(CharacterInputMethod.TWOTOUCH) {
            val initial = key(1).visibleBounds
            type("8395") // よろ
            assertTrue(device.wait(Until.gone(bubble), 3000))
            type("3223") // しく
            val bounds = completion().visibleBounds
            assertEquals(initial, key(1).visibleBounds)
            val y = bounds.centerY()
            device.click(bounds.left / 2, y)
            assertTrue(device.wait(Until.hasObject(By.text("タップ 1")), 3000))
            device.click((bounds.right + device.displayWidth) / 2, y)
            assertTrue(device.wait(Until.hasObject(By.text("タップ 2")), 3000))
            completion().click()
            assertCommitted()
            device.click(bounds.centerX(), y)
            assertTrue(device.wait(Until.hasObject(By.text("タップ 3")), 3000))
        }
    }

    @Test
    fun pendingToggleCharacterIsNotRepeatedAfterCompletion() {
        withInputMethod(CharacterInputMethod.TOGGLE) {
            type("8889999933222") // よろしく
            completion().click()
            assertCommitted()
            key(1).click()
            assertTrue(device.wait(Until.hasObject(By.desc("別アプリ入力").text("よろしくお願いしますあ")), 3000))
        }
    }

    private fun key(number: Int) =
        requireNotNull(device.wait(Until.findObject(By.res(context.packageName, "key_$number")), 5000))

    private fun type(keys: String) = keys.forEach { key(it.digitToInt()).click() }

    private fun completion() = requireNotNull(
        device.wait(Until.findObject(By.res(context.packageName, "completion_text").text("よろしくお願いします")), 5000),
    )

    private fun assertCommitted() {
        assertTrue(device.wait(Until.gone(bubble), 3000))
        assertTrue(device.wait(Until.hasObject(By.desc("別アプリ入力").text("よろしくお願いします")), 3000))
    }

    private fun withInputMethod(method: CharacterInputMethod, test: () -> Unit) = runBlocking {
        assumeTrue(context.applicationInfo.nativeLibraryDir.endsWith("/arm64"))
        assumeTrue(device.displayHeight > device.displayWidth)
        assumeTrue(device.executeShellCommand("settings get secure default_input_method").contains("TwoTouchKeyboardService"))
        val previous = settings.hiraganaInputMode.first()
        val timeout = settings.toggleAutoCommitTimeoutMs.first()
        val learning = settings.candidateUsageLearningEnabled.first()
        try {
            settings.setCandidateUsageLearningEnabled(false)
            settings.setHiraganaInputMode(method)
            settings.setToggleAutoCommitTimeoutMs(0)
            instrumentation.context.startActivity(
                Intent(instrumentation.context, OtherAppActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
            key(1)
            device.waitForIdle()
            test()
        } finally {
            device.pressBack()
            settings.setHiraganaInputMode(previous)
            settings.setToggleAutoCommitTimeoutMs(timeout)
            settings.setCandidateUsageLearningEnabled(learning)
        }
    }
}
