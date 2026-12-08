package com.hmaya.guard.core.filter

import java.util.Locale

/**
 * Suffix-based domain matching: an entry "site.com" also covers "www.site.com"
 * and "cdn.video.site.com". A bare TLD entry such as "xxx" covers every ".xxx" domain.
 */
class DomainMatcher(blocked: Collection<String>, allowed: Collection<String>) {

    private val blocked: Set<String> = blocked.mapNotNullTo(HashSet()) { normalizeEntry(it) }
    private val allowed: Set<String> = allowed.mapNotNullTo(HashSet()) { normalizeEntry(it) }

    fun isAllowed(domain: String): Boolean = matchesSuffix(domain, allowed)

    fun isBlocked(domain: String): Boolean = matchesSuffix(domain, blocked)

    private fun matchesSuffix(domain: String, entries: Set<String>): Boolean {
        if (entries.isEmpty()) return false
        var candidate = domain.lowercase(Locale.ROOT).trimEnd('.')
        while (candidate.isNotEmpty()) {
            if (candidate in entries) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) return false
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    companion object {
        private val SCHEME = Regex("^[a-z][a-z0-9+.-]*://")
        private val VALID_DOMAIN = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*$")
        private val VALID_TLD_ONLY = Regex("^[a-z]{2,24}$")

        /**
         * Turns user input like "https://www.Site.com/path" or "*.site.com" into "site.com".
         * Returns null when the input is not a valid host name.
         */
        fun normalizeDomain(raw: String): String? {
            var host = raw.trim().lowercase(Locale.ROOT)
            host = SCHEME.replace(host, "")
            host = host.substringBefore('/').substringBefore('?').substringBefore('#')
            host = host.substringAfterLast('@').substringBefore(':')
            host = host.removePrefix("*.").removePrefix("www.").trimEnd('.')
            if (host.length !in 1..253 || !host.contains('.')) return null
            return host.takeIf { VALID_DOMAIN.matches(it) }
        }

        /** Like [normalizeDomain] but also accepts a bare TLD ("xxx", "porn"). */
        fun normalizeEntry(raw: String): String? {
            val trimmed = raw.trim().lowercase(Locale.ROOT).removePrefix(".")
            if (VALID_TLD_ONLY.matches(trimmed)) return trimmed
            return normalizeDomain(trimmed)
        }
    }
}
