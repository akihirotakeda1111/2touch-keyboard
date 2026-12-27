package com.example.twotouchkeyboard

import android.app.Activity
import android.inputmethodservice.InputMethodService
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import com.example.twotouchkeyboard.candidate.EnglishCandidateUsageStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class InputViewLifecycleTest {
    private lateinit var service: TwoTouchKeyboardService
    private lateinit var editor: EditText
    private lateinit var keyboard: View

    @Before
    fun setUp() {
        runBlocking {
            val settings = SettingsRepository(ApplicationProvider.getApplicationContext())
            settings.setHiraganaInputMode(CharacterInputMethod.TWOTOUCH)
            settings.setAlphabetInputMode(CharacterInputMethod.TOGGLE)
            settings.setToggleAutoCommitTimeoutMs(0)
        }
        service = Robolectric.buildService(TwoTouchKeyboardService::class.java).create().get()
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        editor = EditText(activity)
        activity.setContentView(editor)
        editor.requestFocus()
        editor.inputType = InputType.TYPE_CLASS_TEXT
        editor.setText("あいうえお")
    }

    @After
    fun tearDown() {
        service.onDestroy()
    }

    @Test
    fun reopen_keepsSelectedTextAndEnablesCopyAndCut() {
        val info = startInput(2)
        select(1, 4)
        assertSelectionActions(true)

        service.onFinishInputView(false)
        assertSelectionIntact()
        service.onStartInputView(info, false)

        assertSelectionIntact()
        assertSelectionActions(true)
    }

    @Test
    fun reopen_keepsCopyAndCutDisabledAfterSelectionCollapsed() {
        val info = startInput(1, 4)
        assertSelectionActions(true)
        select(2, 2)
        assertSelectionActions(false)

        service.onFinishInputView(false)
        service.onStartInputView(info, false)

        assertSelectionActions(false)
    }

    @Test
    fun reopen_usesSelectionUpdatedWhileHidden() {
        val info = startInput(2)
        service.onFinishInputView(false)
        select(1, 4)

        service.onStartInputView(info, false)

        assertSelectionActions(true)
    }

    @Test
    fun finishInput_preservesSelectedText() {
        startInput(1, 4)

        service.onFinishInputView(true)
        service.onFinishInput()

        assertSelectionIntact()
    }

    @Test
    fun hide_preservesSelectionAfterEditorCommitsText() {
        startInput(5)
        typeKa()
        service.currentInputConnection!!.finishComposingText()
        select(1, 4)

        service.onFinishInputView(false)

        assertSelectionIntact("あいうえおか")
    }

    @Test
    fun hide_commitsComposingTextOnce() {
        val info = startInput(5)
        typeKa()
        assertEquals(5, BaseInputConnection.getComposingSpanStart(editor.text))

        service.onFinishInputView(false)

        assertEquals("あいうえおか", editor.text.toString())
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(editor.text))
        service.onStartInputView(info, false)
        assertEquals("あいうえおか", editor.text.toString())
    }

    @Test
    fun finishInput_commitsPendingToggleCharacterOnce() {
        startInput(5)
        keyboard.findViewById<View>(R.id.key_star).performClick()
        keyboard.findViewById<View>(R.id.key_1).performClick()
        assertEquals(5, BaseInputConnection.getComposingSpanStart(editor.text))

        service.onFinishInputView(true)
        service.onFinishInput()

        assertEquals("あいうえおa", editor.text.toString())
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(editor.text))
    }

    @Test
    fun cursorTap_movesOnlyOnce() {
        startInput(2)
        val presses = recordKeyPresses()
        touch(R.id.key_cursor_right, MotionEvent.ACTION_DOWN)
        touch(R.id.key_cursor_right, MotionEvent.ACTION_UP)
        advance(500)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_RIGHT), presses)
    }

    @Test
    fun heldCursor_movesImmediatelyThenRepeatsUntilRelease() {
        startInput(2)
        val presses = recordKeyPresses()
        touch(R.id.key_cursor_left, MotionEvent.ACTION_DOWN)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_LEFT), presses)
        advance(399)
        assertEquals(1, presses.size)
        advance(81)
        assertEquals(List(3) { KeyEvent.KEYCODE_DPAD_LEFT }, presses)
        touch(R.id.key_cursor_left, MotionEvent.ACTION_UP)
        advance(500)
        assertEquals(3, presses.size)
    }

    @Test
    fun secondCursor_takesOverAndStopsWhenFingerLeaves() {
        startInput(2)
        val presses = recordKeyPresses()
        touch(R.id.key_cursor_left, MotionEvent.ACTION_DOWN)
        touch(R.id.key_cursor_right, MotionEvent.ACTION_DOWN)
        touch(R.id.key_cursor_left, MotionEvent.ACTION_UP)
        advance(400)
        touch(R.id.key_cursor_right, MotionEvent.ACTION_MOVE, x = -1f)
        advance(500)
        assertEquals(
            listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT),
            presses,
        )
        assertFalse(keyboard.findViewById<View>(R.id.key_cursor_right).isPressed)
    }

    @Test
    fun heldCursor_stopsOnCancelAndInputChange() {
        startInput(2)
        val presses = recordKeyPresses()
        touch(R.id.key_cursor_right, MotionEvent.ACTION_DOWN)
        touch(R.id.key_cursor_right, MotionEvent.ACTION_CANCEL)
        advance(500)
        touch(R.id.key_cursor_right, MotionEvent.ACTION_DOWN)
        service.onStartInput(EditorInfo(), false)
        advance(500)
        assertEquals(List(2) { KeyEvent.KEYCODE_DPAD_RIGHT }, presses)
        assertFalse(keyboard.findViewById<View>(R.id.key_cursor_right).isPressed)
    }

    @Test
    fun heldCursor_duringConversion_movesOnlyConversionBoundary() {
        startInput(5)
        val presses = recordKeyPresses()
        repeat(3) { typeKa() }
        val session = TwoTouchKeyboardService::class.java.getDeclaredField("conversionSession").run {
            isAccessible = true
            get(service) as ConversionSession
        }
        session.setCandidates(listOf("かかか"))
        touch(R.id.key_cursor_left, MotionEvent.ACTION_DOWN)
        assertEquals(2, session.getConversionEnd())
        advance(500)
        touch(R.id.key_cursor_left, MotionEvent.ACTION_UP)
        assertEquals(1, session.getConversionEnd())
        assertTrue(presses.isEmpty())
        assertEquals("あいうえおかかか", editor.text.toString())
    }

    @Test
    fun heldDelete_repeatsByGraphemeAndStopsWhenHidden() {
        editor.setText("あいう👍🏽🇯🇵")
        startInput(editor.length())
        touch(R.id.key_delete, MotionEvent.ACTION_DOWN)
        assertEquals("あいう👍🏽", editor.text.toString())
        advance(400)
        assertEquals("あいう", editor.text.toString())
        advance(50)
        assertEquals("あい", editor.text.toString())
        service.onFinishInputView(false)
        advance(500)
        assertEquals("あい", editor.text.toString())
    }

    @Test
    fun delete_stillRemovesLastComposingCharacter() {
        startInput(5)
        typeKa()
        assertEquals("あいうえおか", editor.text.toString())

        keyboard.findViewById<View>(R.id.key_delete).performClick()

        assertEquals("あいうえお", editor.text.toString())
    }

    @Test
    fun undo_restoresOnlyTheReadingAndAllowsAnotherConversion() {
        startConversion()
        candidate("愛").performClick()
        service.onUpdateSelection(4, 4, 3, 3, -1, -1)
        val oldSuggestion = candidate("を")
        assertEquals("あい愛うえお", editor.text.toString())
        assertModifier("取消")

        press(R.id.key_text_modifier)
        oldSuggestion.performClick()
        assertEquals("あいあいうえお", editor.text.toString())
        assertEquals(2, BaseInputConnection.getComposingSpanStart(editor.text))
        assertEquals(4, BaseInputConnection.getComposingSpanEnd(editor.text))
        assertModifier("小゛゜")
        candidate("藍").performClick()
        assertEquals("あい藍うえお", editor.text.toString())
        assertModifier("取消")
        candidate("を").performClick()
        assertEquals("あい藍をうえお", editor.text.toString())
        assertModifier("小゛゜")
    }

    @Test
    fun undo_afterConversionEnterRestoresAnEditableReadingBeforeSuggestionsArrive() {
        startConversion()
        press(R.id.key_space)
        press(R.id.key_space)
        press(R.id.key_enter)
        assertEquals("あい愛うえお", editor.text.toString())
        press(R.id.key_text_modifier)
        press(R.id.key_delete)
        assertEquals("あいあうえお", editor.text.toString())
        press(R.id.key_text_modifier)
        assertEquals("あいぁうえお", editor.text.toString())
        candidate("ぁ")
        assertModifier("小゛゜")
    }

    @Test
    fun firstStroke_endsUndoAndKeepsTheNewInput() {
        startConversion()
        candidate("愛").performClick()
        press(R.id.key_2)
        assertModifier("小゛゜")
        press(R.id.key_1)
        press(R.id.key_text_modifier)
        assertEquals("あい愛がうえお", editor.text.toString())
    }

    @Test
    fun movingSelectionOrHidingKeyboardEndsUndo() {
        startConversion()
        candidate("愛").performClick()
        assertModifier("取消")
        select(1, 3)
        select(3, 3)
        assertModifier("小゛゜")
        press(R.id.key_text_modifier)
        assertEquals("あい愛うえお", editor.text.toString())

        typeKa()
        candidate("可").performClick()
        assertModifier("取消")
        service.onFinishInputView(false)
        assertModifier("小゛゜")
        assertEquals("あい愛可うえお", editor.text.toString())
    }

    @Test
    fun partialConversionAndPlainEnter_doNotOfferUndo() {
        startConversion()
        press(R.id.key_cursor_left)
        candidate("亜").performClick()
        assertEquals("あい亜いうえお", editor.text.toString())
        assertEquals(3, BaseInputConnection.getComposingSpanStart(editor.text))
        assertModifier("小゛゜")
        candidate("以")
        press(R.id.key_delete) // 変換を解除
        press(R.id.key_enter) // 読みのまま確定
        assertEquals("あい亜いうえお", editor.text.toString())
        assertModifier("小゛゜")
    }

    @Test
    fun deleteAfterCommit_stillDeletesInsteadOfRestoringReading() {
        startConversion()
        candidate("愛").performClick()
        press(R.id.key_delete)
        assertEquals("あいうえお", editor.text.toString())
        assertModifier("小゛゜")
    }

    @Test
    fun editorStartingAnotherComposition_cancelsUndoEvenAtTheSamePosition() {
        startConversion()
        candidate("愛").performClick()
        assertModifier("取消")
        service.currentInputConnection!!.setComposingRegion(0, 2)
        service.onUpdateSelection(3, 3, 3, 3, 0, 2)
        assertModifier("小゛゜")
        assertEquals("あい愛うえお", editor.text.toString())
    }

    @Test
    fun undo_beforeToggleTimeout_doesNotRepeatThePendingCharacter() {
        startWithKeyboard()
        press(R.id.key_2)
        advance(16)
        val key = keyboard.findViewById<TextView>(R.id.key_2)
        assertEquals("き", key.text.toString())

        val repository = SettingsRepository(ApplicationProvider.getApplicationContext())
        runBlocking {
            repository.setToggleAutoCommitTimeoutMs(1_000)
            repository.setHiraganaInputMode(CharacterInputMethod.TOGGLE)
        }
        try {
            // 入力方式が反映されると2打目待ちが解除される。
            awaitKeyboard("か") { key.text.toString() == "か" }
            press(R.id.key_2)
            candidate("可").performClick()
            assertModifier("取消")
            press(R.id.key_text_modifier)
            advance(1_100)
            assertEquals("あいかうえお", editor.text.toString())
            assertModifier("小゛゜")
            press(R.id.key_text_modifier)
            assertEquals("あいがうえお", editor.text.toString())
        } finally {
            runBlocking {
                repository.setHiraganaInputMode(CharacterInputMethod.TWOTOUCH)
                repository.setToggleAutoCommitTimeoutMs(0)
            }
        }
    }

    @Test
    fun conversionHold_switchesAt400msWithoutCyclingAndSupportsUndo() {
        startConversion()
        val original = candidate("愛")
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        advance(399)
        assertTrue(candidates().none { it.isSelected })
        advance(1)
        assertEquals(listOf("あい", "アイ", "ｱｲ"), candidates().map { it.text.toString() })
        touch(R.id.key_space, MotionEvent.ACTION_UP)
        assertTrue(candidates().first().isSelected)
        original.performClick()
        assertEquals("あいあいうえお", editor.text.toString())
        candidate("ｱｲ").performClick()
        assertEquals("あいｱｲうえお", editor.text.toString())
        assertModifier("取消")
        press(R.id.key_text_modifier)
        assertEquals("あいあいうえお", editor.text.toString())
        assertEquals(2, BaseInputConnection.getComposingSpanStart(editor.text))
        candidate("愛")
    }

    @Test
    fun conversionTapOrCancel_doesNotTriggerLongPress() {
        startConversion()
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        touch(R.id.key_space, MotionEvent.ACTION_CANCEL)
        advance(500)
        assertTrue(candidates().none { it.isSelected })
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        touch(R.id.key_space, MotionEvent.ACTION_MOVE, x = -1f)
        advance(500)
        touch(R.id.key_space, MotionEvent.ACTION_UP)
        assertTrue(candidates().none { it.isSelected })
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        advance(399)
        touch(R.id.key_space, MotionEvent.ACTION_UP)
        advance(500)
        assertTrue(candidates().first().isSelected)
        assertTrue(candidates().any { it.text.toString() == "愛" })
        press(R.id.key_space)
        press(R.id.key_enter)
        assertEquals("あい愛うえお", editor.text.toString())
    }

    @Test
    fun deletingCharacterTypes_restoresOriginalCandidatesWithoutDeletingText() {
        startConversion()
        val normal = candidates().map { it.text.toString() }
        holdConversionKey()
        val old = candidate("アイ")
        touch(R.id.key_delete, MotionEvent.ACTION_DOWN)
        advance(600)
        touch(R.id.key_delete, MotionEvent.ACTION_UP)
        old.performClick()
        assertEquals(normal, candidates().map { it.text.toString() })
        assertTrue(candidates().none { it.isSelected })
        assertEquals("あいあいうえお", editor.text.toString())
        press(R.id.key_delete)
        assertEquals("あいあうえお", editor.text.toString())
    }

    @Test
    fun toggleAndDigitWithoutPredictions_convertsViaSpaceAndDoesNotLearn() {
        startWithKeyboard()
        val context = service.applicationContext
        val before = EnglishCandidateUsageStore(context).getCount("a0", "ａ０")
        press(R.id.key_star)
        press(R.id.key_1)
        press(R.id.key_0)
        assertEquals("あいa0うえお", editor.text.toString())
        holdConversionKey()
        assertEquals(listOf("a0", "ａ０", "A0"), candidates().map { it.text.toString() })
        press(R.id.key_space)
        press(R.id.key_enter)
        assertEquals("あいａ０うえお", editor.text.toString())
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(editor.text))
        assertModifier("A/a")
        assertEquals(before, EnglishCandidateUsageStore(context).getCount("a0", "ａ０"))
    }

    @Test
    fun conversionHold_excludesPartialConversionAndIncompleteTwoTouchInput() {
        startConversion()
        val space = keyboard.findViewById<View>(R.id.key_space)
        press(R.id.key_2)
        assertFalse(space.performLongClick())
        press(R.id.key_delete)
        press(R.id.key_cursor_left)
        candidate("亜")
        assertFalse(space.performLongClick())
        candidate("亜").performClick()
        assertEquals("あい亜いうえお", editor.text.toString())
    }

    @Test
    fun conversionHold_doesNotDelayOrRepeatPlainSpacesInNumberMode() {
        startWithKeyboard()
        press(R.id.key_star)
        press(R.id.key_star)
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        assertEquals("あい うえお", editor.text.toString())
        advance(500)
        touch(R.id.key_space, MotionEvent.ACTION_UP)
        assertEquals("あい うえお", editor.text.toString())
        assertFalse(keyboard.findViewById<View>(R.id.key_space).performLongClick())
    }

    @Test
    fun conversionHold_isUnavailableInPasswordFields() {
        editor.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        startInput(2)
        press(R.id.key_1)
        assertFalse(keyboard.findViewById<View>(R.id.key_space).performLongClick())
        assertTrue(candidates().isEmpty())
    }

    @Test
    fun pressingAnotherKeyOrHidingTheKeyboard_cancelsPendingConversionHold() {
        startConversion()
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        press(R.id.key_2)
        advance(500)
        touch(R.id.key_space, MotionEvent.ACTION_UP)
        assertFalse(candidates().any { it.text.toString() == "アイ" })
        press(R.id.key_1)
        assertEquals("あいあいかうえお", editor.text.toString())
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        service.onFinishInputView(false)
        advance(500)
        touch(R.id.key_space, MotionEvent.ACTION_UP)
        assertTrue(candidates().isEmpty())
        assertEquals("あいあいかうえお", editor.text.toString())
    }

    @Test
    fun immediatelyExitingCharacterTypes_doesNotReviveCandidatesForThePreviousReading() {
        startConversion()
        typeKa()
        assertTrue(keyboard.findViewById<View>(R.id.key_space).performLongClick())
        assertTrue(candidates().any { it.text.toString() == "アイカ" })
        press(R.id.key_delete)
        assertFalse(candidates().any { it.text.toString() == "愛" })
        candidate("あいか")
        assertEquals("あいあいかうえお", editor.text.toString())
    }

    private fun candidates(): List<TextView> = keyboard.findViewById<ViewGroup>(R.id.candidate_container)
        .children.filterIsInstance<TextView>().filter { it.id == R.id.candidate_text }.toList()

    private fun holdConversionKey() {
        touch(R.id.key_space, MotionEvent.ACTION_DOWN)
        advance(400)
        touch(R.id.key_space, MotionEvent.ACTION_UP)
    }

    private fun startWithKeyboard() {
        startInput(2)
        editor.rootView.findViewById<ViewGroup>(android.R.id.content).addView(keyboard)
        assertModifier("小゛゜")
    }

    private fun startConversion() {
        startWithKeyboard()
        repeat(3) { press(R.id.key_1) }
        press(R.id.key_2) // あい
        candidate("愛")
    }

    private fun candidate(text: String): TextView {
        fun find() = candidates().firstOrNull { it.text.toString() == text }
        awaitKeyboard(text) { find() != null }
        return checkNotNull(find())
    }

    private fun awaitKeyboard(expected: String, ready: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            advance(16)
            if (ready()) return
            Thread.sleep(10)
        }
        error("キーボードに表示されませんでした: $expected")
    }

    private fun press(id: Int) {
        keyboard.findViewById<View>(id).performClick()
    }

    private fun assertModifier(label: String) {
        advance(16)
        assertEquals(label, keyboard.findViewById<TextView>(R.id.key_text_modifier).text.toString())
    }

    private fun startInput(start: Int, end: Int = start): EditorInfo {
        editor.setSelection(start, end)
        val info = EditorInfo()
        setConnection(editor.onCreateInputConnection(info)!!)
        service.onStartInput(info, false)
        keyboard = service.onCreateInputView()
        service.onStartInputView(info, false)
        return info
    }

    private fun setConnection(connection: InputConnection) {
        InputMethodService::class.java.getDeclaredField("mStartedInputConnection").apply {
            isAccessible = true
            set(service, connection)
        }
    }

    private fun recordKeyPresses(): List<Int> {
        val presses = mutableListOf<Int>()
        setConnection(object : InputConnectionWrapper(service.currentInputConnection, false) {
            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) presses += event.keyCode
                return true
            }
        })
        return presses
    }

    private fun touch(key: Int, action: Int, x: Float = 1f) {
        val event = MotionEvent.obtain(0L, 0L, action, x, 1f, 0)
        keyboard.findViewById<View>(key).dispatchTouchEvent(event)
        event.recycle()
    }

    private fun advance(milliseconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(milliseconds, TimeUnit.MILLISECONDS)
    }

    private fun select(start: Int, end: Int) {
        val oldStart = editor.selectionStart
        val oldEnd = editor.selectionEnd
        editor.setSelection(start, end)
        service.onUpdateSelection(oldStart, oldEnd, start, end, -1, -1)
    }

    private fun typeKa() {
        keyboard.findViewById<View>(R.id.key_2).performClick()
        keyboard.findViewById<View>(R.id.key_1).performClick()
    }

    private fun assertSelectionIntact(expectedText: String = "あいうえお") {
        assertEquals(expectedText, editor.text.toString())
        assertEquals(1, editor.selectionStart)
        assertEquals(4, editor.selectionEnd)
    }

    private fun assertSelectionActions(enabled: Boolean) {
        for (action in listOf(CandidateBarAction.COPY, CandidateBarAction.CUT)) {
            assertEquals(action.name, enabled, keyboard.findViewWithTag<View>(action).isEnabled)
        }
    }
}
