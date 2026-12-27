package com.example.twotouchkeyboard.input

import android.icu.text.BreakIterator
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import java.util.Locale

// 長押し中も入力欄全体を読み出さず、カーソル直前の範囲だけを調べる。
private const val DELETION_CONTEXT_LENGTH = 64

internal fun String.lastGraphemeStart(): Int {
    if (length <= 1) return 0
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(this)
    return iterator.preceding(length)
}

internal fun InputConnection.deletePreviousCharacter(readContext: Boolean) {
    val before = if (readContext) getTextBeforeCursor(DELETION_CONTEXT_LENGTH, 0)?.toString() else null
    if (!before.isNullOrEmpty()) {
        val start = before.lastGraphemeStart()
        if (!before[start].isLowSurrogate() && !before.last().isHighSurrogate()) {
            deleteSurroundingText(before.length - start, 0)
            return
        }
    }

    // パスワード欄や前方の文字を取得できない入力先でもサロゲートペアを分割しない。
    if (!deleteSurroundingTextInCodePoints(1, 0)) {
        sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
    }
}
