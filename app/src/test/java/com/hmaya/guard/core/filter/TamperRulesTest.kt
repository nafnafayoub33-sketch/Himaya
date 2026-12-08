package com.hmaya.guard.core.filter

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TamperRulesTest {

    private val label = "Hmaya"

    @Test fun `blocks settings screens that show the app`() {
        assertTrue(TamperRules.shouldBlock("com.android.settings", listOf("App info", "Hmaya", "Force stop"), emptyList(), label))
        assertTrue(TamperRules.shouldBlock("com.google.android.packageinstaller", listOf("Do you want to uninstall Hmaya?"), emptyList(), label))
    }

    @Test fun `blocks every vpn dialog and the private dns dialog`() {
        assertTrue(TamperRules.shouldBlock(TamperRules.VPN_DIALOGS_PACKAGE, emptyList(), emptyList(), label))
        assertTrue(TamperRules.shouldBlock("com.android.settings", listOf("Private DNS"), listOf("com.android.settings:id/private_dns_mode_provider"), label))
    }

    @Test fun `leaves unrelated settings and apps alone`() {
        assertFalse(TamperRules.shouldBlock("com.android.settings", listOf("Wi-Fi", "Bluetooth", "Display"), emptyList(), label))
        assertFalse(TamperRules.shouldBlock("com.whatsapp", listOf("Hmaya"), emptyList(), label))
    }
}
