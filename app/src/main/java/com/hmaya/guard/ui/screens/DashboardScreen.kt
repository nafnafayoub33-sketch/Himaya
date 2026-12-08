package com.hmaya.guard.ui.screens

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hmaya.guard.R
import com.hmaya.guard.core.dns.DnsProvider
import com.hmaya.guard.data.GuardSettings
import com.hmaya.guard.system.ProtectionStatus
import com.hmaya.guard.ui.Page
import com.hmaya.guard.ui.PinMessage
import com.hmaya.guard.ui.components.ChecklistItem
import com.hmaya.guard.ui.components.PinMessageText
import com.hmaya.guard.ui.components.SectionTitle
import com.hmaya.guard.ui.components.StatusBanner
import com.hmaya.guard.ui.components.formatTime

/** Everything the parent area can do; wired to the ViewModel and system intents by the caller. */
class DashboardActions(
    val enableFilter: () -> Unit,
    val openVpnSettings: () -> Unit,
    val openAccessibilitySettings: () -> Unit,
    val openAppInfo: () -> Unit,
    val enableDeviceAdmin: () -> Unit,
    val allowBackground: () -> Unit,
    val openNetworkSettings: () -> Unit,
    val startMaintenance: () -> Unit,
    val endMaintenance: () -> Unit,
    val setDnsProvider: (DnsProvider) -> Unit,
    val setMonitorTyping: (Boolean) -> Unit,
    val setProtectionEnabled: (Boolean) -> Unit,
    val openPage: (Page) -> Unit,
    val lock: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    settings: GuardSettings,
    status: ProtectionStatus,
    pinMessage: PinMessage?,
    now: Long,
    actions: DashboardActions,
) {
    var confirmDisable by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dashboard_title)) },
                actions = { TextButton(onClick = actions.lock) { Text(stringResource(R.string.lock_button)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            modifier = Modifier.padding(padding),
        ) {
            item {
                val ok = settings.protectionEnabled && status.isComplete
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBanner(
                        ok = ok,
                        text = stringResource(
                            when {
                                !settings.protectionEnabled -> R.string.status_disabled
                                ok -> R.string.status_ok
                                else -> R.string.status_attention
                            },
                        ),
                    )
                    PinMessageText(pinMessage)
                }
            }

            if (settings.protectionEnabled) {
                item { SectionTitle(stringResource(R.string.section_checklist)) }
                item { Checklist(status, actions) }
                item { SectionTitle(stringResource(R.string.section_maintenance)) }
                item { MaintenanceCard(settings, now, actions) }
            }

            item { SectionTitle(stringResource(R.string.section_filter)) }
            item { DnsProviderPicker(settings.dnsProvider, actions.setDnsProvider) }
            item {
                SwitchRow(
                    title = stringResource(R.string.monitor_typing_title),
                    description = stringResource(R.string.monitor_typing_desc),
                    checked = settings.monitorTyping,
                    onCheckedChange = actions.setMonitorTyping,
                )
            }

            item { SectionTitle(stringResource(R.string.section_lists)) }
            item { ListLink(R.string.list_blocked_sites, settings.lists.blockedDomains.size) { actions.openPage(Page.BLOCKED_SITES) } }
            item { ListLink(R.string.list_allowed_sites, settings.lists.allowedDomains.size) { actions.openPage(Page.ALLOWED_SITES) } }
            item { ListLink(R.string.list_keywords, settings.lists.keywords.size) { actions.openPage(Page.KEYWORDS) } }
            item { ListLink(R.string.list_blocked_apps, settings.blockedApps.size) { actions.openPage(Page.BLOCKED_APPS) } }

            item { SectionTitle(stringResource(R.string.section_security)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.change_pin)) },
                    modifier = Modifier.clickable { actions.openPage(Page.CHANGE_PIN) },
                )
            }
            item {
                SwitchRow(
                    title = stringResource(R.string.protection_switch_title),
                    description = stringResource(
                        if (settings.protectionEnabled) R.string.protection_switch_on else R.string.protection_switch_off,
                    ),
                    checked = settings.protectionEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) actions.setProtectionEnabled(true) else confirmDisable = true
                    },
                )
            }
        }
    }

    if (confirmDisable) {
        AlertDialog(
            onDismissRequest = { confirmDisable = false },
            title = { Text(stringResource(R.string.disable_confirm_title)) },
            text = { Text(stringResource(R.string.disable_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDisable = false
                    actions.setProtectionEnabled(false)
                }) { Text(stringResource(R.string.disable_confirm_button)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisable = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun Checklist(status: ProtectionStatus, actions: DashboardActions) {
    Column {
        ChecklistItem(
            title = stringResource(R.string.check_filter_title),
            description = stringResource(R.string.check_filter_desc),
            done = status.filterRunning,
            actionLabel = stringResource(R.string.action_enable),
            onAction = actions.enableFilter,
        )
        if (status.filterRunning && status.alwaysOnVpn != null) {
            ChecklistItem(
                title = stringResource(R.string.check_always_on_title),
                description = stringResource(R.string.check_always_on_desc),
                done = status.alwaysOnVpn && !status.lockdownEnabled,
                actionLabel = stringResource(R.string.action_open_settings),
                onAction = actions.openVpnSettings,
                warning = if (status.lockdownEnabled) stringResource(R.string.check_lockdown_warning) else null,
            )
        }
        val restrictedSettingsHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ChecklistItem(
            title = stringResource(R.string.check_guard_title),
            description = stringResource(R.string.check_guard_desc),
            done = status.guardEnabled,
            actionLabel = stringResource(R.string.action_enable),
            onAction = actions.openAccessibilitySettings,
            warning = if (restrictedSettingsHint) stringResource(R.string.check_guard_restricted) else null,
            secondaryActionLabel = if (restrictedSettingsHint) stringResource(R.string.action_app_info) else null,
            onSecondaryAction = if (restrictedSettingsHint) actions.openAppInfo else null,
        )
        ChecklistItem(
            title = stringResource(R.string.check_admin_title),
            description = stringResource(R.string.check_admin_desc),
            done = status.uninstallProtected,
            actionLabel = stringResource(R.string.action_enable),
            onAction = actions.enableDeviceAdmin,
        )
        ChecklistItem(
            title = stringResource(R.string.check_battery_title),
            description = stringResource(R.string.check_battery_desc),
            done = status.batteryUnrestricted,
            actionLabel = stringResource(R.string.action_allow),
            onAction = actions.allowBackground,
        )
        if (status.privateDnsRisk) {
            ChecklistItem(
                title = stringResource(R.string.check_private_dns_title),
                description = stringResource(R.string.check_private_dns_desc),
                done = false,
                actionLabel = stringResource(R.string.action_open_settings),
                onAction = actions.openNetworkSettings,
            )
        }
    }
}

@Composable
private fun MaintenanceCard(settings: GuardSettings, now: Long, actions: DashboardActions) {
    val active = settings.maintenance.isActive(now)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (active) {
                    stringResource(R.string.maintenance_active, formatTime(settings.maintenance.endsAt))
                } else {
                    stringResource(R.string.maintenance_inactive)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            FilledTonalButton(onClick = if (active) actions.endMaintenance else actions.startMaintenance) {
                Text(stringResource(if (active) R.string.maintenance_end else R.string.maintenance_start))
            }
        }
    }
}

@Composable
private fun DnsProviderPicker(selected: DnsProvider, onSelect: (DnsProvider) -> Unit) {
    Column {
        Text(stringResource(R.string.dns_provider_title), style = MaterialTheme.typography.titleMedium)
        DnsProvider.entries.forEach { provider ->
            val (name, description) = when (provider) {
                DnsProvider.CLEANBROWSING_FAMILY -> R.string.dns_cleanbrowsing to R.string.dns_cleanbrowsing_desc
                DnsProvider.ADGUARD_FAMILY -> R.string.dns_adguard to R.string.dns_adguard_desc
            }
            ListItem(
                headlineContent = { Text(stringResource(name)) },
                supportingContent = { Text(stringResource(description)) },
                leadingContent = { RadioButton(selected = provider == selected, onClick = null) },
                modifier = Modifier.selectable(
                    selected = provider == selected,
                    role = Role.RadioButton,
                    onClick = { onSelect(provider) },
                ),
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

@Composable
private fun ListLink(@StringRes titleRes: Int, count: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(titleRes)) },
        supportingContent = { Text(stringResource(R.string.list_count, count)) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
