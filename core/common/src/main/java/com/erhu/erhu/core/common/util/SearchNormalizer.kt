package com.erhu.erhu.core.common.util

import java.text.Normalizer
import java.util.Locale

object SearchNormalizer {
    private val COMBINING_MARKS = Regex("\\p{M}")
    private val NON_ALNUM = Regex("[^a-z0-9]")
    private val NON_ALNUM_OR_SPACE = Regex("[^a-z0-9\\s]")
    private val MULTI_SPACE = Regex("\\s+")

    /** Pre-normalized query built once per search input instead of once per library item. */
    data class PreparedQuery(
        val rawLower: String,
        val normalized: String,
        val tokens: List<String>,
    ) {
        val isEmpty: Boolean get() = rawLower.isEmpty()
    }

    /** Pre-normalized fields for a library item, computed once when the catalog updates. */
    data class IndexedText(
        val rawLower: String,
        val normalized: String,
        val words: String,
    )

    fun prepareQuery(query: String): PreparedQuery {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return PreparedQuery("", "", emptyList())
        val rawLower = trimmed.lowercase(Locale.ROOT)
        val accentFree = stripAccents(rawLower)
        val normalized = NON_ALNUM.replace(accentFree, "")
        val tokens = MULTI_SPACE.replace(NON_ALNUM_OR_SPACE.replace(accentFree, " "), " ").trim().split(' ').filter { it.isNotEmpty() }
        return PreparedQuery(rawLower, normalized, tokens)
    }

    fun index(text: String): IndexedText {
        if (text.isBlank()) return IndexedText("", "", "")
        val rawLower = text.lowercase(Locale.ROOT)
        val accentFree = stripAccents(rawLower)
        return IndexedText(
            rawLower = rawLower,
            normalized = NON_ALNUM.replace(accentFree, ""),
            words = MULTI_SPACE.replace(NON_ALNUM_OR_SPACE.replace(accentFree, " "), " ").trim(),
        )
    }

    /**
     * Match score against a pre-indexed field:
     * 2 = prefix match (highest priority), 1 = substring/token match, 0 = no match.
     */
    fun score(
        target: IndexedText,
        query: PreparedQuery,
    ): Int {
        if (query.isEmpty || target.rawLower.isEmpty()) return 0
        if (target.rawLower.startsWith(query.rawLower)) return 2
        if (target.rawLower.contains(query.rawLower)) return 1
        if (query.normalized.isNotEmpty() && target.normalized.isNotEmpty()) {
            if (target.normalized.startsWith(query.normalized)) return 2
            if (target.normalized.contains(query.normalized) || query.normalized.contains(target.normalized)) return 1
        }
        if (query.tokens.isNotEmpty() &&
            query.tokens.all { token -> target.words.contains(token) || target.normalized.contains(token) }
        ) {
            return 1
        }
        return 0
    }

    private fun stripAccents(lower: String): String {
        val hasSpecial =
            lower.any { it == '$' || it == '@' || it == '!' || it == '3' || it == '0' || it == '&' || it.code > 127 }
        if (!hasSpecial) return lower
        val leetspeak =
            lower
                .replace("$", "s")
                .replace("@", "a")
                .replace("!", "i")
                .replace("3", "e")
                .replace("0", "o")
                .replace("&", "and")
        val decomposed =
            if (leetspeak.any { it.code > 127 }) {
                Normalizer.normalize(leetspeak, Normalizer.Form.NFD)
            } else {
                leetspeak
            }
        return if (decomposed === leetspeak) leetspeak else COMBINING_MARKS.replace(decomposed, "")
    }

    /**
     * Normalizes text for search matching by translating leetspeak symbols, stripping
     * diacritics/accents, and removing punctuation.
     */
    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        return NON_ALNUM.replace(stripAccents(text.lowercase(Locale.ROOT)), "")
    }

    /**
     * Normalizes text keeping spaces for word boundary / token matching.
     */
    fun normalizeWords(text: String): String {
        if (text.isBlank()) return ""
        return MULTI_SPACE.replace(NON_ALNUM_OR_SPACE.replace(stripAccents(text.lowercase(Locale.ROOT)), " "), " ").trim()
    }

    /**
     * Returns true if [target] matches [query] via raw substring, normalized leetspeak/accent-free
     * substring, or all query token matches.
     */
    fun matches(
        target: String,
        query: String,
    ): Boolean {
        if (query.isBlank() || target.isBlank()) return false
        if (target.contains(query, ignoreCase = true)) return true

        val normTarget = normalize(target)
        val normQuery = normalize(query)
        if (normTarget.isNotEmpty() && normQuery.isNotEmpty() &&
            (normTarget.contains(normQuery) || normQuery.contains(normTarget))
        ) {
            return true
        }

        val wordsTarget = normalizeWords(target)
        val wordsQuery = normalizeWords(query)
        val tokens = wordsQuery.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false

        return tokens.all { token ->
            wordsTarget.contains(token) || normTarget.contains(token)
        }
    }
}
