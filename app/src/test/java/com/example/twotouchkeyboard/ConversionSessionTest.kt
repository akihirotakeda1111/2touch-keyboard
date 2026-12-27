package com.example.twotouchkeyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversionSessionTest {
    @Test
    fun characterTypes_preserveSelectionWhenOrdinaryResultsArriveAndRevealThemOnCancel() {
        val session = ConversionSession()
        assertEquals(true, session.activateCharacterTypes("がっこう"))
        session.selectNextCandidate()
        session.setCandidates(listOf("学校"))
        assertEquals("ガッコウ", session.getSelectedCandidate())
        assertEquals("", session.getRemainingSuffix("がっこう"))
        session.selectNextCandidate()
        assertEquals("ｶﾞｯｺｳ", session.getSelectedCandidate())
        session.selectNextCandidate()
        assertEquals("がっこう", session.getSelectedCandidate())
        session.deactivate()
        assertEquals(listOf("学校"), session.getCandidates())
        assertEquals(false, session.isActive)
        assertEquals(false, session.isCharacterTypeConversion)
        session.activateCharacterTypes("がっこう")
        session.clear()
        assertEquals(false, session.isCharacterTypeConversion)
        assertNull(session.getSelectedCandidate())
    }

    @Test
    fun unconvertibleText_keepsOrdinaryCandidates() {
        val session = ConversionSession()
        session.setCandidates(listOf("！？"))
        assertEquals(false, session.activateCharacterTypes("！？"))
        assertEquals(listOf("！？"), session.getCandidates())
        assertEquals(false, session.isActive)
    }

    @Test
    fun dismissingCompletion_preservesTheNormalListAndDoesNotLeakAcrossRequests() {
        val session = ConversionSession()
        val words = listOf("よろしく", "宜しく", "よろしくお願いします")
        session.setCandidates(words, words.last())
        assertEquals(words.last(), session.completion)
        session.dismissCompletion()
        assertNull(session.completion)
        assertEquals(words, session.getCandidates())
        assertEquals(0, session.getSelectedIndex())

        session.setCandidates(words, words.last())
        session.setCandidates(listOf("次"))
        assertNull(session.completion)
        session.setCandidates(words, words.last())
        session.clear()
        assertNull(session.completion)
    }

    @Test
    fun selectNextCandidate_cyclesThroughCandidates() {
        val session = ConversionSession()
        session.setCandidates(listOf("あ", "亜", "愛"))
        session.activate(composingLength = 2)

        assertEquals(0, session.getSelectedIndex())
        assertEquals("あ", session.getSelectedCandidate())

        session.selectNextCandidate()
        assertEquals(1, session.getSelectedIndex())
        assertEquals("亜", session.getSelectedCandidate())

        session.selectNextCandidate()
        assertEquals(2, session.getSelectedIndex())
        assertEquals("愛", session.getSelectedCandidate())

        session.selectNextCandidate()
        assertEquals(0, session.getSelectedIndex())
        assertEquals("あ", session.getSelectedCandidate())
    }

    @Test
    fun partialRange_keepsUnconvertedSuffix() {
        val session = ConversionSession()
        val composing = "きょうは"
        session.setCandidates(listOf("今日", "きょう"))
        session.activate(composing.length)
        session.moveConversionEnd(delta = -1, composingLength = composing.length)

        assertEquals("きょう", session.getConversionTarget(composing))
        assertEquals("は", session.getRemainingSuffix(composing))
        assertEquals(true, session.isPartialConversion(composing.length))
    }
}
