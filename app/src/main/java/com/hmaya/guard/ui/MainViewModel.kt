package com.hmaya.guard.ui

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.hmaya.guard.AppContainer
import com.hmaya.guard.HmayaApp
import com.hmaya.guard.core.dns.DnsProvider
import com.hmaya.guard.core.filter.DomainMatcher
import com.hmaya.guard.core.security.PinHasher
import com.hmaya.guard.data.GuardSettings
import com.hmaya.guard.data.InstalledApp
import com.hmaya.guard.data.InstalledAppsRepository
import com.hmaya.guard.data.SettingsRepository.PinCheck
import com.hmaya.guard.system.ProtectionStatus
import com.hmaya.guard.vpn.FilterVpnService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class Page { HOME, BLOCKED_SITES, ALLOWED_SITES, KEYWORDS, BLOCKED_APPS, CHANGE_PIN }

sealed interface PinMessage {
    data object InvalidFormat : PinMessage
    data object Mismatch : PinMessage
    data class Wrong(val attemptsLeft: Int) : PinMessage
    data class LockedOut(val until: Long) : PinMessage
    data object Changed : PinMessage
}

data class Session(
    val unlocked: Boolean = false,
    val page: Page = Page.HOME,
    val pinMessage: PinMessage? = null,
    val busy: Boolean = false,
)

data class UiState(
    val settings: GuardSettings? = null,
    val session: Session = Session(),
    val status: ProtectionStatus = ProtectionStatus(),
)

