package com.hmaya.guard

import android.content.Context
import com.hmaya.guard.core.filter.FilterPolicy
import com.hmaya.guard.data.BlocklistRepository
import com.hmaya.guard.data.GuardSettings
import com.hmaya.guard.data.SettingsRepository
import com.hmaya.guard.data.settingsDataStore
import com.hmaya.guard.system.ProtectionController
import com.hmaya.guard.system.ProtectionStatusChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Manual dependency injection: one instance per process, created by [HmayaApp].
 * The VPN service, the accessibility service and the UI all share these objects.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** Lives as long as the process; used to keep [settings] and [policy] hot. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository = SettingsRepository(appContext.settingsDataStore)

    private val blocklistRepository = BlocklistRepository(appContext.assets)

    /** Latest settings; null until they are read from disk for the first time. */
    val settings: StateFlow<GuardSettings?> =
        settingsRepository.settings.stateIn(appScope, SharingStarted.Eagerly, null)

    /** Rules used by the DNS filter and the guard, rebuilt only when the lists change. */
    val policy: StateFlow<FilterPolicy> = combine(
        flow { emit(blocklistRepository.loadBundled()) },
        settingsRepository.settings.map { it.lists }.distinctUntilChanged(),
    ) { bundled, lists -> bundled.toPolicy(lists) }
        .flowOn(Dispatchers.Default)
        .stateIn(appScope, SharingStarted.Eagerly, FilterPolicy.ALLOW_ALL)

    val statusChecker = ProtectionStatusChecker(appContext)

    val protectionController = ProtectionController(appContext, settings)
}
