package com.hmaya.guard.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hmaya.guard.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Restarts the DNS filter after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val container = context.appContainer
        container.appScope.launch {
            try {
                val settings = container.settingsRepository.settings.first()
                container.protectionController.ensureFilterRunning(settings)
            } finally {
                pending.finish()
            }
        }
    }
}
