package com.hmaya.guard.system

import android.content.Context
import android.net.VpnService
import android.util.Log
import com.hmaya.guard.data.GuardSettings
import com.hmaya.guard.vpn.FilterVpnService
import com.hmaya.guard.vpn.VpnState
import kotlinx.coroutines.flow.StateFlow

/** Starts and stops the DNS filter; used by the UI, the boot receiver and the guard's watchdog. */
class ProtectionController(
    private val context: Context,
    private val settings: StateFlow<GuardSettings?>,
) {

    /** True when the VPN permission is granted, so the filter can start without any dialog. */
    fun hasVpnConsent(): Boolean = VpnService.prepare(context) == null

    /**
     * Starts the filter when it should run and needs no user interaction.
     * Calling prepare() also takes the VPN slot back if another VPN app grabbed it.
     */
    fun ensureFilterRunning(current: GuardSettings? = settings.value): Boolean {
        if (current?.shouldFilter != true) return false
        if (FilterVpnService.state.value is VpnState.Running) return true
        if (!hasVpnConsent()) return false
        return try {
            FilterVpnService.start(context)
            true
        } catch (e: RuntimeException) {
            // e.g. background start not allowed at this moment; the next watchdog tick retries.
            Log.w(TAG, "Cannot start the filter now", e)
            false
        }
    }

    fun stopFilter() = FilterVpnService.stop(context)

    private companion object {
        const val TAG = "ProtectionController"
    }
}
