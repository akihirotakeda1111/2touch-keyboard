package com.example.twotouchkeyboard.input

import com.example.twotouchkeyboard.ExtensionSlots
import com.example.twotouchkeyboard.HiraganaAlphanumericWidth
import com.example.twotouchkeyboard.KeyboardKey
import com.example.twotouchkeyboard.KeyboardMappings

class HiraganaTwoTouchProcessor(
    host: InputProcessorHost,
    private val getAlphanumericWidth: () -> HiraganaAlphanumericWidth = { HiraganaAlphanumericWidth.FULL_WIDTH },
) : BaseInputProcessor(host) {

    enum class State { IDLE, WAITING_VOWEL }

    private data class ActiveRow(
        val number: Int,
        val extensions: Map<Int, ExtensionSlots>,
    )

    private var activeRow: ActiveRow? = null
    val state: State get() = if (activeRow == null) State.IDLE else State.WAITING_VOWEL

    override fun onKeyPressed(key: KeyboardKey) {
        val row = activeRow
        if (row == null) {
            val number = when (key) {
                is KeyboardKey.Digit -> key.number.takeIf { it in 1..9 } ?: return
                KeyboardKey.Zero -> 0
                else -> return
            }
            // 設定変更や画面回転を挟んでも、2打目は表示した文字幅で入力する。
            activeRow = ActiveRow(number, KeyboardMappings.hiraganaExtensionRowsFor(getAlphanumericWidth()))
        } else {
            val appended = TwoTouchExtensionSupport.appendFromSecondKey(
                row = row.number,
                key = key,
                primaryRows = KeyboardMappings.hiraganaTwoTouchRows,
                extensionRows = row.extensions,
                append = host::appendConfirmedCharacter,
            )
            if (!appended) return
            activeRow = null
        }
        host.onProcessorStateChanged()
    }

    override fun getKeyLabel(key: KeyboardKey): String {
        val row = activeRow
        if (row != null && (key is KeyboardKey.Digit || key == KeyboardKey.Zero)) {
            return TwoTouchExtensionSupport.waitingLabel(
                row = row.number,
                key = key,
                primaryRows = KeyboardMappings.hiraganaTwoTouchRows,
                extensionRows = row.extensions,
            ).orEmpty()
        }
        return when (key) {
            is KeyboardKey.Digit -> KeyboardMappings.hiraganaRowHeadLabels[key.number] ?: key.number.toString()
            KeyboardKey.Zero -> KeyboardMappings.hiraganaRowHeadLabels.getValue(0)
            KeyboardKey.Star -> MODE_LABEL
            else -> super.getKeyLabel(key)
        }
    }

    override fun hasPartialTwoTouchInput(): Boolean = state == State.WAITING_VOWEL

    override fun resetPartialInput() {
        super.resetPartialInput()
        activeRow = null
        host.onProcessorStateChanged()
    }

    companion object {
        private const val MODE_LABEL = "あ"
    }
}
