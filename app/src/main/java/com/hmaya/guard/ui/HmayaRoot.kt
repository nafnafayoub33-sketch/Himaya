package com.hmaya.guard.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hmaya.guard.R
import com.hmaya.guard.admin.GuardDeviceAdminReceiver
import com.hmaya.guard.data.GuardSettings
import com.hmaya.guard.ui.screens.AppPickerScreen
import com.hmaya.guard.ui.screens.ChangePinScreen
import com.hmaya.guard.ui.screens.CreatePinScreen
import com.hmaya.guard.ui.screens.DashboardActions
import com.hmaya.guard.ui.screens.DashboardScreen
import com.hmaya.guard.ui.screens.ListEditorScreen
import com.hmaya.guard.ui.screens.LoadingScreen
import com.hmaya.guard.ui.screens.LockScreen
import kotlinx.coroutines.delay

/** Routes between the setup, lock and parent screens. */
@Composable
fun HmayaRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val session = state.session

    when {
        settings == null -> LoadingScreen()
        !settings.hasPin -> CreatePinScreen(session.pinMessage, session.busy) { pin, confirmation ->
            viewModel.createPin(pin, confirmation)
        }
        !session.unlocked -> LockScreen(
            protectionOk = settings.protectionEnabled && state.status.isComplete,
            message = session.pinMessage,
            busy = session.busy,
            onUnlock = { viewModel.unlock(it) },
        )
        else -> ParentArea(state, settings, viewModel)
    }
}

@Composable
private fun ParentArea(state: UiState, settings: GuardSettings, viewModel: MainViewModel) {
    val context = LocalContext.current
    val session = state.session
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(CLOCK_TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.startFilter() else viewModel.refreshStatus()
    }
    val openSystemScreen: (Intent) -> Unit = { intent -> viewModel.openSystemScreen { context.startSettings(intent) } }
    val backToHome: () -> Unit = { viewModel.open(Page.HOME) }

    BackHandler(enabled = session.page != Page.HOME, onBack = backToHome)

    when (session.page) {
        Page.HOME -> DashboardScreen(
            settings = settings,
            status = state.status,
            pinMessage = session.pinMessage,
            now = now,
            actions = DashboardActions(
                enableFilter = {
                    val consentIntent = VpnService.prepare(context)
                    if (consentIntent == null) {
                        viewModel.startFilter()
                    } else {
                        viewModel.openSystemScreen { vpnConsent.launch(consentIntent) }
                    }
                },
                openVpnSettings = { openSystemScreen(Intent(Settings.ACTION_VPN_SETTINGS)) },
                openAccessibilitySettings = { openSystemScreen(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                openAppInfo = { openSystemScreen(appDetailsIntent(context)) },
                enableDeviceAdmin = { openSystemScreen(deviceAdminIntent(context)) },
                allowBackground = { openSystemScreen(ignoreBatteryOptimizationsIntent(context)) },
                openNetworkSettings = { openSystemScreen(Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
                startMaintenance = { viewModel.startMaintenance() },
                endMaintenance = { viewModel.endMaintenance() },
                setDnsProvider = { viewModel.setDnsProvider(it) },
                setMonitorTyping = { viewModel.setMonitorTyping(it) },
                setProtectionEnabled = { viewModel.setProtectionEnabled(it) },
                openPage = { viewModel.open(it) },
                lock = { viewModel.lockAndSecure() },
            ),
        )
        Page.BLOCKED_SITES -> ListEditorScreen(
            title = stringResource(R.string.list_blocked_sites),
            hint = stringResource(R.string.blocked_sites_hint),
            invalidInputMessage = stringResource(R.string.invalid_domain),
            entries = settings.lists.blockedDomains,
            onAdd = viewModel::addBlockedSite,
            onRemove = { viewModel.removeBlockedSite(it) },
            onBack = backToHome,
        )
        Page.ALLOWED_SITES -> ListEditorScreen(
            title = stringResource(R.string.list_allowed_sites),
            hint = stringResource(R.string.allowed_sites_hint),
            invalidInputMessage = stringResource(R.string.invalid_domain),
            entries = settings.lists.allowedDomains,
            onAdd = viewModel::addAllowedSite,
            onRemove = { viewModel.removeAllowedSite(it) },
            onBack = backToHome,
        )
        Page.KEYWORDS -> ListEditorScreen(
            title = stringResource(R.string.list_keywords),
            hint = stringResource(R.string.keywords_hint),
            invalidInputMessage = stringResource(R.string.invalid_keyword),
            entries = settings.lists.keywords,
            onAdd = viewModel::addKeyword,
            onRemove = { viewModel.removeKeyword(it) },
            onBack = backToHome,
        )
        Page.BLOCKED_APPS -> {
            val apps by viewModel.installedAppList.collectAsStateWithLifecycle()
            AppPickerScreen(
                apps = apps,
                blocked = settings.blockedApps,
                onLoad = { viewModel.loadInstalledApps() },
                onToggle = { packageName, blocked -> viewModel.setAppBlocked(packageName, blocked) },
                onBack = backToHome,
            )
        }
        Page.CHANGE_PIN -> ChangePinScreen(
            message = session.pinMessage,
            busy = session.busy,
            onSave = { pin, confirmation -> viewModel.changePin(pin, confirmation) },
            onBack = backToHome,
        )
    }
}

private const val CLOCK_TICK_MS = 30_000L

private fun Context.startSettings(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

private fun appDetailsIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

private fun deviceAdminIntent(context: Context) =
    Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, GuardDeviceAdminReceiver.component(context))
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.admin_explanation))

/** Parental control must keep running in the background, which is why this request is used. */
@SuppressLint("BatteryLife")
private fun ignoreBatteryOptimizationsIntent(context: Context) =
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
