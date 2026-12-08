package com.hmaya.guard.core.filter

import com.hmaya.guard.core.filter.FilterPolicy.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterPolicyTest {

    private val policy = FilterPolicy(
        domains = DomainMatcher(
            blocked = listOf("pornhub.com", "xxx", "dns.google"),
            allowed = listOf("wikipedia.org"),
        ),
        keywords = KeywordMatcher.fromEntries(
            listOf("porn", "sex", "xvideo", "=nude", "~سكس", "=نيك", "اباحي", "افلام جنس"),
        ),
    )

    private fun Verdict.isBlocked() = this is Verdict.Block

    @Test fun `blocks listed domain and all its subdomains`() {
        assertTrue(policy.checkDomain("pornhub.com").isBlocked())
        assertTrue(policy.checkDomain("www.pornhub.com").isBlocked())
        assertTrue(policy.checkDomain("cdn.video.pornhub.com.").isBlocked())
    }

    @Test fun `blocks a whole top level domain`() {
        assertTrue(policy.checkDomain("anything.xxx").isBlocked())
    }

    @Test fun `blocks domains containing a substring keyword`() {
        assertTrue(policy.checkDomain("freepornvids.net").isBlocked())
        assertTrue(policy.checkDomain("xvideos3.com").isBlocked())
    }

    @Test fun `whole word keywords do not cause false positives`() {
        assertEquals(Verdict.Allow, policy.checkDomain("essex.ac.uk"))
        assertEquals(Verdict.Allow, policy.checkDomain("sussex.com"))
        assertEquals(Verdict.Allow, policy.checkText("Middlesex county map"))
        assertEquals(Verdict.Allow, policy.checkText("ميكانيك السيارات"))
    }

    @Test fun `whole word keywords are blocked as separate tokens`() {
        assertTrue(policy.checkDomain("sex-videos.com").isBlocked())
        assertTrue(policy.checkText("free sex videos").isBlocked())
    }

    @Test fun `allowlist wins over blocklist and keywords`() {
        assertEquals(Verdict.Allow, policy.checkUrl("https://fr.wikipedia.org/wiki/Pornographie"))
    }

    @Test fun `normal sites are allowed`() {
        assertEquals(Verdict.Allow, policy.checkDomain("google.com"))
        assertEquals(Verdict.Allow, policy.checkUrl("https://www.hespress.com/sport"))
        assertEquals(Verdict.Allow, policy.checkUrl("recette tajine poulet"))
    }

    @Test fun `checks search queries in urls, including url-encoded arabic`() {
        assertTrue(policy.checkUrl("https://www.google.com/search?q=free+sex").isBlocked())
        assertTrue(policy.checkUrl("google.com/search?q=%D8%B3%D9%83%D8%B3").isBlocked())
        assertTrue(policy.checkUrl("pornhub.com/view_video").isBlocked())
    }

    @Test fun `typed search terms are checked`() {
        assertTrue(policy.checkUrl("nude pics").isBlocked())
        assertTrue(policy.checkText("P0RN").isBlocked())
        assertTrue(policy.checkText("Pòrn").isBlocked())
    }

    @Test fun `arabic spelling variants and tashkeel are normalised`() {
        assertTrue(policy.checkText("افلام إباحية").isBlocked())
        assertTrue(policy.checkText("أفلامُ جِنس").isBlocked())
        assertTrue(policy.checkText("السكس").isBlocked())
        assertTrue(policy.checkText("نيك").isBlocked())
    }

    @Test fun `keyword classification`() {
        assertEquals(KeywordRules.Rule.Word("sex"), KeywordRules.classify("sex"))
        assertEquals(KeywordRules.Rule.Substring("porn"), KeywordRules.classify("porn"))
        assertEquals(KeywordRules.Rule.Word("nude"), KeywordRules.classify("=nude"))
        assertEquals(KeywordRules.Rule.Substring("xx"), KeywordRules.classify("~xx"))
        assertNull(KeywordRules.classify("# comment"))
        assertNull(KeywordRules.classify("   "))
    }

    @Test fun `allow all policy never blocks`() {
        assertEquals(Verdict.Allow, FilterPolicy.ALLOW_ALL.checkDomain("pornhub.com"))
        assertEquals(Verdict.Allow, FilterPolicy.ALLOW_ALL.checkText("porn"))
    }
}
