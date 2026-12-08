package com.hmaya.guard.core.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainMatcherTest {

    @Test fun `normalizes user input into a bare host`() {
        assertEquals("site.com", DomainMatcher.normalizeDomain("https://www.Site.com/path?q=1"))
        assertEquals("site.com", DomainMatcher.normalizeDomain("*.site.com"))
        assertEquals("cdn.site.co.uk", DomainMatcher.normalizeDomain("cdn.site.co.uk:8443"))
        assertEquals("site.com", DomainMatcher.normalizeDomain("  SITE.com.  "))
    }

    @Test fun `rejects invalid hosts`() {
        assertNull(DomainMatcher.normalizeDomain("not a domain"))
        assertNull(DomainMatcher.normalizeDomain("localhost"))
        assertNull(DomainMatcher.normalizeDomain(""))
        assertNull(DomainMatcher.normalizeDomain("-bad-.com"))
    }

    @Test fun `bare tld entries are accepted only as entries`() {
        assertEquals("xxx", DomainMatcher.normalizeEntry("xxx"))
        assertEquals("xxx", DomainMatcher.normalizeEntry(".xxx"))
        assertNull(DomainMatcher.normalizeDomain("xxx"))
    }

    @Test fun `matches only on label boundaries`() {
        val matcher = DomainMatcher(blocked = listOf("bad.com"), allowed = emptyList())
        assertTrue(matcher.isBlocked("bad.com"))
        assertTrue(matcher.isBlocked("x.bad.com"))
        assertFalse(matcher.isBlocked("notbad.com"))
        assertFalse(matcher.isBlocked("bad.com.evil.org"))
    }
}
