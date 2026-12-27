package com.example.twotouchkeyboard

import android.text.Selection
import android.text.SpannableStringBuilder
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.SurroundingText
import androidx.test.core.app.ApplicationProvider
import com.example.twotouchkeyboard.candidate.CandidateUsageContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommitUndoSessionTest {
    private val usage = CandidateUsageContext(InputMode.HIRAGANA, "こうしょう", "交渉")
    private val learned = mutableListOf<CandidateUsageContext>()
    private val session = CommitUndoSession { learned.add(it) }
    private val text = SpannableStringBuilder("前交渉交渉後").apply { Selection.setSelection(this, 3) }
    private val connection = object : BaseInputConnection(View(ApplicationProvider.getApplicationContext()), true) {
        override fun getEditable() = text
    }

    @Test
    fun undo_isOneShotAndDoesNotLearnTheDiscardedCandidate() {
        session.remember(usage, connection, 1, true)
        assertTrue(session.isAvailable)
        assertEquals("こうしょう", session.undo(connection, 1))
        assertEquals("前こうしょう交渉後", text.toString())
        assertNull(session.undo(connection, 1))
        session.finish()
        assertTrue(learned.isEmpty())
    }

    @Test
    fun finish_learnsOnlyOnceAndHonorsDisabledLearning() {
        session.remember(usage, connection, 1, true)
        assertTrue(learned.isEmpty())
        session.finish()
        session.finish()
        session.remember(usage, connection, 2, false)
        assertTrue(session.isAvailable)
        session.finish()
        assertEquals(listOf(usage), learned)
    }

    @Test
    fun undo_checksSessionConnectionCursorSelectionAndTextAgain() {
        fun reject(current: InputConnection = connection, id: Long = 1, change: () -> Unit = {}) {
            Selection.setSelection(text, 3)
            session.remember(usage, connection, 1, true)
            assertTrue(session.isAvailable)
            change()
            val before = text.toString()
            assertNull(session.undo(current, id))
            assertFalse(session.isAvailable)
            assertEquals(before, text.toString())
            assertEquals(-1, BaseInputConnection.getComposingSpanStart(text))
        }
        reject(id = 2)
        reject(current = InputConnectionWrapper(connection, false))
        reject { Selection.setSelection(text, 5) } // 同じ表記が別の位置にある
        reject { Selection.setSelection(text, 1, 3) }
        reject {
            text.replace(1, 3, "高尚")
            Selection.setSelection(text, 3)
        }
    }

    @Test
    fun ignoredSelectionOrRejectedReplacement_neverDeletesOrDuplicatesText() {
        for (ignoreSelection in listOf(true, false)) {
            val editor = object : InputConnectionWrapper(connection, false) {
                override fun setSelection(start: Int, end: Int): Boolean =
                    ignoreSelection || super.setSelection(start, end)

                override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                    assertFalse(ignoreSelection)
                    return false
                }
            }
            session.remember(usage, editor, 1, true)
            assertNull(session.undo(editor, 1))
            assertEquals("前交渉交渉後", text.toString())
            assertEquals(3, Selection.getSelectionStart(text))
            assertEquals(3, Selection.getSelectionEnd(text))
        }
    }

    @Test
    fun fallback_requiresVerifiableAbsolutePosition() {
        val editor = object : InputConnectionWrapper(connection, false) {
            var reportedOffset = 4
            override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText? = null
            override fun getExtractedText(request: ExtractedTextRequest?, flags: Int) = ExtractedText().apply {
                text = this@CommitUndoSessionTest.text
                startOffset = reportedOffset
                partialStartOffset = -1
                selectionStart = 3
                selectionEnd = 3
            }
        }
        session.remember(usage, editor, 1, true)
        assertFalse(session.isAvailable)
        assertEquals(listOf(usage), learned)
        editor.reportedOffset = 0
        session.remember(usage, editor, 1, true)
        assertEquals("こうしょう", session.undo(editor, 1))
        assertEquals("前こうしょう交渉後", text.toString())
    }
}
