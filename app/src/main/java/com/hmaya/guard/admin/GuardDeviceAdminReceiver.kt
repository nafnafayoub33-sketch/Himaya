package com.hmaya.guard.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.hmaya.guard.R

/**
 * Device administrator with no policies: its only purpose is that Android refuses to
 * uninstall the app while it is active. Deactivating it is blocked by the guard.
 */
class GuardDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.admin_disable_warning)

    companion object {
        fun component(context: Context) = ComponentName(context, GuardDeviceAdminReceiver::class.java)
    }
}
