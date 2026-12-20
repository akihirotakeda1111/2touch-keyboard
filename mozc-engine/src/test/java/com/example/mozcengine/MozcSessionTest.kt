package com.example.mozcengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCandidateWindow.CandidateList
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCandidateWindow.CandidateWord
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.CompositionMode
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Input
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.KeyEvent
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Output
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Preedit
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.SessionCommand

/** Exercise the actual command sequence without loading Android's native library. */
class MozcSessionTest {
    private val requests = mutableListOf<Input>()
    private val keyResponses = ArrayDeque<Output>()
    private val session = MozcSession(42L) { input ->
        assertEquals(42L, input.id)
        requests += input
        when (input.type) {
            Input.CommandType.SEND_KEY -> keyResponses.removeFirst()
            Input.CommandType.SEND_COMMAND -> when (input.command.type) {
                SessionCommand.CommandType.SWITCH_COMPOSITION_MODE,
                SessionCommand.CommandType.RESET_CONTEXT -> Output.getDefaultInstance()
                SessionCommand.CommandType.SUBMIT_CANDIDATE -> response("を")
                else -> error("Unexpected command: ${input.command.type}")
            }
            else -> error("Unexpected input: ${input.type}")
        }
    }

    private fun convert(text: String) = session.convert(text, ConversionMode.HIRAGANA)

    @Test
    fun firstInputAndSkippedIntermediateUpdates_useOnlyNewText() {
        keyResponses.add(response("か"))
        keyResponses.add(response("かんし", "監視"))
        convert("か")
        assertEquals(listOf(ConversionCandidate("監視", "かんし")), convert("かんし"))

        assertEquals(SessionCommand.CommandType.SWITCH_COMPOSITION_MODE, requests.first().command.type)
        assertEquals(listOf("か", "んし"), requests.drop(1).map { it.key.keyString })
        for (input in requests.drop(1)) {
            assertEquals(KeyEvent.SpecialKey.TEXT_INPUT, input.key.specialKey)
            assertEquals(KeyEvent.InputStyle.AS_IS, input.key.inputStyle)
            assertEquals(CompositionMode.HIRAGANA, input.key.mode)
            assertTrue(input.key.activated && input.requestSuggestion)
        }
    }

    @Test
    fun replacingKana_keepsCommonPrefixAndPredictsOnlyAtEnd() {
        keyResponses.add(response("かんし"))
        keyResponses.add(response("かん"))
        keyResponses.add(response("かんじ", "漢字"))
        convert("かんし")
        requests.clear()
        assertEquals("漢字", convert("かんじ").single().value)

        assertEquals(listOf(KeyEvent.SpecialKey.BACKSPACE, KeyEvent.SpecialKey.TEXT_INPUT),
            requests.map { it.key.specialKey })
        assertEquals("じ", requests.last().key.keyString)
        assertEquals(listOf(false, true), requests.map { it.requestSuggestion })
    }

    @Test
    fun shorteningTarget_usesFinalBackspaceResultAndCountsCodePoints() {
        keyResponses.add(response("きょうは𠮷"))
        keyResponses.add(response("きょうは"))
        keyResponses.add(response("きょう", "今日"))
        convert("きょうは𠮷")
        requests.clear()
        assertEquals("今日", convert("きょう").single().value)
        assertEquals(listOf(false, true), requests.map { it.requestSuggestion })
        assertTrue(requests.all { it.key.specialKey == KeyEvent.SpecialKey.BACKSPACE })
    }

    @Test
    fun sameReading_reusesCandidatesAndIds_untilCommitOrReset() {
        keyResponses.add(response("あい", "愛"))
        val candidates = convert("あい")
        requests.clear()
        assertEquals(candidates, convert("あい"))
        assertTrue(requests.isEmpty())
        assertEquals("を", session.suggestNext(ConversionMode.HIRAGANA, "愛").single().value)
        assertEquals(SessionCommand.CommandType.SUBMIT_CANDIDATE, requests.single().command.type)
        assertEquals(7, requests.single().command.id)

        keyResponses.add(response("あい", "合い"))
        assertEquals("合い", convert("あい").single().value)
        assertTrue(convert("").isEmpty())
        assertEquals(SessionCommand.CommandType.RESET_CONTEXT, requests.last().command.type)
        keyResponses.add(response("あい", "藍"))
        assertEquals("藍", convert("あい").single().value)
    }

    @Test
    fun stalePreedit_replaysWholeReadingOnceAndNeverReturnsUnrelatedCandidates() {
        keyResponses.add(response("お"))
        keyResponses.add(response("つ", "津"))
        keyResponses.add(response("おつ", "乙"))
        convert("お")
        assertEquals("乙", convert("おつ").single().value)
        assertEquals(listOf("お", "つ", "おつ"), requests.filter { it.hasKey() }.map { it.key.keyString })

        keyResponses.add(Output.getDefaultInstance())
        keyResponses.add(response("つ", "津"))
        assertTrue(convert("おつか").isEmpty())
        keyResponses.add(response("おつか", "大塚"))
        assertEquals("大塚", convert("おつか").single().value)
        assertEquals("おつか", requests.last().key.keyString)
    }

    private fun response(text: String, value: String = text): Output {
        val length = text.codePointCount(0, text.length)
        val segment = Preedit.Segment.newBuilder()
            .setAnnotation(Preedit.Segment.Annotation.UNDERLINE)
            .setValue(text)
            .setValueLength(length)
        val word = CandidateWord.newBuilder().setId(7).setValue(value)
        return Output.newBuilder()
            .setConsumed(true)
            .setPreedit(Preedit.newBuilder().setCursor(length).addSegment(segment))
            .setAllCandidateWords(CandidateList.newBuilder().addCandidates(word))
            .build()
    }
}
