package com.hmaya.guard.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hmaya.guard.core.dns.DnsProvider
import com.hmaya.guard.core.security.LockoutPolicy
import com.hmaya.guard.core.security.MaintenanceWindow
import com.hmaya.guard.core.security.PinHasher
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hmaya_settings")

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    sealed interface PinCheck {
        data object Success : PinCheck
        data class Wrong(val attemptsBeforeLock: Int) : PinCheck
        data class LockedOut(val until: Long) : PinCheck
    }

    val settings: Flow<GuardSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map(::toSettings)

    // ---- PIN -------------------------------------------------------------------------------

    /** Creates the first PIN. Never overwrites an existing one. Opens a setup window. */
    suspend fun createPin(pin: String, now: Long = System.currentTimeMillis()): Boolean {
        require(PinHasher.isValidFormat(pin)) { "Invalid PIN format" }
        val hashed = withContext(Dispatchers.Default) { PinHasher.hash(pin) }
        var created = false
        dataStore.edit { prefs ->
            if (prefs[Keys.PIN_HASH] != null) return@edit
            prefs.storePin(hashed)
            prefs[Keys.PROTECTION_ENABLED] = true
            prefs.storeMaintenance(MaintenanceWindow.startingAt(now, SETUP_WINDOW_MINUTES))
            created = true
        }
        return created
    }

    /** Only reachable from the unlocked parent dashboard. */
    suspend fun changePin(newPin: String) {
        require(PinHasher.isValidFormat(newPin)) { "Invalid PIN format" }
        val hashed = withContext(Dispatchers.Default) { PinHasher.hash(newPin) }
        dataStore.edit { it.storePin(hashed) }
    }

    suspend fun verifyPin(pin: String, now: Long = System.currentTimeMillis()): PinCheck {
        val current = settings.first()
        val stored = current.pin ?: return PinCheck.Wrong(LockoutPolicy.FREE_ATTEMPTS)
        if (now < current.pinLockedUntil) return PinCheck.LockedOut(current.pinLockedUntil)

        val correct = withContext(Dispatchers.Default) { PinHasher.verify(pin, stored) }
        var result: PinCheck = PinCheck.Success
        dataStore.edit { prefs ->
            if (correct) {
                prefs[Keys.FAILED_ATTEMPTS] = 0
                prefs[Keys.LOCKED_UNTIL] = 0L
                return@edit
            }
            val failed = (prefs[Keys.FAILED_ATTEMPTS] ?: 0) + 1
            prefs[Keys.FAILED_ATTEMPTS] = failed
            val lockMs = LockoutPolicy.lockDurationMs(failed)
            result = if (lockMs > 0) {
                prefs[Keys.LOCKED_UNTIL] = now + lockMs
                PinCheck.LockedOut(now + lockMs)
            } else {
                PinCheck.Wrong(LockoutPolicy.FREE_ATTEMPTS - failed)
            }
        }
        return result
    }

    // ---- Protection --------------------------------------------------------------------------

    suspend fun startMaintenance(minutes: Int, now: Long = System.currentTimeMillis()) {
        dataStore.edit { it.storeMaintenance(MaintenanceWindow.startingAt(now, minutes)) }
    }

    suspend fun endMaintenance() {
        dataStore.edit { it.storeMaintenance(MaintenanceWindow.NONE) }
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PROTECTION_ENABLED] = enabled }
    }

    suspend fun setDnsProvider(provider: DnsProvider) {
        dataStore.edit { it[Keys.DNS_PROVIDER] = provider.name }
    }

    suspend fun setMonitorTyping(enabled: Boolean) {
        dataStore.edit { it[Keys.MONITOR_TYPING] = enabled }
    }

    // ---- Lists -------------------------------------------------------------------------------

    suspend fun setBlockedDomain(domain: String, blocked: Boolean) = updateSet(Keys.BLOCKED_DOMAINS, domain, blocked)

    suspend fun setAllowedDomain(domain: String, allowed: Boolean) = updateSet(Keys.ALLOWED_DOMAINS, domain, allowed)

    suspend fun setKeyword(keyword: String, present: Boolean) = updateSet(Keys.KEYWORDS, keyword, present)

    suspend fun setAppBlocked(packageName: String, blocked: Boolean) = updateSet(Keys.BLOCKED_APPS, packageName, blocked)

    private suspend fun updateSet(key: Preferences.Key<Set<String>>, value: String, present: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[key].orEmpty()
            prefs[key] = if (present) current + value else current - value
        }
    }

    // ---- Mapping -----------------------------------------------------------------------------

    private fun toSettings(prefs: Preferences): GuardSettings {
        val hash = prefs[Keys.PIN_HASH]
        val salt = prefs[Keys.PIN_SALT]
        return GuardSettings(
            pin = if (hash != null && salt != null) PinHasher.HashedPin(hash, salt) else null,
            failedPinAttempts = prefs[Keys.FAILED_ATTEMPTS] ?: 0,
            pinLockedUntil = prefs[Keys.LOCKED_UNTIL] ?: 0L,
            protectionEnabled = prefs[Keys.PROTECTION_ENABLED] ?: true,
            maintenance = MaintenanceWindow(
                startedAt = prefs[Keys.MAINTENANCE_START] ?: 0L,
                endsAt = prefs[Keys.MAINTENANCE_END] ?: 0L,
            ),
            dnsProvider = DnsProvider.fromName(prefs[Keys.DNS_PROVIDER]),
            lists = FilterLists(
                blockedDomains = prefs[Keys.BLOCKED_DOMAINS].orEmpty(),
                allowedDomains = prefs[Keys.ALLOWED_DOMAINS].orEmpty(),
                keywords = prefs[Keys.KEYWORDS].orEmpty(),
            ),
            blockedApps = prefs[Keys.BLOCKED_APPS].orEmpty(),
            monitorTyping = prefs[Keys.MONITOR_TYPING] ?: true,
        )
    }

    private fun MutablePreferences.storePin(hashed: PinHasher.HashedPin) {
        this[Keys.PIN_HASH] = hashed.hash
        this[Keys.PIN_SALT] = hashed.salt
        this[Keys.FAILED_ATTEMPTS] = 0
        this[Keys.LOCKED_UNTIL] = 0L
    }

    private fun MutablePreferences.storeMaintenance(window: MaintenanceWindow) {
        this[Keys.MAINTENANCE_START] = window.startedAt
        this[Keys.MAINTENANCE_END] = window.endsAt
    }

    private object Keys {
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val LOCKED_UNTIL = longPreferencesKey("pin_locked_until")
        val PROTECTION_ENABLED = booleanPreferencesKey("protection_enabled")
        val MAINTENANCE_START = longPreferencesKey("maintenance_start")
        val MAINTENANCE_END = longPreferencesKey("maintenance_end")
        val DNS_PROVIDER = stringPreferencesKey("dns_provider")
        val BLOCKED_DOMAINS = stringSetPreferencesKey("blocked_domains")
        val ALLOWED_DOMAINS = stringSetPreferencesKey("allowed_domains")
        val KEYWORDS = stringSetPreferencesKey("keywords")
        val BLOCKED_APPS = stringSetPreferencesKey("blocked_apps")
        val MONITOR_TYPING = booleanPreferencesKey("monitor_typing")
    }

    companion object {
        const val SETUP_WINDOW_MINUTES = 20
    }
}
