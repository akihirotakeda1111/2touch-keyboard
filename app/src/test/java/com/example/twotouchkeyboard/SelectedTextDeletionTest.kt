package com.example.twotouchkeyboard

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnectionWrapper
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SelectedTextDeletionTest {
    @Test
    fun applyingInputMethodsWithoutComposing_preservesSelection() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        coordinator.bindInputConnection(editor.onCreateInputConnection(EditorInfo())!!)
        editor.setText("あいうえお")
        editor.setSelection(1, 4)

        coordinator.setHiraganaInputMethod(CharacterInputMethod.TOGGLE)
        coordinator.setAlphabetInputMethod(CharacterInputMethod.TWOTOUCH)

        assertEquals("あいうえお", editor.text.toString())
        assertEquals(1, editor.selectionStart)
        assertEquals(4, editor.selectionEnd)
    }

    @Test
    fun deletePendingToggle_clearsComposingText() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        coordinator.bindInputConnection(editor.onCreateInputConnection(EditorInfo())!!)
        coordinator.setHiraganaInputMethod(CharacterInputMethod.TOGGLE)
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        assertEquals("あ", editor.text.toString())

        coordinator.onDelete()

        assertEquals("", editor.text.toString())
    }

    @Test
    fun deleteSelection_inEveryMode_preservesSurroundingText() {
        for (mode in InputMode.entries) {
            for ((start, end, expected) in listOf(
                Triple(0, 5, ""),
                Triple(1, 4, "あお"),
                Triple(4, 1, "あお"),
                Triple(2, 2, "あうえお"),
            )) {
                val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
                val connection = editor.onCreateInputConnection(EditorInfo())!!
                val coordinator = coordinator(editor)
                coordinator.bindInputConnection(connection)
                while (coordinator.getInputMode() != mode) coordinator.cycleInputMode()
                editor.setText("あいうえお")
                editor.setSelection(start, end)

                coordinator.onDelete()

                assertEquals("mode=$mode selection=$start..$end", expected, editor.text.toString())
                assertEquals(editor.selectionStart, editor.selectionEnd)
            }
        }
    }

    @Test
    fun deleteAtCursor_removesOneGraphemeAndKeepsBothSides() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        coordinator.bindInputConnection(editor.onCreateInputConnection(EditorInfo())!!)
        for (character in listOf("😀", "👍🏽", "👩‍💻", "👨‍👩‍👧‍👦", "🇯🇵", "❤️", "1️⃣", "か\u3099", "e\u0301")) {
            editor.setText("前${character}後")
            editor.setSelection(1 + character.length)

            coordinator.onDelete()

            assertEquals(character, "前後", editor.text.toString())
            assertEquals(character, 1, editor.selectionStart)
        }
    }

    @Test
    fun deleteComposing_removesWholeGrapheme() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        coordinator.bindInputConnection(editor.onCreateInputConnection(EditorInfo())!!)
        coordinator.setComposingFromConversion("あ👩🏽‍💻")

        coordinator.onDelete()

        assertEquals("あ", coordinator.getComposingText())
        assertEquals("あ", editor.text.toString())
    }

    @Test
    fun deletePassword_doesNotReadTextBeforeCursor() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        coordinator.applyEditorInfo(info)
        val connection = editor.onCreateInputConnection(EditorInfo())!!
        coordinator.bindInputConnection(object : InputConnectionWrapper(connection, false) {
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? = error("Password read")
        })
        editor.setText("a😀")
        editor.setSelection(editor.length())

        coordinator.onDelete()

        assertEquals("a", editor.text.toString())
    }

    @Test
    fun deleteWithoutCursorContext_fallsBackToOneCodePoint() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        val connection = editor.onCreateInputConnection(EditorInfo())!!
        coordinator.bindInputConnection(object : InputConnectionWrapper(connection, false) {
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? = null
        })
        editor.setText("前😀後")
        editor.setSelection(3)

        coordinator.onDelete()

        assertEquals("前後", editor.text.toString())
    }

    @Test
    fun deleteSelection_afterEnterCommitsInput() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        coordinator.bindInputConnection(editor.onCreateInputConnection(EditorInfo())!!)
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        coordinator.onKeyPressed(KeyboardKey.Digit(2))
        coordinator.onEnter()
        assertEquals("あい", editor.text.toString())
        assertEquals("", coordinator.getComposingText())
        editor.setSelection(0, 2)

        coordinator.onDelete()

        assertEquals("", editor.text.toString())
    }

    @Test
    fun deleteDuringComposing_stillRemovesLastCharacter() {
        val editor = EditText(ApplicationProvider.getApplicationContext<Context>())
        val coordinator = coordinator(editor)
        coordinator.bindInputConnection(editor.onCreateInputConnection(EditorInfo())!!)
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        coordinator.onKeyPressed(KeyboardKey.Digit(1))
        coordinator.onKeyPressed(KeyboardKey.Digit(2))

        coordinator.onDelete()

        assertEquals("あ", coordinator.getComposingText())
        assertEquals("あ", editor.text.toString())
    }

    private fun coordinator(editor: EditText): KeyboardInputCoordinator {
        val connection = editor.onCreateInputConnection(EditorInfo())!!
        return KeyboardInputCoordinator(object : KeyboardInputCoordinator.Listener {
            override fun onStateChanged() = Unit
            override fun onComposingTextUpdated(composingText: String) {
                connection.setComposingText(composingText, 1)
            }
            override fun onInputModeChanged(mode: InputMode) = Unit
            override fun scheduleToggleAutoCommit(onTimeout: () -> Unit) = Unit
            override fun cancelToggleAutoCommit() = Unit
            override fun requestHideSoftInput() = Unit
        })
    }
}
