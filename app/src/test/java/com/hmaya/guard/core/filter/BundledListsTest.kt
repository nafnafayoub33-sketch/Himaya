package com.hmaya.guard.core.filter

import com.hmaya.guard.core.filter.FilterPolicy.Verdict
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real lists shipped in assets/blocklist against common cases. */
class BundledListsTest {

    private fun entries(name: String): List<String> {
        val file = listOf("src/main/assets/blocklist/$name", "app/src/main/assets/blocklist/$name")
            .map(::File).first { it.exists() }
        return file.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    }

    private val policy = FilterPolicy(
        domains = DomainMatcher(entries("domains.txt"), allowed = emptyList()),
        keywords = KeywordMatcher.fromEntries(entries("keywords.txt")),
    )

    @Test fun `every bundled domain entry is valid`() {
        entries("domains.txt").forEach { assertTrue("invalid entry: $it", DomainMatcher.normalizeEntry(it) != null) }
    }

    @Test fun `adult sites, mirrors and bypass resolvers are blocked`() {
        listOf(
            "www.pornhub.com", "xhamster2.com", "rt.xnxx-cdn.com", "video.anything.xxx",
            "dns.google", "mozilla.cloudflare-dns.com", "use-application-dns.net",
        ).forEach { assertTrue(it, policy.checkDomain(it) is Verdict.Block) }
    }

    @Test fun `searches in several languages are blocked`() {
        listOf(
            "https://www.google.com/search?q=sex+video",
            "film porno",
            "افلام سكس",
            "صور عارية",
            "nudes",
        ).forEach { assertTrue(it, policy.checkUrl(it) is Verdict.Block) }
    }

    @Test fun `everyday sites and searches are not blocked`() {
        listOf(
            "google.com", "youtube.com", "hespress.com", "wikipedia.org", "essex.ac.uk",
            "analytics.google.com", "sussex.ac.uk", "middlesex.edu", "classroom.google.com",
        ).forEach { assertEquals(it, Verdict.Allow, policy.checkDomain(it)) }
        listOf(
            "recette couscous", "تمارين الرياضيات", "ميكانيك السيارات", "Moby Dick résumé", "university of sussex",
        ).forEach { assertEquals(it, Verdict.Allow, policy.checkUrl(it)) }
    }
}
