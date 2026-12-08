package com.hmaya.guard.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {

    @Test fun `pin hash verifies only the right pin`() {
        val stored = PinHasher.hash("482913")
        assertTrue(PinHasher.verify("482913", stored))
        assertFalse(PinHasher.verify("482914", stored))
        assertFalse(PinHasher.verify("482913", stored.copy(salt = "!!not-base64!!")))
    }

    @Test fun `same pin gives different hashes thanks to the salt`() {
        assertNotEquals(PinHasher.hash("1234").hash, PinHasher.hash("1234").hash)
    }

    @Test fun `pin format`() {
        assertTrue(PinHasher.isValidFormat("1234"))
        assertTrue(PinHasher.isValidFormat("12345678"))
        assertFalse(PinHasher.isValidFormat("123"))
        assertFalse(PinHasher.isValidFormat("12a4"))
        assertFalse(PinHasher.isValidFormat("123456789"))
    }

    @Test fun `lockout grows after free attempts and is capped`() {
        assertEquals(0L, LockoutPolicy.lockDurationMs(4))
        assertEquals(60_000L, LockoutPolicy.lockDurationMs(5))
        assertEquals(120_000L, LockoutPolicy.lockDurationMs(6))
        assertEquals(60 * 60_000L, LockoutPolicy.lockDurationMs(50))
    }

    @Test fun `maintenance window resists clock changes`() {
        val window = MaintenanceWindow.startingAt(now = 1_000_000L, minutes = 15)
        assertTrue(window.isActive(1_000_000L + 60_000L))
        assertFalse(window.isActive(1_000_000L + 16 * 60_000L))
        assertFalse(window.isActive(999_000L)) // clock moved back
        assertFalse(MaintenanceWindow(0L, Long.MAX_VALUE).isActive(5L)) // forged, too long
        assertFalse(MaintenanceWindow.NONE.isActive(0L))
    }
}
