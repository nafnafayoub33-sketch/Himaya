package com.hmaya.guard.core.filter

/**
 * Finds forbidden keywords in free text (URLs, search queries, typed text).
 *
 * Two kinds of keywords exist:
 * - substring keywords ("pornhub", "xvideos") match anywhere in the text;
 * - whole-word keywords ("sex", "nude") only match a complete token, so that
 *   "essex" or "sussex" are not blocked.
 *
 * See [KeywordRules] for how raw entries are classified.
 */
class KeywordMatcher(substrings: Collection<String>, words: Collection<String>) {

    private val substrings: List<String> = substrings.normalizedDistinct()
    private val words: Set<String> = words.normalizedDistinct().toSet()

    val isEmpty: Boolean get() = substrings.isEmpty() && words.isEmpty()

    /** Returns the first keyword found in [text], or null when the text is clean. */
    fun findMatch(text: String): String? {
        if (isEmpty || text.isBlank()) return null
        val normalized = TextNormalizer.normalize(text)
        for (variant in linkedSetOf(normalized, TextNormalizer.foldLeet(normalized))) {
            substrings.firstOrNull { variant.contains(it) }?.let { return it }
            if (words.isNotEmpty()) {
                variant.split(NON_WORD).firstOrNull { it.isNotEmpty() && it in words }?.let { return it }
            }
        }
        return null
    }

    private fun Collection<String>.normalizedDistinct(): List<String> =
        map { TextNormalizer.normalize(it.trim()) }.filter { it.isNotEmpty() }.distinct()

    companion object {
        private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

        val EMPTY = KeywordMatcher(emptyList(), emptyList())

        fun fromEntries(entries: Collection<String>): KeywordMatcher {
            val substrings = mutableListOf<String>()
            val words = mutableListOf<String>()
            entries.forEach { entry ->
                when (val rule = KeywordRules.classify(entry)) {
                    is KeywordRules.Rule.Substring -> substrings += rule.value
                    is KeywordRules.Rule.Word -> words += rule.value
                    null -> Unit
                }
            }
            return KeywordMatcher(substrings, words)
        }
    }
}

/**
 * Classifies a raw keyword entry.
 * - "=word" forces whole-word matching, "~text" forces substring matching;
 * - otherwise short entries (3 letters or fewer) are whole-word, to avoid false positives,
 *   and phrases or longer entries are substrings.
 */
object KeywordRules {
    private const val WORD_PREFIX = "="
    private const val SUBSTRING_PREFIX = "~"
    private const val MAX_AUTO_WORD_LENGTH = 3

    sealed interface Rule {
        val value: String
        data class Substring(override val value: String) : Rule
        data class Word(override val value: String) : Rule
    }

    fun classify(raw: String): Rule? {
        val entry = raw.trim()
        if (entry.isEmpty() || entry.startsWith("#")) return null
        if (entry.startsWith(WORD_PREFIX)) {
            return entry.removePrefix(WORD_PREFIX).trim().takeIf { it.isNotEmpty() }?.let { Rule.Word(it) }
        }
        if (entry.startsWith(SUBSTRING_PREFIX)) {
            return entry.removePrefix(SUBSTRING_PREFIX).trim().takeIf { it.isNotEmpty() }?.let { Rule.Substring(it) }
        }
        val isPhrase = entry.contains(' ')
        return if (!isPhrase && TextNormalizer.normalize(entry).length <= MAX_AUTO_WORD_LENGTH) {
            Rule.Word(entry)
        } else {
            Rule.Substring(entry)
        }
    }
}
