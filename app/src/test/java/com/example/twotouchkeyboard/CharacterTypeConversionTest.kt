package com.example.twotouchkeyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterTypeConversionTest {
    @Test
    fun kana_preservesSmallKanaVoicingAndLongVowels() {
        assertEquals(
            listOf("がっこう", "ガッコウ", "ｶﾞｯｺｳ"),
            CharacterTypeConversion.candidatesFor("がっこう"),
        )
        assertEquals(
            listOf("ゔぃーなす・きゃんぷ！", "ヴィーナス・キャンプ！", "ｳﾞｨｰﾅｽ・ｷｬﾝﾌﾟ！"),
            CharacterTypeConversion.candidatesFor("ゔぃーなす・きゃんぷ！"),
        )
    }

    @Test
    fun alphanumerics_changeOnePropertyAtATimeWithoutDuplicates() {
        assertEquals(
            listOf("Abc123", "Ａｂｃ１２３", "ABC123", "abc123"),
            CharacterTypeConversion.candidatesFor("Abc123"),
        )
        assertEquals(
            listOf("ＡＢＣ１２３", "ABC123", "ａｂｃ１２３"),
            CharacterTypeConversion.candidatesFor("ＡＢＣ１２３"),
        )
        assertEquals(listOf("０12", "012", "０１２"), CharacterTypeConversion.candidatesFor("０12"))
    }

    @Test
    fun mixedText_preservesSymbolsAndUnrelatedUnicode() {
        assertEquals(
            listOf("ぱＡ1-＃①👍", "パＡ1-＃①👍", "ﾊﾟＡ1-＃①👍", "ぱA1-＃①👍", "ぱＡ１-＃①👍", "ぱａ1-＃①👍"),
            CharacterTypeConversion.candidatesFor("ぱＡ1-＃①👍"),
        )
        assertEquals(emptyList<String>(), CharacterTypeConversion.candidatesFor(""))
    }
}
