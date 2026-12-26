package com.example.twotouchkeyboard.candidate

import com.example.mozcengine.ConversionCandidate
import com.example.mozcengine.JapaneseCandidatePrior
import com.example.twotouchkeyboard.ConversionSession
import com.example.twotouchkeyboard.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CandidatePipelineTest {
    private val pipeline = CandidatePipeline(getJapanesePriority = { _, _ -> 0 })

    @Test
    fun completion_usesTheFinalReadingAndKeepsTheCandidateBarIntact() {
        val prior = JapaneseCandidatePrior.parse(
            "ありが\t有難\t0\tadd\nありがとう\tありがとう\t3\nありがとうございます\tありがとうございます\t2",
        )
        val pipeline = CandidatePipeline(
            getJapanesePriority = prior::priorityOf,
            getDictionaryCandidates = { listOf(ConversionCandidate("ありがとう", it)) },
            getAdditionalCandidates = prior::additionalCandidatesFor,
        )
        val ranked = pipeline.prepare(InputMode.HIRAGANA, "ありが", listOf(
            ConversionCandidate("有りが", "ありが"),
            ConversionCandidate("ありがとう", "ありがとう"),
            ConversionCandidate("ありがとうございます", "ありがとうございます"),
        ))

        assertEquals("ありがとうございます", pipeline.completionFor(InputMode.HIRAGANA, "ありが", "ありが", ranked))
        assertEquals(listOf("ありがとう", "有りが", "有難", "ありがとうございます"), ranked.map { it.value })
        assertEquals("ありが", ranked.first().reading)
    }

    @Test
    fun completion_skipsPartialConversionAndNonJapaneseModes() {
        val pipeline = CandidatePipeline(getJapanesePriority = { _, _ -> error("Unexpected lookup") })
        val ranked = listOf(ConversionCandidate("ありがとうございます", "ありがとうございます"))
        assertNull(pipeline.completionFor(InputMode.HIRAGANA, "ありがたく", "ありが", ranked))
        assertNull(pipeline.completionFor(InputMode.ALPHABET, "ありが", "ありが", ranked))
        assertNull(pipeline.completionFor(InputMode.NUMBER, "ありが", "ありが", ranked))
    }

    @Test
    fun japanese_ordersOrdinaryCandidatesThenCompletionsThenShorterReadings() {
        val candidates = listOf(
            ConversionCandidate("漢", "かん"), ConversionCandidate("漢字語", "かんじご"),
            ConversionCandidate("漢字", "かんじ"), ConversionCandidate("感じ", ""),
        )
        assertEquals(
            listOf(candidates[2], candidates[3], candidates[1], candidates[0]),
            pipeline.prepare(InputMode.HIRAGANA, "かんじ", candidates),
        )
    }

    @Test
    fun japanese_fallsBackToInput_onlyWhenCandidatesAreMissing() {
        assertEquals(
            listOf(ConversionCandidate("かんじ", "かんじ")),
            pipeline.prepare(InputMode.HIRAGANA, "かんじ", emptyList()),
        )
        assertEquals(
            listOf(ConversionCandidate("漢", "かん")),
            pipeline.prepare(InputMode.HIRAGANA, "かんじ", listOf(ConversionCandidate("漢", "かん"))),
        )
    }

    @Test
    fun japanese_keepsItteHomophones_withShorterContentReadings() {
        val iku = ConversionCandidate("行って", "いって")
        val literal = ConversionCandidate("いって", "いって")
        val katakana = ConversionCandidate("イッテ", "いって")
        val iu = ConversionCandidate("言って", "いっ")
        val iuVariant = ConversionCandidate("云って", "いっ")
        assertEquals(
            listOf(iku, literal, katakana, iu, iuVariant),
            pipeline.prepare(
                InputMode.HIRAGANA,
                "いって",
                listOf(iku, literal, katakana, iu, iuVariant),
            ),
        )
    }

    @Test
    fun japanese_fullReadingPriorKeepsItteAmongOrdinaryCandidates() {
        val prior = JapaneseCandidatePrior.parse("いって\t言って\t1")
        val pipeline = CandidatePipeline(getJapanesePriority = prior::priorityOf)
        val iu = ConversionCandidate("言って", "いっ")
        val iku = ConversionCandidate("行って", "いって")
        val others = listOf("いって", "一手", "１手", "イッテ", "1手", "逝って", "云って")
            .map { ConversionCandidate(it, "いって") }
        val completion = ConversionCandidate("一定", "いってい")
        val expected = listOf(iu, iku) + others + completion

        // Mozc may return 言って first. The full-reading priority also applies off the first slot.
        for (firstPair in listOf(listOf(iu, iku), listOf(iku, iu))) {
            val raw = firstPair + completion + others
            assertEquals(expected, pipeline.prepare(InputMode.HIRAGANA, "いって", raw))
        }
    }

    @Test
    fun japanese_preservesRegistrationOrderAndEveryDistinctEngineCandidate() {
        val registered = listOf(
            ConversionCandidate("お疲れ様です", "おつか"),
            ConversionCandidate("お疲れ様", "おつか"),
        )
        val prior = JapaneseCandidatePrior.parse("おつかれさま\tお疲れ様\t3")
        val pipeline = CandidatePipeline(
            getJapanesePriority = prior::priorityOf,
            getDictionaryCandidates = { reading -> registered.filter { it.reading == reading } },
        )
        val short = ConversionCandidate("乙", "おつ")
        val completion = ConversionCandidate("お使い", "おつかい")
        val normal = ConversionCandidate("大塚", "おつか")
        val duplicate = ConversionCandidate("お疲れ様", "おつかれさま")
        val raw = listOf(short, completion, duplicate, normal, short)

        assertEquals(
            registered + listOf(normal, completion, short),
            pipeline.prepare(InputMode.HIRAGANA, "おつか", raw),
        )
    }

    @Test
    fun japanese_deduplicatesAfterRanking_andRetainsWinningReading() {
        val candidates = listOf(
            ConversionCandidate("漢字", "かんじご"), ConversionCandidate("感じ", "かんじ"),
            ConversionCandidate("漢字", "かんじ"),
        )
        assertEquals(
            listOf(candidates[1], candidates[2]),
            pipeline.prepare(InputMode.HIRAGANA, "かんじ", candidates),
        )
    }

    @Test
    fun japanese_boostedShortReadingStaysBehindCompletions() {
        val prior = JapaneseCandidatePrior.parse("かん\t漢\t3\nかんじご\t漢字語\t3")
        val pipeline = CandidatePipeline(getJapanesePriority = prior::priorityOf)
        val kanjiGo = ConversionCandidate("漢字語", "かんじご")
        val kan = ConversionCandidate("漢", "かん")
        val kanji = ConversionCandidate("漢字", "かんじ")
        assertEquals(
            listOf(kanji, kanjiGo, kan),
            pipeline.prepare(InputMode.HIRAGANA, "かんじ", listOf(kan, kanjiGo, kanji)),
        )
    }

    @Test
    fun japanese_addsOnlyMissingWordsAfterRegistrationsAndFirstDistinctRankedCandidate() {
        val prior = JapaneseCandidatePrior.parse(
            "こうえん\t講演\t0\tadd\nこうえん\t後援\t2\tadd\nこうえん\t公園\t0\tadd",
        )
        val registered = listOf(ConversionCandidate("公園", "こうえん"), ConversionCandidate("公演", "こうえん"))
        val pipeline = CandidatePipeline(
            getJapanesePriority = prior::priorityOf,
            getDictionaryCandidates = { registered },
            getAdditionalCandidates = prior::additionalCandidatesFor,
        )
        val first = ConversionCandidate("高円", "こうえん")
        val short = ConversionCandidate("校", "こう")
        val completion = ConversionCandidate("公園前", "こうえんまえ")
        val raw = listOf(short, registered.first(), first, completion)

        assertEquals(
            registered + listOf(
                first, ConversionCandidate("講演", "こうえん"), ConversionCandidate("後援", "こうえん"),
                completion, short,
            ),
            pipeline.prepare(InputMode.HIRAGANA, "こうえん", raw),
        )
    }

    @Test
    fun japanese_existingAdditionRetainsItsEngineReadingAndNormalPriorityBoost() {
        val prior = JapaneseCandidatePrior.parse("わいふぁい\tWi-Fi\t2\tadd")
        val pipeline = CandidatePipeline(
            getJapanesePriority = prior::priorityOf,
            getAdditionalCandidates = prior::additionalCandidatesFor,
        )
        val ordinary = listOf("ワイファイ", "わいファイ", "わいふぁい", "ﾜｲﾌｧｲ")
            .map { ConversionCandidate(it, "わいふぁい") }
        val existing = ConversionCandidate("Wi-Fi", "わい")

        assertEquals(
            ordinary.take(2) + existing + ordinary.drop(2),
            pipeline.prepare(InputMode.HIRAGANA, "わいふぁい", ordinary + existing),
        )
    }

    @Test
    fun japanese_addsOnlyForTheExactConversionTargetAndPreservesTheRemainingSuffix() {
        val prior = JapaneseCandidatePrior.parse("ゆーえすびー\tUSB\t0\tadd")
        val pipeline = CandidatePipeline(getAdditionalCandidates = prior::additionalCandidatesFor)
        val composing = "ゆーえすびーを"
        val session = ConversionSession()
        for (text in listOf("ゆーえす", composing)) {
            assertEquals(
                listOf(ConversionCandidate(text, text)),
                pipeline.prepare(InputMode.HIRAGANA, text, emptyList()),
            )
        }

        session.setCandidates(listOf(composing))
        session.activate(composing.length)
        session.moveConversionEnd(-1, composing.length)
        val target = session.getConversionTarget(composing)
        val prepared = pipeline.prepare(InputMode.HIRAGANA, target, emptyList())
        assertEquals(listOf(ConversionCandidate(target, target), ConversionCandidate("USB", target)), prepared)
        session.setCandidates(prepared.map { it.value })
        session.selectNextCandidate()
        assertEquals("USB", session.getSelectedCandidate())
        assertEquals("を", session.getRemainingSuffix(composing))
    }

    @Test
    fun additions_areNeverLookedUpOutsideEnabledHiraganaConversion() {
        val pipeline = CandidatePipeline(getAdditionalCandidates = { error("Unexpected lookup for $it") })
        val raw = listOf(ConversionCandidate("エーアイ", "えーあい"))
        assertEquals(emptyList<ConversionCandidate>(),
            pipeline.prepare(InputMode.HIRAGANA, "えーあい", raw, conversionEnabled = false))
        assertEquals(raw, pipeline.prepare(InputMode.HIRAGANA, "えーあい", raw, CandidateRequestKind.NEXT_INPUT))
        assertEquals(emptyList<ConversionCandidate>(), pipeline.prepare(InputMode.HIRAGANA, "", raw))
        pipeline.prepare(InputMode.ALPHABET, "ai", emptyList())
        pipeline.prepare(InputMode.NUMBER, "12", emptyList())
    }

    @Test
    fun english_selectsCompletions_beforeUsageRanking_andRetainsReadings() {
        val candidates = listOf(
            ConversionCandidate("hel", "hel"), ConversionCandidate("heap", "heap"),
            ConversionCandidate("help", "help"), ConversionCandidate("hello", "hello"),
        )
        val pipeline = CandidatePipeline(getUsageCount = { _, value ->
            when (value) { "heap" -> 100; "hello" -> 5; else -> 0 }
        })
        assertEquals(listOf(candidates[3], candidates[2], candidates[0]),
            pipeline.prepare(InputMode.ALPHABET, "hel", candidates))
    }

    @Test
    fun english_keepsCorrections_withoutExactInputOrDuplicates() {
        val help = ConversionCandidate("help", "help")
        assertEquals(listOf(help), pipeline.prepare(InputMode.ALPHABET, "hlep", listOf(
            ConversionCandidate("hlep", "hlep"), help, help, ConversionCandidate("変換"),
        )))
    }

    @Test
    fun english_fallsBackUsingOriginalCase_andRejectsInvalidInput() {
        assertEquals(listOf(ConversionCandidate("Hel", "Hel")),
            pipeline.prepare(InputMode.ALPHABET, "Hel", emptyList()))
        assertEquals(emptyList<ConversionCandidate>(),
            pipeline.prepare(InputMode.ALPHABET, "あ", emptyList()))
    }

    @Test
    fun nextInput_keepsShortCandidatesAndEngineOrder_withoutApplyingRankers() {
        val pipeline = CandidatePipeline(
            getUsageCount = { _, _ -> error("No usage ranking for next input") },
            getJapanesePriority = { _, _ -> error("No reading ranking for next input") },
        )
        val candidates = listOf(ConversionCandidate("を", "を"), ConversionCandidate("が", "が"))
        assertEquals(candidates, pipeline.prepare(InputMode.HIRAGANA, "かんじ", candidates, CandidateRequestKind.NEXT_INPUT))
        assertEquals(emptyList<ConversionCandidate>(),
            pipeline.prepare(InputMode.HIRAGANA, "かんじ", emptyList(), CandidateRequestKind.NEXT_INPUT))
    }

    @Test
    fun conversionWithEmptyInput_hasNoFallback_inAnyMode() {
        for (mode in InputMode.entries) {
            assertEquals(emptyList<ConversionCandidate>(), pipeline.prepare(mode, "", emptyList()))
        }
    }

    @Test
    fun number_preservesCandidates_andFallsBackOnlyWhenEmpty() {
        val candidates = listOf(ConversionCandidate("１２", "12"), ConversionCandidate("12", "12"))
        assertEquals(candidates, pipeline.prepare(InputMode.NUMBER, "12", candidates))
        assertEquals(listOf(ConversionCandidate("12", "12")), pipeline.prepare(InputMode.NUMBER, "12", emptyList()))
    }
}
