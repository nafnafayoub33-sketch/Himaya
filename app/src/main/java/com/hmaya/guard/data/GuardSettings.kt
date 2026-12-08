package com.hmaya.guard.data

import com.hmaya.guard.core.dns.DnsProvider
import com.hmaya.guard.core.security.MaintenanceWindow
import com.hmaya.guard.core.security.PinHasher

/** Lists the parent edits in the app, added on top of the bundled ones. */
data class FilterLists(
    val blockedDomains: Set<String> = emptySet(),
    val allowedDomains: Set<String> = emptySet(),
    val keywords: Set<String> = emptySet(),
)

data class GuardSettings(
    val pin: PinHasher.HashedPin? = null,
    val failedPinAttempts: Int = 0,
    val pinLockedUntil: Long = 0L,
    val protectionEnabled: Boolean = true,
    val maintenance: MaintenanceWindow = MaintenanceWindow.NONE,
    val dnsProvider: DnsProvider = DnsProvider.DEFAULT,
    val lists: FilterLists = FilterLists(),
    val blockedApps: Set<String> = emptySet(),
    val monitorTyping: Boolean = true,
) {
    val hasPin: Boolean get() = pin != null

    /** The DNS filter must run once a parent has set things up and not switched protection off. */
    val shouldFilter: Boolean get() = hasPin && protectionEnabled

    /** The on-screen guard is active unless the parent opened a maintenance window. */
    fun isGuardActive(now: Long): Boolean = shouldFilter && !maintenance.isActive(now)
}
