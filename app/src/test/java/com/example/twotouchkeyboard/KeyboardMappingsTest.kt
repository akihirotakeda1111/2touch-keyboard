package com.example.twotouchkeyboard

import com.example.twotouchkeyboard.input.TwoTouchExtensionSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class KeyboardMappingsTest {

    @Test
    fun hiraganaRows_assignRaRiRuReRoToNineAndWaToZero() {
        assertEquals("らりるれろ", KeyboardMappings.hiraganaRows[9])
        assertEquals("わをん", KeyboardMappings.hiraganaRows[0])
        assertEquals("ら", KeyboardMappings.hiraganaRowHeadLabels[9])
        assertEquals("わ", KeyboardMappings.hiraganaRowHeadLabels[0])
    }

    @Test
    fun hiraganaTwoTouch_allKeyPairsMatchLabelsAndComposingTextForEveryWidth() {
        // 1打目は0〜9、各行の2打目は1〜9、0の順。
        val full = listOf(
            "わをんょっ６７８９０",
            "あいうえおＡＢＣＤＥ",
            "かきくけこＦＧＨＩＪ",
            "さしすせそＫＬＭＮＯ",
            "たちつてとＰＱＲＳＴ",
            "なにぬねのＵＶＷＸＹ",
            "はひふへほＺ！？ー／",
            "まみむめも￥＆、。・",
            "やゆよゃゅ（）＊＃＄",
            "らりるれろ１２３４５",
        )
        val digitsOnly = full.toMutableList().apply {
            this[0] = "わをんょっ67890"
            this[9] = "らりるれろ12345"
        }
        val half = digitsOnly.toMutableList().apply {
            this[1] = "あいうえおABCDE"
            this[2] = "かきくけこFGHIJ"
            this[3] = "さしすせそKLMNO"
            this[4] = "たちつてとPQRST"
            this[5] = "なにぬねのUVWXY"
            this[6] = "はひふへほZ！？ー／"
        }
        val input = coordinator()
        for (width in HiraganaAlphanumericWidth.entries) {
            input.hiraganaAlphanumericWidth = width
            val rows = when (width) {
                HiraganaAlphanumericWidth.FULL_WIDTH -> full
                HiraganaAlphanumericWidth.HALF_WIDTH -> half
                HiraganaAlphanumericWidth.HALF_WIDTH_DIGITS_ONLY -> digitsOnly
            }
            for ((first, row) in rows.withIndex()) {
                for ((index, digit) in "1234567890".withIndex()) {
                    val second = key(digit.digitToInt())
                    val pair = "$width $first$digit"
                    val expected = row[index].toString()
                    input.onKeyPressed(key(first))
                    assertEquals(pair, expected, input.getKeyLabel(second))
                    input.onKeyPressed(second)
                    assertEquals(pair, expected, input.getComposingText())
                    assertFalse(pair, input.isMidCharacterInput())
                    input.clearComposingText()
                }
            }
        }
    }

    @Test
    fun widthChange_appliesFromNextFirstStrokeWithoutRewritingComposingText() {
        val input = coordinator()
        input.onKeyPressed(key(1))
        assertEquals("Ａ", input.getKeyLabel(key(6)))
        input.hiraganaAlphanumericWidth = HiraganaAlphanumericWidth.HALF_WIDTH
        assertEquals("Ａ", input.getKeyLabel(key(6)))
        input.onKeyPressed(key(6))

        input.onKeyPressed(key(1))
        assertEquals("A", input.getKeyLabel(key(6)))
        input.onKeyPressed(key(6))
        input.onKeyPressed(key(0))
        input.hiraganaAlphanumericWidth = HiraganaAlphanumericWidth.FULL_WIDTH
        assertEquals("0", input.getKeyLabel(key(0)))
        input.onKeyPressed(key(0))
        input.onKeyPressed(key(0))
        input.onKeyPressed(key(0))

        assertEquals("ＡA0０", input.getComposingText())
        assertEquals(InputMode.HIRAGANA, input.getInputMode())
    }

    @Test
    fun hiraganaWidth_survivesToggleAndDoesNotChangeAlphabetKeys() {
        val input = coordinator()
        input.hiraganaAlphanumericWidth = HiraganaAlphanumericWidth.HALF_WIDTH_DIGITS_ONLY
        input.setHiraganaInputMethod(CharacterInputMethod.TOGGLE)
        input.onKeyPressed(key(9))
        assertEquals("ら", input.getComposingText())
        input.setHiraganaInputMethod(CharacterInputMethod.TWOTOUCH)
        "1696".forEach { input.onKeyPressed(key(it.digitToInt())) }
        assertEquals("らＡ1", input.getComposingText())

        input.clearComposingText()
        input.setAlphabetInputMethod(CharacterInputMethod.TWOTOUCH)
        input.cycleInputMode()
        "1101".forEach { input.onKeyPressed(key(it.digitToInt())) }
        assertEquals("a1", input.getComposingText())
    }

    @Test
    fun hiraganaToggle_yaAndWaStillCycleOverThreeCharacters() {
        for ((number, row) in mapOf(8 to "やゆよ", 0 to "わをん")) {
            val input = coordinator()
            input.setHiraganaInputMethod(CharacterInputMethod.TOGGLE)
            for (expected in row + row.first()) {
                input.onKeyPressed(key(number))
                assertEquals(row, input.getKeyLabel(key(number)))
                assertEquals(expected.toString(), input.getComposingText())
            }
        }
    }

    @Test
    fun directlyEnteredSmallKana_followExistingModifierCycles() {
        for ((pair, cycle) in mapOf("84" to "ゃやゃ", "85" to "ゅゆゅ", "04" to "ょよょ", "05" to "っづつっ")) {
            val input = coordinator()
            pair.forEach { input.onKeyPressed(key(it.digitToInt())) }
            assertEquals(cycle.first().toString(), input.getComposingText())
            for (expected in cycle.drop(1)) {
                input.applyTextModifier()
                assertEquals(pair, expected.toString(), input.getComposingText())
            }
        }
    }

    @Test
    fun alphabetRows_useLowercaseOnly() {
        assertEquals("abc", KeyboardMappings.alphabetRows[1])
        assertEquals("pqr", KeyboardMappings.alphabetRows[6])
        assertEquals("yz", KeyboardMappings.alphabetRows[9])
        assertNull(KeyboardMappings.alphabetRows[0])
    }

    @Test
    fun alphabetTwoTouchIdleLabel_showsLowercaseOnly() {
        assertEquals("abc", KeyboardMappings.alphabetTwoTouchIdleLabel(1))
        assertEquals("yz", KeyboardMappings.alphabetTwoTouchIdleLabel(9))
    }

    @Test
    fun alphabetTwoTouch_zeroThenDigit_appendsMatchingDigitAndReturnsToLetters() {
        val input = coordinator()
        input.setAlphabetInputMethod(CharacterInputMethod.TWOTOUCH)
        input.cycleInputMode()
        val expected = StringBuilder()
        for (digit in 0..9) {
            input.onKeyPressed(KeyboardKey.Zero)
            assertEquals(digit.toString(), input.getKeyLabel(key(digit)))
            input.onKeyPressed(key(digit))
            expected.append(digit)
            assertEquals(expected.toString(), input.getComposingText())
            assertFalse(input.isMidCharacterInput())
            assertEquals("abc", input.getKeyLabel(key(1)))
        }
        input.onKeyPressed(key(1))
        input.onKeyPressed(key(1))
        assertEquals("0123456789a", input.getComposingText())
    }

    @Test
    fun alphabetTwoTouch_nineOnlyOffersYAndZ() {
        val input = coordinator()
        input.setAlphabetInputMethod(CharacterInputMethod.TWOTOUCH)
        input.cycleInputMode()
        input.onKeyPressed(key(9))
        for (second in listOf(3, 4, 5, 6, 7, 8, 9, 0)) {
            assertEquals("", input.getKeyLabel(key(second)))
            input.onKeyPressed(key(second))
            assertEquals("", input.getComposingText())
        }
        assertEquals("y", input.getKeyLabel(key(1)))
        assertEquals("z", input.getKeyLabel(key(2)))
        input.onKeyPressed(key(1))
        input.onKeyPressed(key(9))
        input.onKeyPressed(key(2))
        assertEquals("yz", input.getComposingText())
    }

    @Test
    fun waitingLabel_returnsNullForUnavailableSecondTouchKeys() {
        assertNull(
            TwoTouchExtensionSupport.waitingLabel(
                row = 1,
                key = KeyboardKey.Digit(4),
                primaryRows = KeyboardMappings.alphabetTwoTouchRows,
                extensionRows = KeyboardMappings.alphabetExtensionRows,
            ),
        )
    }

    @Test
    fun alphabetToggleDigitRow_containsZeroThroughNine() {
        val input = coordinator()
        input.setAlphabetInputMethod(CharacterInputMethod.TOGGLE)
        input.cycleInputMode()
        for (digit in "01234567890") {
            input.onKeyPressed(KeyboardKey.Zero)
            assertEquals("0123456789", input.getKeyLabel(KeyboardKey.Zero))
            assertEquals(digit.toString(), input.getComposingText())
        }
    }

    @Test
    fun waitingLabel_matchesExtensionInputForNineAndZeroRows() {
        assertEquals(
            "１",
            TwoTouchExtensionSupport.waitingLabel(
                row = 9,
                key = KeyboardKey.Digit(6),
                primaryRows = KeyboardMappings.hiraganaTwoTouchRows,
                extensionRows = KeyboardMappings.hiraganaExtensionRows,
            ),
        )
        assertEquals(
            "０",
            TwoTouchExtensionSupport.waitingLabel(
                row = 0,
                key = KeyboardKey.Zero,
                primaryRows = KeyboardMappings.hiraganaTwoTouchRows,
                extensionRows = KeyboardMappings.hiraganaExtensionRows,
            ),
        )
        assertNull(
            TwoTouchExtensionSupport.waitingLabel(
                row = 9,
                key = KeyboardKey.Digit(6),
                primaryRows = KeyboardMappings.alphabetTwoTouchRows,
                extensionRows = KeyboardMappings.alphabetExtensionRows,
                maxPrimarySecondKey = 6,
                preferExtensionOnConflict = true,
            ),
        )
        assertEquals(
            "0",
            TwoTouchExtensionSupport.waitingLabel(
                row = 0,
                key = KeyboardKey.Zero,
                primaryRows = KeyboardMappings.alphabetTwoTouchRows,
                extensionRows = KeyboardMappings.alphabetExtensionRows,
                maxPrimarySecondKey = 6,
                preferExtensionOnConflict = true,
            ),
        )
    }

    @Test
    fun hiraganaExtensionRows_matchSpecifiedAssignments() {
        assertEquals("Ａ", charAt(KeyboardMappings.hiraganaExtensionRows, row = 1, secondKey = 6))
        assertEquals("Ｅ", charAt(KeyboardMappings.hiraganaExtensionRows, row = 1, secondKey = 0))
        assertEquals("Ｚ", charAt(KeyboardMappings.hiraganaExtensionRows, row = 6, secondKey = 6))
        assertEquals("１", charAt(KeyboardMappings.hiraganaExtensionRows, row = 9, secondKey = 6))
        assertEquals("５", charAt(KeyboardMappings.hiraganaExtensionRows, row = 9, secondKey = 0))
        assertEquals("６", charAt(KeyboardMappings.hiraganaExtensionRows, row = 0, secondKey = 6))
        assertEquals("０", charAt(KeyboardMappings.hiraganaExtensionRows, row = 0, secondKey = 0))
        assertEquals("！", charAt(KeyboardMappings.hiraganaExtensionRows, row = 6, secondKey = 7))
        assertEquals("／", charAt(KeyboardMappings.hiraganaExtensionRows, row = 6, secondKey = 0))
        assertEquals("￥", charAt(KeyboardMappings.hiraganaExtensionRows, row = 7, secondKey = 6))
        assertEquals("・", charAt(KeyboardMappings.hiraganaExtensionRows, row = 7, secondKey = 0))
        assertEquals("（", charAt(KeyboardMappings.hiraganaExtensionRows, row = 8, secondKey = 6))
        assertEquals("＄", charAt(KeyboardMappings.hiraganaExtensionRows, row = 8, secondKey = 0))
    }

    @Test
    fun alphabetExtensionRows_useHalfwidthForNonLetterSlots() {
        assertEquals("6", extensionChar(row = 0, secondKey = 6))
        assertEquals("0", extensionChar(row = 0, secondKey = 0))
        assertNull(extensionChar(row = 1, secondKey = 6))
        assertEquals("!", extensionChar(row = 6, secondKey = 7))
        assertEquals("/", extensionChar(row = 6, secondKey = 0))
        assertEquals("¥", extensionChar(row = 7, secondKey = 6))
        assertEquals("&", extensionChar(row = 7, secondKey = 7))
        assertEquals("(", extensionChar(row = 8, secondKey = 6))
        assertEquals(")", extensionChar(row = 8, secondKey = 7))
        assertNull(KeyboardMappings.alphabetExtensionRows[9])
    }

    @Test
    fun appendFromSecondKey_supportsAlphabetRowSixKeyThree() {
        var appended: String? = null
        val appendedResult = TwoTouchExtensionSupport.appendFromSecondKey(
            row = 6,
            key = KeyboardKey.Digit(3),
            primaryRows = KeyboardMappings.alphabetTwoTouchRows,
            extensionRows = KeyboardMappings.alphabetExtensionRows,
            maxPrimarySecondKey = 6,
            preferExtensionOnConflict = true,
            append = { appended = it },
        )

        assertEquals(true, appendedResult)
        assertEquals("r", appended)
    }

    @Test
    fun appendFromSecondKey_supportsAlphabetRowSevenKeySix() {
        var appended: String? = null
        val appendedResult = TwoTouchExtensionSupport.appendFromSecondKey(
            row = 7,
            key = KeyboardKey.Digit(6),
            primaryRows = KeyboardMappings.alphabetTwoTouchRows,
            extensionRows = KeyboardMappings.alphabetExtensionRows,
            maxPrimarySecondKey = 6,
            preferExtensionOnConflict = true,
            append = { appended = it },
        )

        assertEquals(true, appendedResult)
        assertEquals("¥", appended)
    }

    @Test
    fun appendFromSecondKey_supportsZeroAsSecondTouch() {
        var appended: String? = null
        val appendedResult = TwoTouchExtensionSupport.appendFromSecondKey(
            row = 1,
            key = KeyboardKey.Zero,
            primaryRows = KeyboardMappings.hiraganaTwoTouchRows,
            extensionRows = KeyboardMappings.hiraganaExtensionRows,
            append = { appended = it },
        )

        assertEquals(true, appendedResult)
        assertEquals("Ｅ", appended)
    }

    private fun key(number: Int) = if (number == 0) KeyboardKey.Zero else KeyboardKey.Digit(number)

    private fun coordinator() = KeyboardInputCoordinator(object : KeyboardInputCoordinator.Listener {
        override fun onStateChanged() = Unit
        override fun onComposingTextUpdated(composingText: String) = Unit
        override fun onInputModeChanged(mode: InputMode) = Unit
        override fun scheduleToggleAutoCommit(onTimeout: () -> Unit) = Unit
        override fun cancelToggleAutoCommit() = Unit
        override fun requestHideSoftInput() = Unit
    })

    private fun charAt(
        rows: Map<Int, ExtensionSlots>,
        row: Int,
        secondKey: Int,
    ): String? {
        return rows[row]?.get(secondKey)?.toString()
    }

    private fun extensionChar(row: Int, secondKey: Int): String? {
        return charAt(KeyboardMappings.alphabetExtensionRows, row, secondKey)
    }
}
