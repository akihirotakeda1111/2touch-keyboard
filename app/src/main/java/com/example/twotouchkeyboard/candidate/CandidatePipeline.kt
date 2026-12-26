package com.example.twotouchkeyboard.candidate

import com.example.mozcengine.AlphabetPredictionSupport
import com.example.mozcengine.ConversionCandidate
import com.example.mozcengine.HiraganaPredictionSupport
import com.example.mozcengine.JapaneseCandidatePrior
import com.example.twotouchkeyboard.InputMode

enum class CandidateRequestKind { CONVERSION, NEXT_INPUT }

/** The single entry point for deciding which candidates to display and in what order. */
class CandidatePipeline(
    private val getUsageCount: (String, String) -> Int = { _, _ -> 0 },
    private val getJapanesePriority: (String, String) -> Int = { reading, value ->
        JapaneseCandidatePrior.current().priorityOf(reading, value)
    },
    private val getDictionaryCandidates: (String) -> List<ConversionCandidate> = { emptyList() },
    private val getAdditionalCandidates: (String) -> List<ConversionCandidate> = { reading ->
        JapaneseCandidatePrior.current().additionalCandidatesFor(reading)
    },
) {
    fun prepare(
        mode: InputMode,
        input: String,
        candidates: List<ConversionCandidate>,
        kind: CandidateRequestKind = CandidateRequestKind.CONVERSION,
        conversionEnabled: Boolean = true,
    ): List<ConversionCandidate> {
        if (!conversionEnabled) return emptyList()
        // Zero-query suggestions retain engine order and never fall back to composing text.
        if (kind == CandidateRequestKind.NEXT_INPUT) return candidates
        if (input.isEmpty()) return emptyList()

        return when (mode) {
            InputMode.HIRAGANA -> prepareJapanese(input, candidates)
            InputMode.ALPHABET -> {
                val byValue = candidates.groupBy { it.value }
                val prepared = AlphabetPredictionSupport.prepareEnglishCandidates(
                    candidates.map { it.value }, input,
                ).map { value -> byValue[value]?.first() ?: ConversionCandidate(value, input) }
                CandidateRanker.rankByUsage(input, prepared, getUsageCount)
            }
            InputMode.NUMBER -> candidates.ifEmpty { listOf(ConversionCandidate(input, input)) }
        }
    }

    /** 通常の候補を並べ終えた後、全文を入力中のときだけ吹き出しに併記する。 */
    fun completionFor(
        mode: InputMode,
        composing: String,
        target: String,
        ranked: List<ConversionCandidate>,
    ): String? {
        if (mode != InputMode.HIRAGANA || target != composing) return null
        return HiraganaPredictionSupport.completionFor(ranked, target, getJapanesePriority)?.value
    }

    private fun prepareJapanese(
        input: String,
        candidates: List<ConversionCandidate>,
    ): List<ConversionCandidate> {
        val ranked = HiraganaPredictionSupport.rankEligibleCandidates(candidates, input, getJapanesePriority)
        val result = mutableListOf<ConversionCandidate>()
        val seen = HashSet<String>()
        getDictionaryCandidates(input).filterTo(result) { seen.add(it.value) }
        val registeredCount = result.size
        ranked.filterTo(result) { seen.add(it.value) }
        if (result.isEmpty()) {
            result.add(ConversionCandidate(input, input))
            seen.add(input)
        }

        // Keep registered words and the first distinct engine candidate ahead of additions.
        // An existing match keeps its original rank and reading, even when it is far down the list.
        val additions = getAdditionalCandidates(input)
        if (additions.isNotEmpty()) {
            val missing = additions.filter { seen.add(it.value) }
            result.addAll(minOf(registeredCount + 1, result.size), missing)
        }
        return result
    }
}
