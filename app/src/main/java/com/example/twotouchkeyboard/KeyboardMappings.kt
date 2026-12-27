package com.example.twotouchkeyboard

/**
 * 2タッチ入力の拡張キー（第2タッチ: 6–9, 0）の文字割り当て。
 *
 * 第1タッチが 0 のときは [KeyboardKey.Zero] を、第2タッチが 0 のときはキー番号 0 で参照する。
 */

/** 第2タッチキー (6,7,8,9,0) → 文字 */
typealias ExtensionSlots = Map<Int, Char>

enum class HiraganaAlphanumericWidth {
    FULL_WIDTH,
    HALF_WIDTH,
    HALF_WIDTH_DIGITS_ONLY,
}

object KeyboardMappings {
    val hiraganaRows: Map<Int, String> = mapOf(
        0 to "わをん",
        1 to "あいうえお",
        2 to "かきくけこ",
        3 to "さしすせそ",
        4 to "たちつてと",
        5 to "なにぬねの",
        6 to "はひふへほ",
        7 to "まみむめも",
        8 to "やゆよ",
        9 to "らりるれろ",
    )

    /** ケータイ打ちの巡回順はそのままに、2タッチの空き4枠に小書きかなを追加する。 */
    val hiraganaTwoTouchRows: Map<Int, String> = hiraganaRows + mapOf(
        8 to (hiraganaRows.getValue(8) + "ゃゅ"),
        0 to (hiraganaRows.getValue(0) + "ょっ"),
    )

    val alphabetRows: Map<Int, String> = mapOf(
        1 to "abc",
        2 to "def",
        3 to "ghi",
        4 to "jkl",
        5 to "mno",
        6 to "pqr",
        7 to "stu",
        8 to "vwx",
        9 to "yz",
    )

    /** 英字2タッチの0行は、拡張キーの「67890」と合わせて2打目の数字を入力する。 */
    val alphabetTwoTouchRows: Map<Int, String> = alphabetRows + (0 to "12345")

    const val symbolRow: String = "、。？！・"

    val hiraganaRowHeadLabels: Map<Int, String> = hiraganaRows.mapValues { (_, chars) ->
        chars.first().toString()
    }

    val alphabetRowHeadLabels: Map<Int, String> = alphabetRows.mapValues { (_, chars) ->
        chars.first().toString()
    }

    val hiraganaExtensionRows: Map<Int, ExtensionSlots> = mapOf(
        1 to extensionRow("ＡＢＣＤＥ"),
        2 to extensionRow("ＦＧＨＩＪ"),
        3 to extensionRow("ＫＬＭＮＯ"),
        4 to extensionRow("ＰＱＲＳＴ"),
        5 to extensionRow("ＵＶＷＸＹ"),
        6 to extensionRow("Ｚ！？ー／"),
        7 to extensionRow("￥＆、。・"),
        8 to extensionRow("（）＊＃＄"),
        9 to extensionRow("１２３４５"),
        0 to extensionRow("６７８９０"),
    )

    // 全角の割り当てから起動時に作り、記号や長音はどの設定でも維持する。
    private val hiraganaExtensionsByWidth = HiraganaAlphanumericWidth.entries.associateWith { width ->
        if (width == HiraganaAlphanumericWidth.FULL_WIDTH) return@associateWith hiraganaExtensionRows
        hiraganaExtensionRows.mapValues { (_, slots) ->
            slots.mapValues { (_, char) ->
                when {
                    char in '０'..'９' -> '0' + (char - '０')
                    width == HiraganaAlphanumericWidth.HALF_WIDTH && char in 'Ａ'..'Ｚ' -> 'A' + (char - 'Ａ')
                    else -> char
                }
            }
        }
    }

    fun hiraganaExtensionRowsFor(width: HiraganaAlphanumericWidth): Map<Int, ExtensionSlots> =
        hiraganaExtensionsByWidth.getValue(width)

    val alphabetExtensionRows: Map<Int, ExtensionSlots> = mapOf(
        0 to extensionRow("67890"),
        6 to extensionSlots(7 to '!', 8 to '?', 9 to '-', 0 to '/'),
        7 to extensionSlots(6 to '¥', 7 to '&', 8 to ',', 9 to '.', 0 to '・'),
        8 to extensionSlots(6 to '(', 7 to ')', 8 to '*', 9 to '#', 0 to '$'),
    )

    /** 英字トグル入力の 0 キー用数字列 */
    const val alphabetToggleDigitRow: String = "0123456789"

    fun alphabetTwoTouchIdleLabel(row: Int): String? {
        return alphabetRows[row]
    }

    fun secondKeyNumber(key: KeyboardKey): Int? {
        return when (key) {
            is KeyboardKey.Digit -> key.number
            KeyboardKey.Zero -> 0
            else -> null
        }
    }

    fun isExtensionSecondKey(secondKey: Int): Boolean {
        return secondKey in 6..9 || secondKey == 0
    }

    private fun extensionRow(chars: String): ExtensionSlots {
        require(chars.length == 5) { "Extension row must contain exactly 5 characters." }
        return mapOf(
            6 to chars[0],
            7 to chars[1],
            8 to chars[2],
            9 to chars[3],
            0 to chars[4],
        )
    }

    private fun extensionSlots(vararg pairs: Pair<Int, Char>): ExtensionSlots {
        return pairs.toMap()
    }
}
