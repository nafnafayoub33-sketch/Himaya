package com.hmaya.guard.vpn

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import com.hmaya.guard.R
import com.hmaya.guard.appContainer
import com.hmaya.guard.core.dns.BypassResolvers
import com.hmaya.guard.core.dns.DnsProvider
import com.hmaya.guard.system.Notifications
import com.hmaya.guard.ui.MainActivity
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface VpnState {
    data object Stopped : VpnState

    /** [alwaysOn] and [lockdown] are null below Android 10, where they cannot be read. */
    data class Running(val alwaysOn: Boolean?, val lockdown: Boolean?) : VpnState
}

/**
 * Local "DNS-only" VPN: nothing leaves the device through it. It captures DNS
 * queries so adult domains can be refused for every app and browser.
 */
class FilterVpnService : VpnService() {

    private var tunnel: ParcelFileDescriptor? = null
    private var serviceScope: CoroutineScope? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        promoteToForeground()
        if (tunnel == null && !startTunnel()) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onRevoke() {
        // Another VPN took over or the VPN was disconnected from system settings.
        shutdown()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun startTunnel(): Boolean {
        val pfd = try {
            buildTunnel()
        } catch (e: RuntimeException) {
            Log.e(TAG, "Cannot establish the VPN interface", e)
            null
        }
        if (pfd == null) return false // VPN permission missing or revoked

        tunnel = pfd
        val container = appContainer
        val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.e(TAG, "Filter error", e) },
        ).also { serviceScope = it }
        val resolver = UpstreamResolver(
            protect = { socket -> protect(socket) },
            provider = { container.settings.value?.dnsProvider ?: DnsProvider.DEFAULT },
        )
        val proxy = DnsProxy(pfd, policy = { container.policy.value }, resolver = resolver)

        scope.launch {
            try {
                proxy.run(this)
            } catch (e: Exception) {
                Log.e(TAG, "DNS proxy stopped", e)
            }
            // The tunnel broke: stop cleanly so Always-on VPN or the guard can restart it.
            if (isActive) mainHandler.post { shutdown(); stopSelf() }
        }
        scope.launch {
            // Fail closed: filter first, then stop only if the parent really disabled protection.
            val settings = container.settings.filterNotNull().first()
            if (!settings.shouldFilter) mainHandler.post { shutdown(); stopSelf() }
        }
        refreshState.run()
        return true
    }

    private fun buildTunnel(): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(VIRTUAL_DNS)
            .addRoute(VIRTUAL_DNS, 32)
            .setMtu(MTU)
            .setBlocking(true)
            .setConfigureIntent(openAppIntent())
        // Hardcoded public resolvers go through the filter too (plain DNS answered, DoH/DoT dropped).
        BypassResolvers.IPV4.forEach { builder.addRoute(it, 32) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        return builder.establish()
    }

    private fun promoteToForeground() {
        val notification = Notifications.protectionActive(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(Notifications.PROTECTION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            } else {
                startForeground(Notifications.PROTECTION_ID, notification)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Foreground promotion refused; the system VPN binding keeps the service alive", e)
        }
    }

    /** Runs on the main thread, like every other state change, so updates never race. */
    private val refreshState = object : Runnable {
        override fun run() {
            if (tunnel == null) return
            publishRunningState()
            mainHandler.postDelayed(this, STATE_REFRESH_MS)
        }
    }

    private fun publishRunningState() {
        mutableState.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VpnState.Running(alwaysOn = isAlwaysOn, lockdown = isLockdownEnabled)
        } else {
            VpnState.Running(alwaysOn = null, lockdown = null)
        }
    }

    private fun shutdown() {
        mainHandler.removeCallbacks(refreshState)
        serviceScope?.cancel()
        serviceScope = null
        try {
            tunnel?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Error while closing the tunnel", e)
        }
        tunnel = null
        mutableState.value = VpnState.Stopped
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val TAG = "FilterVpnService"
        private const val ACTION_STOP = "com.hmaya.guard.action.STOP_FILTER"

        // TEST-NET-1 (RFC 5737): never used by real networks, so no clash with Wi-Fi ranges.
        private const val TUN_ADDRESS = "192.0.2.1"
        private const val VIRTUAL_DNS = "192.0.2.2"
        private const val STATE_REFRESH_MS = 30_000L

        /** Large enough for any DNS response we forward (max 4 KB + headers). */
        const val MTU = 8_192

        private val mutableState = MutableStateFlow<VpnState>(VpnState.Stopped)
        val state: StateFlow<VpnState> = mutableState.asStateFlow()

        /** Caller must have checked that the VPN permission is granted ([VpnService.prepare] == null). */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, FilterVpnService::class.java))
        }

        fun stop(context: Context) {
            if (state.value is VpnState.Running) {
                context.startService(Intent(context, FilterVpnService::class.java).setAction(ACTION_STOP))
            }
        }
    }
}
