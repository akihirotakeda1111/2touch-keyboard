package com.example.twotouchkeyboard

/**
 * 変換候補の表示・選択状態を管理する。
 *
 * - 入力中: 候補はプレビュー表示のみ
 * - 変換モード: 変換キーで候補を巡回、←→ で変換範囲（部分変換）を調整
 * - 確定: 確定キーまたは候補バーから選択
 */
class ConversionSession {

    private var candidates: List<String> = emptyList()
    private var characterTypeCandidates: List<String>? = null
    private var selectedIndex: Int = 0
    private var active: Boolean = false
    private var conversionEnd: Int = 0
    var completion: String? = null
        private set

    val isActive: Boolean
        get() = active && getCandidates().isNotEmpty()

    val isCharacterTypeConversion: Boolean
        get() = characterTypeCandidates != null

    fun getCandidates(): List<String> = characterTypeCandidates ?: candidates

    fun getSelectedIndex(): Int = selectedIndex

    fun getSelectedCandidate(): String? = getCandidates().getOrNull(selectedIndex)

    fun getConversionEnd(): Int = conversionEnd

    fun isPartialConversion(composingLength: Int): Boolean {
        return conversionEnd in 1 until composingLength
    }

    fun getConversionTarget(composing: String): String {
        if (composing.isEmpty()) return ""
        val end = conversionEnd.coerceIn(1, composing.length)
        return composing.substring(0, end)
    }

    fun getRemainingSuffix(composing: String): String {
        if (composing.isEmpty()) return ""
        val end = conversionEnd.coerceIn(0, composing.length)
        return composing.substring(end)
    }

    fun setCandidates(newCandidates: List<String>, completion: String? = null) {
        candidates = newCandidates
        this.completion = completion
        // 長押し後に届いた通常候補は、文字種変換を解除したときに表示する。
        if (isCharacterTypeConversion) return
        if (selectedIndex >= candidates.size) {
            selectedIndex = 0
        }
        if (candidates.isEmpty()) {
            active = false
        }
    }

    fun dismissCompletion() {
        completion = null
    }

    fun activate(composingLength: Int) {
        if (getCandidates().isNotEmpty()) {
            active = true
            selectedIndex = 0
            conversionEnd = composingLength.coerceAtLeast(1)
        }
    }

    fun activateCharacterTypes(composing: String): Boolean {
        val variants = CharacterTypeConversion.candidatesFor(composing)
        if (variants.size < 2) return false
        characterTypeCandidates = variants
        activate(composing.length)
        return true
    }

    fun deactivate() {
        characterTypeCandidates = null
        selectedIndex = 0
        active = false
    }

    fun clear() {
        candidates = emptyList()
        completion = null
        deactivate()
        conversionEnd = 0
    }

    fun resetConversionEnd(length: Int) {
        conversionEnd = length.coerceAtLeast(0)
    }

    fun moveConversionEnd(delta: Int, composingLength: Int) {
        if (composingLength <= 0) {
            conversionEnd = 0
            return
        }
        conversionEnd = (conversionEnd + delta).coerceIn(1, composingLength)
        selectedIndex = 0
    }

    fun selectNextCandidate() {
        val size = getCandidates().size
        if (size == 0) return
        selectedIndex = (selectedIndex + 1) % size
    }
}
