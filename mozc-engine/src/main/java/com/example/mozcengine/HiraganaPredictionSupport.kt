package com.example.mozcengine

/**
 * CandidatePipeline から呼ぶ、日本語候補の並べ替え。
 *
 * 通常の変換、入力の続きを補う候補、その他の順に並べ、読みの長さでは除外しない。
 * 各グループ内で取得順を基準に一般優先度で最大3枠前進させ、同じ表記は最後にまとめる。
 */
object HiraganaPredictionSupport {

    /**
     * 通常候補の順位と読みを保ったまま、並べ替え・重複排除後の先頭の補完だけを判定する。
     * 優先度のない先頭候補を飛ばして、別の補完を提案することはしない。
     */
    fun completionFor(
        candidates: List<ConversionCandidate>,
        input: String,
        getPriority: (reading: String, candidate: String) -> Int,
    ): ConversionCandidate? {
        if (characterCount(input) < 3) return null
        val first = candidates.firstOrNull { candidate ->
            candidate.extendsReading(input) &&
                !candidate.matchesFullInput(input, getPriority(input, candidate.value))
        } ?: return null
        return first.takeIf { getPriority(it.reading, it.value) in 1..JapaneseCandidatePrior.MAX_PRIORITY }
    }

    fun rankEligibleCandidates(
        candidates: List<ConversionCandidate>,
        input: String,
        getPriority: (reading: String, candidate: String) -> Int = NO_PRIORITY,
    ): List<ConversionCandidate> {
        if (input.isEmpty() || candidates.size <= 1) return candidates

        val inputLength = characterCount(input)
        val groupCounters = IntArray(Group.entries.size)
        return candidates
            .mapIndexed { index, candidate ->
                val reading = candidate.reading.ifEmpty { input }
                val readingLength = characterCount(reading)
                val inputPriority = getPriority(input, candidate.value)
                val group = when {
                    readingLength == inputLength || candidate.matchesFullInput(input, inputPriority) ->
                        Group.CONVERSION
                    // 「きょうは」→「今日は」のように読みの残りが表記にある場合は先頭候補だけを優先。
                    index == 0 && readingLength < inputLength && input.startsWith(reading) &&
                        candidate.value.endsWith(input.substring(reading.length)) -> Group.CONVERSION
                    candidate.extendsReading(input) -> Group.COMPLETION
                    else -> Group.OTHER
                }
                val groupOriginalRank = groupCounters[group.ordinal]++
                val priority = if (inputPriority > 0 || reading == input) {
                    inputPriority
                } else {
                    getPriority(reading, candidate.value)
                }.coerceIn(JapaneseCandidatePrior.MIN_PRIORITY, JapaneseCandidatePrior.MAX_PRIORITY)
                RankedCandidate(
                    originalIndex = index,
                    value = candidate,
                    group = group,
                    adjustedRank = groupOriginalRank - priority,
                    priority = priority,
                )
            }
            .sortedWith(
                compareBy<RankedCandidate> { it.group }
                    .thenBy { it.adjustedRank }
                    .thenByDescending { it.priority }
                    .thenBy { it.originalIndex },
            )
            .map { it.value }
            .distinctBy { it.value }
    }

    // Mozc の content_key は「言って」に対して「いっ」だけを返すことがある。
    private fun ConversionCandidate.matchesFullInput(input: String, inputPriority: Int): Boolean =
        value == input || inputPriority > 0

    private fun ConversionCandidate.extendsReading(input: String): Boolean =
        reading.length > input.length && reading.startsWith(input)

    private fun characterCount(text: String): Int = text.codePointCount(0, text.length)

    private enum class Group { CONVERSION, COMPLETION, OTHER }

    private data class RankedCandidate(
        val originalIndex: Int,
        val value: ConversionCandidate,
        val group: Group,
        val adjustedRank: Int,
        val priority: Int,
    )

    private val NO_PRIORITY: (String, String) -> Int = { _, _ -> 0 }
}
