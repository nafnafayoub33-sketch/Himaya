package com.hmaya.guard.core.filter

import java.net.URLDecoder

/**
 * Single source of truth for "should this be blocked?".
 * Used by the DNS filter (domains) and by the accessibility guard (URLs and typed text).
 * Immutable: a new instance is built whenever the parent changes the lists.
 */
class FilterPolicy(
    private val domains: DomainMatcher,
    private val keywords: KeywordMatcher,
) {

    sealed interface Verdict {
        data object Allow : Verdict
        data class Block(val reason: String) : Verdict
    }

    fun checkDomain(domain: String): Verdict {
        val host = domain.trim().lowercase().trimEnd('.')
        if (host.isEmpty()) return Verdict.Allow
        if (domains.isAllowed(host)) return Verdict.Allow
        if (domains.isBlocked(host)) return Verdict.Block("domain")
        return keywords.findMatch(host)?.let { Verdict.Block("keyword") } ?: Verdict.Allow
    }

    /** Checks what a browser shows in its address bar: a URL, a bare host, or search terms. */
    fun checkUrl(addressBarText: String): Verdict {
        val text = decode(addressBarText.trim())
        if (text.isEmpty()) return Verdict.Allow
        val host = hostOf(text)
        if (host != null) {
            if (domains.isAllowed(host)) return Verdict.Allow
            if (domains.isBlocked(host)) return Verdict.Block("domain")
        }
        return checkText(text)
    }

    fun checkText(text: String): Verdict =
        keywords.findMatch(text)?.let { Verdict.Block("keyword") } ?: Verdict.Allow

    private fun hostOf(text: String): String? {
        if (text.contains(' ')) return null
        return DomainMatcher.normalizeDomain(text)
    }

    private fun decode(text: String): String =
        if (!text.contains('%') && !text.contains('+')) text
        else runCatching { URLDecoder.decode(text, Charsets.UTF_8.name()) }.getOrDefault(text)

    companion object {
        val ALLOW_ALL = FilterPolicy(DomainMatcher(emptyList(), emptyList()), KeywordMatcher.EMPTY)
    }
}