class MainViewModel(
    private val container: AppContainer,
    private val installedApps: InstalledAppsRepository,
) : ViewModel() {

    private val repository = container.settingsRepository
    private val session = MutableStateFlow(Session())
    private val status = MutableStateFlow(container.statusChecker.check())
    private val apps = MutableStateFlow<List<InstalledApp>?>(null)

    /** Lets the parent leave for a system screen once without being locked out on return. */
    private var returnPassUntil = 0L

    val uiState: StateFlow<UiState> = combine(container.settings, session, status) { settings, currentSession, currentStatus ->
        UiState(settings, currentSession, currentStatus)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    val installedAppList: StateFlow<List<InstalledApp>?> = apps.asStateFlow()

    init {
        viewModelScope.launch { FilterVpnService.state.collect { refreshStatus() } }
    }

    // ---- Session -----------------------------------------------------------------------------

    fun createPin(pin: String, confirmation: String) {
        when {
            !PinHasher.isValidFormat(pin) -> showPinMessage(PinMessage.InvalidFormat)
            pin != confirmation -> showPinMessage(PinMessage.Mismatch)
            else -> runBusy {
                if (repository.createPin(pin)) session.update { it.copy(unlocked = true, pinMessage = null) }
            }
        }
    }

    fun unlock(pin: String) = runBusy {
        when (val result = repository.verifyPin(pin)) {
            PinCheck.Success -> session.update { Session(unlocked = true) }
            is PinCheck.Wrong -> showPinMessage(PinMessage.Wrong(result.attemptsBeforeLock))
            is PinCheck.LockedOut -> showPinMessage(PinMessage.LockedOut(result.until))
        }
    }

    fun changePin(pin: String, confirmation: String) {
        when {
            !PinHasher.isValidFormat(pin) -> showPinMessage(PinMessage.InvalidFormat)
            pin != confirmation -> showPinMessage(PinMessage.Mismatch)
            else -> runBusy {
                repository.changePin(pin)
                session.update { it.copy(page = Page.HOME, pinMessage = PinMessage.Changed) }
            }
        }
    }

    fun lock() = session.update { Session() }

    /** Explicit "Lock" button: the parent is done, so the phone settings are locked again too. */
    fun lockAndSecure() {
        lock()
        viewModelScope.launch { repository.endMaintenance() }
    }

    fun open(page: Page) = session.update { it.copy(page = page, pinMessage = null) }

    /** Called when the app goes to the background: the parent area locks itself. */
    fun onAppHidden() {
        if (SystemClock.elapsedRealtime() > returnPassUntil) lock()
    }

    fun onAppVisible() {
        returnPassUntil = 0L
        refreshStatus()
    }

    /**
     * Opens a system screen (VPN, accessibility, device admin...). The phone settings are
     * unlocked first, otherwise the guard would close them, and the parent area stays
     * open when the parent comes back.
     */
    fun openSystemScreen(open: () -> Unit) {
        returnPassUntil = SystemClock.elapsedRealtime() + RETURN_PASS_MS
        viewModelScope.launch {
            if (container.settings.value?.maintenance?.isActive(System.currentTimeMillis()) != true) {
                repository.startMaintenance(SYSTEM_SCREEN_MINUTES)
                withTimeoutOrNull(1_000) {
                    container.settings.first { it?.maintenance?.isActive(System.currentTimeMillis()) == true }
                }
            }
            open()
        }
    }

    fun refreshStatus() {
        status.value = container.statusChecker.check()
    }

    // ---- Protection --------------------------------------------------------------------------

    /** Called once the VPN permission is granted (or was already). */
    fun startFilter() = viewModelScope.launch {
        container.protectionController.ensureFilterRunning(repository.settings.first())
    }

    fun setProtectionEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setProtectionEnabled(enabled)
        if (enabled) {
            container.protectionController.ensureFilterRunning(repository.settings.first())
        } else {
            container.protectionController.stopFilter()
        }
    }

    fun startMaintenance() = viewModelScope.launch { repository.startMaintenance(MAINTENANCE_MINUTES) }

    fun endMaintenance() = viewModelScope.launch { repository.endMaintenance() }

    fun setDnsProvider(provider: DnsProvider) = viewModelScope.launch { repository.setDnsProvider(provider) }

    fun setMonitorTyping(enabled: Boolean) = viewModelScope.launch { repository.setMonitorTyping(enabled) }

    // ---- Lists (each add returns false when the input is invalid) ------------------------------

    fun addBlockedSite(input: String): Boolean = addDomain(input) { repository.setBlockedDomain(it, true) }

    fun removeBlockedSite(domain: String) = viewModelScope.launch { repository.setBlockedDomain(domain, false) }

    fun addAllowedSite(input: String): Boolean = addDomain(input) { repository.setAllowedDomain(it, true) }

    fun removeAllowedSite(domain: String) = viewModelScope.launch { repository.setAllowedDomain(domain, false) }

    fun addKeyword(input: String): Boolean {
        val keyword = input.trim()
        if (keyword.removePrefix("=").removePrefix("~").trim().length < MIN_KEYWORD_LENGTH) return false
        viewModelScope.launch { repository.setKeyword(keyword, true) }
        return true
    }

    fun removeKeyword(keyword: String) = viewModelScope.launch { repository.setKeyword(keyword, false) }

    fun setAppBlocked(packageName: String, blocked: Boolean) =
        viewModelScope.launch { repository.setAppBlocked(packageName, blocked) }

    fun loadInstalledApps() {
        if (apps.value != null) return
        viewModelScope.launch { apps.value = installedApps.launchableApps() }
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private fun addDomain(input: String, save: suspend (String) -> Unit): Boolean {
        val domain = DomainMatcher.normalizeDomain(input) ?: return false
        viewModelScope.launch { save(domain) }
        return true
    }

    private fun showPinMessage(message: PinMessage) = session.update { it.copy(pinMessage = message) }

    private fun runBusy(block: suspend () -> Unit) = viewModelScope.launch {
        if (session.value.busy) return@launch
        session.update { it.copy(busy = true, pinMessage = null) }
        try {
            block()
        } finally {
            session.update { it.copy(busy = false) }
        }
    }

    companion object {
        private const val MAINTENANCE_MINUTES = 15
        private const val SYSTEM_SCREEN_MINUTES = 10
        private const val RETURN_PASS_MS = 10 * 60_000L
        private const val MIN_KEYWORD_LENGTH = 2

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HmayaApp
                MainViewModel(app.container, InstalledAppsRepository(app))
            }
        }
    }
}
