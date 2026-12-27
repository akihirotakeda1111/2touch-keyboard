package com.example.twotouchkeyboard

import java.text.Normalizer

/** 未確定文字の表記だけを変える。記号やほかの文字種を巻き込まないよう、全文の正規化はしない。 */
internal object CharacterTypeConversion {
    // 半角カナと濁点・半濁点の組から、ガ→ｶﾞ、パ→ﾊﾟ、ヴ→ｳﾞ などの逆引き表を作る。
    private val halfWidthKana = buildMap {
        for (kana in 'ｦ'..'ﾝ') {
            for (mark in listOf("", "ﾞ", "ﾟ")) {
                val half = "$kana$mark"
                val full = Normalizer.normalize(half, Normalizer.Form.NFKC).singleOrNull() ?: continue
                put(full, half)
            }
        }
    }

    fun candidatesFor(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val variants = linkedSetOf(text)
        val katakana = text.mapCharacters { char ->
            if (char in 'ぁ'..'ゖ') 'ァ' + (char - 'ぁ') else char
        }
        variants += katakana
        variants += buildString {
            for (char in katakana) {
                val half = halfWidthKana[char]
                if (half != null) append(half) else append(char)
            }
        }
        variants += text.mapCharacters { char ->
            if (char.isFullWidthAlphanumeric()) char - WIDTH_OFFSET else char
        }
        variants += text.mapCharacters { char ->
            if (char.isAsciiAlphanumeric()) char + WIDTH_OFFSET else char
        }
        variants += text.mapCharacters { char ->
            if (char in 'a'..'z' || char in 'ａ'..'ｚ') char.uppercaseChar() else char
        }
        variants += text.mapCharacters { char ->
            if (char in 'A'..'Z' || char in 'Ａ'..'Ｚ') char.lowercaseChar() else char
        }
        return variants.toList()
    }

    private const val WIDTH_OFFSET = 0xFEE0

    private fun Char.isFullWidthAlphanumeric() = this in 'Ａ'..'Ｚ' || this in 'ａ'..'ｚ' || this in '０'..'９'
    private fun Char.isAsciiAlphanumeric() = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9'

    private inline fun String.mapCharacters(transform: (Char) -> Char) =
        buildString(length) { for (char in this@mapCharacters) append(transform(char)) }
}
