package com.slavabarkov.tidy.search

import com.slavabarkov.tidy.dot
import java.text.Normalizer
import java.util.Locale

/** A searchable image and the locally derived data needed for ranking. */
data class SearchableImage(
    val id: Long,
    val embedding: FloatArray,
    val ocrText: String?,
)

/** Combines CLIP similarity with deterministic, fully local OCR matches. */
object HybridSearchRanker {
    fun rank(
        query: String,
        searchEmbedding: FloatArray,
        images: List<SearchableImage>,
    ): List<Long> {
        val normalizedQuery = normalize(query)
        val queryTokens = tokens(normalizedQuery)
        val scored = images.mapIndexed { index, image ->
            ScoredImage(
                id = image.id,
                originalIndex = index,
                visualScore = searchEmbedding.dot(image.embedding),
                ocrScore = scoreOcr(normalizedQuery, queryTokens, image.ocrText),
            )
        }
        return rankScored(scored)
    }

    /**
     * Preserves TIDY Plus's compound-token AND threshold while allowing an OCR match to rescue a
     * token whose visual CLIP score is below that threshold.
     */
    fun rankCompound(
        queries: List<String>,
        searchEmbeddings: List<FloatArray>,
        images: List<SearchableImage>,
        minVisualSimilarity: Float?,
        shouldContinue: () -> Boolean = { true },
    ): List<Long> {
        require(queries.size == searchEmbeddings.size)
        if (queries.isEmpty()) return emptyList()

        val normalizedQueries = queries.map(::normalize)
        val tokenSets = normalizedQueries.map(::tokens)
        val joinedQuery = normalize(queries.joinToString(" "))
        val joinedTokens = tokens(joinedQuery)
        val scored = images.mapIndexedNotNull { index, image ->
            if (!shouldContinue()) return emptyList()
            val visualScores = searchEmbeddings.map { it.dot(image.embedding) }
            val ocrScores = normalizedQueries.indices.map { queryIndex ->
                scoreOcr(normalizedQueries[queryIndex], tokenSets[queryIndex], image.ocrText)
            }
            val passes = visualScores.indices.all { scoreIndex ->
                minVisualSimilarity == null ||
                    visualScores[scoreIndex] >= minVisualSimilarity ||
                    ocrScores[scoreIndex] > 0f
            }
            if (!passes) return@mapIndexedNotNull null

            val visualScore = visualScores.average().toFloat()
            val perQueryOcrScore = ocrScores.average().toFloat()
            val joinedOcrScore = scoreOcr(joinedQuery, joinedTokens, image.ocrText)
            ScoredImage(
                id = image.id,
                originalIndex = index,
                visualScore = visualScore,
                ocrScore = maxOf(perQueryOcrScore, joinedOcrScore),
            )
        }
        return rankScored(scored)
    }

    fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .replace(NON_ALPHANUMERIC, " ")
        .trim()
        .replace(MULTIPLE_SPACES, " ")

    internal fun scoreOcr(
        normalizedQuery: String,
        queryTokens: Set<String>,
        rawOcrText: String?,
    ): Float {
        if (normalizedQuery.isBlank() || queryTokens.isEmpty() || rawOcrText.isNullOrBlank()) {
            return 0f
        }
        val normalizedOcr = normalize(rawOcrText)
        if (" $normalizedOcr ".contains(" $normalizedQuery ")) return 1f
        if (usesNonDelimitedScript(normalizedQuery) && normalizedOcr.contains(normalizedQuery)) {
            return 1f
        }

        val ocrTokens = tokens(normalizedOcr)
        val matched = queryTokens.count { it in ocrTokens }
        return if (matched == 0) 0f else PARTIAL_MATCH_WEIGHT * matched / queryTokens.size
    }

    private fun usesNonDelimitedScript(value: String): Boolean = value.any { character ->
        when (Character.UnicodeScript.of(character.code)) {
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HANGUL,
            Character.UnicodeScript.THAI,
            Character.UnicodeScript.MYANMAR -> true
            else -> false
        }
    }

    private fun rankScored(scored: List<ScoredImage>): List<Long> {
        if (scored.none { it.ocrScore > 0f }) {
            return scored.sortedWith(
                compareByDescending<ScoredImage> { it.visualScore }.thenBy { it.originalIndex }
            ).map { it.id }
        }

        return scored.sortedWith(
            compareByDescending<ScoredImage> {
                val normalizedVisual = ((it.visualScore + 1f) / 2f).coerceIn(0f, 1f)
                VISUAL_WEIGHT * normalizedVisual + OCR_WEIGHT * it.ocrScore
            }.thenByDescending { it.ocrScore }
                .thenByDescending { it.visualScore }
                .thenBy { it.originalIndex }
        ).map { it.id }
    }

    private fun tokens(normalized: String): Set<String> =
        normalized.split(' ').filter { it.isNotBlank() }.toSet()

    private data class ScoredImage(
        val id: Long,
        val originalIndex: Int,
        val visualScore: Float,
        val ocrScore: Float,
    )

    private val NON_ALPHANUMERIC = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    private val MULTIPLE_SPACES = Regex("\\s+")
    private const val VISUAL_WEIGHT = 0.35f
    private const val OCR_WEIGHT = 0.65f
    private const val PARTIAL_MATCH_WEIGHT = 0.8f
}
