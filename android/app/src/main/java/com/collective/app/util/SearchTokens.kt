package com.collective.app.util

/**
 * Firestore has no text search, so each service stores a `searchTokens`
 * array, and a search is one indexed `array-contains` query answered by
 * Firestore over the whole collection.
 *
 * What's indexed (each token stored twice - under "all:" and under the
 * service's category, e.g. "tech:lapt" - so a category chip plus a search is
 * still a single query):
 *   - the title, the provider's name and the category: every fragment of
 *     2+ letters, so "top" finds "Laptop" and "dleb" finds "Naledi";
 *   - the description: word beginnings only ("calc" finds "calculus"), which
 *     keeps long descriptions from bloating the index.
 *
 * backend/src/utils/searchTokens.ts builds the same tokens for seeded and
 * back-filled data; keep the two in step.
 *
 * Reference: https://firebase.google.com/docs/firestore/query-data/queries#array_membership
 */
object SearchTokens {
    const val ALL = "all"
    private const val MIN_LENGTH = 2
    private const val MAX_LENGTH = 15
    private const val MAX_DESCRIPTION_WORDS = 30
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    fun words(text: String): List<String> =
        text.lowercase().split(SEPARATORS).filter { it.length >= MIN_LENGTH }.distinct()

    private fun fragments(word: String): List<String> =
        (0..word.length - MIN_LENGTH).flatMap { start ->
            (start + MIN_LENGTH..minOf(word.length, start + MAX_LENGTH)).map { end -> word.substring(start, end) }
        }

    private fun prefixes(word: String): List<String> =
        (MIN_LENGTH..minOf(word.length, MAX_LENGTH)).map { word.substring(0, it) }

    fun forService(title: String, description: String, category: String, providerName: String): List<String> {
        val fragmentWords = words(title) + words(providerName) + words(category)
        val prefixWords = words(description).take(MAX_DESCRIPTION_WORDS)
        val tokens = (fragmentWords.flatMap(::fragments) + prefixWords.flatMap(::prefixes)).distinct()
        return tokens.flatMap { listOf("$ALL:$it", "$category:$it") }.distinct()
    }

    /**
     * The one token to query for [search] within [category]: its longest
     * word, which narrows the results most. The other words are checked
     * against what Firestore returns. Null when there's nothing searchable.
     */
    fun queryToken(category: String?, search: String): String? {
        val word = words(search).maxByOrNull { it.length } ?: return null
        return "${category ?: ALL}:${word.take(MAX_LENGTH)}"
    }

    /** Same matching as the index: fragments of title/provider/category, beginnings of description words. */
    fun matches(search: String, title: String, description: String, category: String, providerName: String): Boolean {
        val fragmentWords = words(title) + words(providerName) + words(category)
        val prefixWords = words(description)
        return words(search).all { term ->
            val t = term.take(MAX_LENGTH)
            fragmentWords.any { it.contains(t) } || prefixWords.any { it.startsWith(t) }
        }
    }

    /**
     * How well a result fits, for ordering: a title starting with the search
     * beats a title containing it, which beats a match on the provider, which
     * beats a match only in the description.
     */
    fun relevance(search: String, title: String, providerName: String): Int {
        val terms = words(search)
        if (terms.isEmpty()) return 0
        val titleWords = words(title)
        val nameWords = words(providerName)
        return terms.sumOf { term: String ->
            val score: Int = when {
                titleWords.any { it.startsWith(term) } -> 3
                titleWords.any { it.contains(term) } -> 2
                nameWords.any { it.contains(term) } -> 1
                else -> 0
            }
            score
        }
    }
}
