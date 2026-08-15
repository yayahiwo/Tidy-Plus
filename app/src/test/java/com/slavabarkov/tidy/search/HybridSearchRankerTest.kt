package com.slavabarkov.tidy.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridSearchRankerTest {
    @Test
    fun exactOcrPhraseOutranksStrongerVisualOnlyMatch() {
        val results = HybridSearchRanker.rank(
            query = "eternal recurrence",
            searchEmbedding = floatArrayOf(1f, 0f),
            images = listOf(
                SearchableImage(1, floatArrayOf(1f, 0f), null),
                SearchableImage(
                    2,
                    floatArrayOf(-1f, 0f),
                    "Nietzsche describes eternal recurrence as a test.",
                ),
            ),
        )

        assertEquals(listOf(2L, 1L), results)
    }

    @Test
    fun noOcrMatchPreservesVisualOrdering() {
        val results = HybridSearchRanker.rank(
            query = "black cat",
            searchEmbedding = floatArrayOf(1f, 0f),
            images = listOf(
                SearchableImage(1, floatArrayOf(0.2f, 0f), "a philosophy quotation"),
                SearchableImage(2, floatArrayOf(0.9f, 0f), null),
                SearchableImage(3, floatArrayOf(0.5f, 0f), "ethics and politics"),
            ),
        )

        assertEquals(listOf(2L, 3L, 1L), results)
    }

    @Test
    fun normalizationHandlesUnicodeAndKeepsNumbersContiguous() {
        assertEquals("café 786", HybridSearchRanker.normalize("ＣＡＦÉ—786"))
        assertTrue(
            HybridSearchRanker.scoreOcr("786", setOf("786"), "Reference number: 786") > 0f
        )
        assertEquals(
            0f,
            HybridSearchRanker.scoreOcr("786", setOf("786"), "Numbers 7 8 6"),
        )
    }

    @Test
    fun compoundOcrMatchesCanPassTheVisualThreshold() {
        val results = HybridSearchRanker.rankCompound(
            queries = listOf("eternal", "recurrence"),
            searchEmbeddings = listOf(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f)),
            images = listOf(
                SearchableImage(1, floatArrayOf(0.9f, 0f), null),
                SearchableImage(2, floatArrayOf(-0.5f, 0f), "The eternal recurrence"),
                SearchableImage(3, floatArrayOf(-0.5f, 0f), "Only eternal appears"),
            ),
            minVisualSimilarity = 0.2f,
        )

        assertEquals(listOf(2L, 1L), results)
    }

    @Test
    fun compoundSearchWithoutOcrPreservesVisualThresholdAndOrdering() {
        val results = HybridSearchRanker.rankCompound(
            queries = listOf("cat", "sleeping"),
            searchEmbeddings = listOf(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f)),
            images = listOf(
                SearchableImage(1, floatArrayOf(0.4f, 0f), null),
                SearchableImage(2, floatArrayOf(0.8f, 0f), null),
                SearchableImage(3, floatArrayOf(0.1f, 0f), null),
            ),
            minVisualSimilarity = 0.2f,
        )

        assertEquals(listOf(2L, 1L), results)
    }

    @Test
    fun normalizationPreservesCombiningMarks() {
        assertEquals("हिंदी भाषा", HybridSearchRanker.normalize("हिंदी—भाषा"))
        assertEquals("ภาษาไทย", HybridSearchRanker.normalize("ภาษาไทย"))
    }

    @Test
    fun matchesQueriesInsideScriptsThatDoNotConsistentlyUseSpaces() {
        assertEquals(
            1f,
            HybridSearchRanker.scoreOcr("永恒轮回", setOf("永恒轮回"), "关于永恒轮回的哲学"),
        )
        assertEquals(
            1f,
            HybridSearchRanker.scoreOcr("ภาษาไทย", setOf("ภาษาไทย"), "ค้นหาข้อความภาษาไทยได้"),
        )
    }

    @Test
    fun partialTokenCoverageGetsAUsefulScore() {
        val score = HybridSearchRanker.scoreOcr(
            normalizedQuery = "nietzsche ressentiment morality",
            queryTokens = setOf("nietzsche", "ressentiment", "morality"),
            rawOcrText = "A note on Nietzsche and morality",
        )

        assertTrue(score > 0.5f)
        assertTrue(score < 1f)
    }
}
