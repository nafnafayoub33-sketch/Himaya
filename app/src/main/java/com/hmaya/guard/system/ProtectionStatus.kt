package com.hmaya.guard.system

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import com.hmaya.guard.admin.GuardDeviceAdminReceiver
import com.hmaya.guard.guard.GuardAccessibilityService
import com.hmaya.guard.vpn.FilterVpnService
import com.hmaya.guard.vpn.VpnState

/** Snapshot of every piece the protection relies on, shown as a checklist to the parent. */
data class ProtectionStatus(
    val filterRunning: Boolean = false,
    /** null when unknown (Android 9 or filter not running). */
    val alwaysOnVpn: Boolean? = null,
    /** "Block connections without VPN" breaks the internet with a DNS-only VPN. */
    val lockdownEnabled: Boolean = false,
    val guardEnabled: Boolean = false,
    val uninstallProtected: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    /** Private DNS set to a non family-safe server can bypass the filter. */
    val privateDnsRisk: Boolean = false,
) {
    val isComplete: Boolean
        get() = filterRunning && alwaysOnVpn != false && !lockdownEnabled && guardEnabled &&
            uninstallProtected && batteryUnrestricted && !privateDnsRisk
}

class ProtectionStatusChecker(private val context: Context) {

    fun check(): ProtectionStatus {
        val vpn = FilterVpnService.state.value as? VpnState.Running
        return ProtectionStatus(
            filterRunning = vpn != null,
            alwaysOnVpn = vpn?.alwaysOn,
            lockdownEnabled = vpn?.lockdown == true,
            guardEnabled = isGuardEnabled(),
            uninstallProtected = isDeviceAdminActive(),
            batteryUnrestricted = isBatteryUnrestricted(),
            privateDnsRisk = hasPrivateDnsRisk(),
        )
    }

    private fun isGuardEnabled(): Boolean {
        val expected = ComponentName(context, GuardAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
    }

    private fun isDeviceAdminActive(): Boolean =
        context.getSystemService(DevicePolicyManager::class.java)
            .isAdminActive(GuardDeviceAdminReceiver.component(context))

    private fun isBatteryUnrestricted(): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** Reads the system's Private DNS mode; "hostname" means a fixed DNS-over-TLS server. */
    private fun hasPrivateDnsRisk(): Boolean {
        val resolver = context.contentResolver
        val mode = Settings.Global.getString(resolver, PRIVATE_DNS_MODE) ?: return false
        if (mode != PRIVATE_DNS_MODE_HOSTNAME) return false
        val host = Settings.Global.getString(resolver, PRIVATE_DNS_SPECIFIER).orEmpty().lowercase()
        return host !in FAMILY_PRIVATE_DNS_HOSTS
    }

    private companion object {
        const val PRIVATE_DNS_MODE = "private_dns_mode"
        const val PRIVATE_DNS_SPECIFIER = "private_dns_specifier"
        const val PRIVATE_DNS_MODE_HOSTNAME = "hostname"
        val FAMILY_PRIVATE_DNS_HOSTS = setOf(
            "family-filter-dns.cleanbrowsing.org",
            "adult-filter-dns.cleanbrowsing.org",
            "family.adguard-dns.com",
            "dns-family.adguard.com",
        )
    }
}
