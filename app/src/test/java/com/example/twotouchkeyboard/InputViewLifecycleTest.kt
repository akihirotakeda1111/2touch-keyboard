package com.example.twotouchkeyboard

import android.app.Activity
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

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
    fun delete_stillRemovesLastComposingCharacter() {
        startInput(5)
        typeKa()
        assertEquals("あいうえおか", editor.text.toString())

        keyboard.findViewById<View>(R.id.key_delete).performClick()

        assertEquals("あいうえお", editor.text.toString())
    }

    private fun startInput(start: Int, end: Int = start): EditorInfo {
        editor.setSelection(start, end)
        val info = EditorInfo()
        val connection = editor.onCreateInputConnection(info)!!
        InputMethodService::class.java.getDeclaredField("mStartedInputConnection").apply {
            isAccessible = true
            set(service, connection)
        }
        service.onStartInput(info, false)
        keyboard = service.onCreateInputView()
        service.onStartInputView(info, false)
        return info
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
