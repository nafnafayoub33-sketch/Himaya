package com.hmaya.guard.guard

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.hmaya.guard.R
import com.hmaya.guard.appContainer
import com.hmaya.guard.core.filter.BrowserCatalog
import com.hmaya.guard.core.filter.FilterPolicy
import com.hmaya.guard.core.filter.TamperRules
import com.hmaya.guard.data.GuardSettings

/**
 * On-screen guard. It:
 * - checks browser address bars and typed text for adult keywords;
 * - closes apps the parent blocked;
 * - closes system screens that could disable or uninstall the protection;
 * - restarts the DNS filter if it stopped (watchdog).
 * Nothing is stored or sent anywhere: every check happens on the device, in memory.
 */
class GuardAccessibilityService : AccessibilityService() {

    private enum class Exit { BACK, HOME }

    private val container by lazy { appContainer }
    private val appLabel by lazy { getString(R.string.app_name) }
    private val handler = Handler(Looper.getMainLooper())

    private var lastBlockAt = 0L
    private var lastWatchdogAt = 0L
    private val lastInspectionAt = HashMap<String, Long>()
    private val pendingInspections = HashSet<String>()
    private val lastAddressByBrowser = HashMap<String, String>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        container.protectionController.ensureFilterRunning()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val sourcePackage = event.packageName?.toString() ?: return
        if (sourcePackage == packageName) return
        val settings = container.settings.value ?: return

        runWatchdog(settings)
        if (!settings.isGuardActive(System.currentTimeMillis())) return

        when {
            sourcePackage in settings.blockedApps -> block(Exit.HOME)
            TamperRules.isProtectedPackage(sourcePackage) -> inspectSoon(sourcePackage)
            BrowserCatalog.isBrowser(sourcePackage) -> inspectSoon(sourcePackage)
        }

        if (settings.monitorTyping &&
            event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED &&
            !event.isPassword
        ) {
            val typed = event.text.joinToString(" ")
            if (container.policy.value.checkText(typed) is FilterPolicy.Verdict.Block) block(Exit.BACK)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * Inspects now (at most every [INSPECTION_INTERVAL_MS]) and once more shortly after,
     * so the final state of a screen that is still loading is never missed.
     */
    private fun inspectSoon(targetPackage: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - (lastInspectionAt[targetPackage] ?: 0L) >= INSPECTION_INTERVAL_MS) {
            lastInspectionAt[targetPackage] = now
            inspect(targetPackage)
        }
        if (pendingInspections.add(targetPackage)) {
            handler.postDelayed({
                pendingInspections.remove(targetPackage)
                lastInspectionAt[targetPackage] = SystemClock.elapsedRealtime()
                inspect(targetPackage)
            }, INSPECTION_INTERVAL_MS)
        }
    }

    private fun inspect(targetPackage: String) {
        val settings = container.settings.value ?: return
        if (!settings.isGuardActive(System.currentTimeMillis())) return
        val root = rootInActiveWindow
        val rootPackage = root?.packageName?.toString()

        if (TamperRules.isProtectedPackage(targetPackage)) {
            // The VPN dialog must be closed even if the active window cannot be read.
            val screen = if (rootPackage == targetPackage && root != null) ScreenSnapshot.capture(root) else ScreenSnapshot.EMPTY
            if (targetPackage == TamperRules.VPN_DIALOGS_PACKAGE || rootPackage == targetPackage) {
                if (TamperRules.shouldBlock(targetPackage, screen.texts, screen.viewIds, appLabel)) block(Exit.HOME)
            }
            return
        }
        if (root != null && rootPackage == targetPackage) inspectBrowser(targetPackage, root)
    }

    private fun inspectBrowser(browserPackage: String, root: AccessibilityNodeInfo) {
        val address = BrowserCatalog.addressBarIds(browserPackage).firstNotNullOfOrNull { id ->
            root.findAccessibilityNodeInfosByViewId(id).firstOrNull()?.text?.toString()
        } ?: return
        if (address == lastAddressByBrowser[browserPackage]) return
        lastAddressByBrowser[browserPackage] = address

        if (container.policy.value.checkUrl(address) is FilterPolicy.Verdict.Block) {
            lastAddressByBrowser.remove(browserPackage) // check again if the child comes back to it
            block(Exit.BACK)
        }
    }

    private fun block(exit: Exit) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < BLOCK_COOLDOWN_MS) return
        lastBlockAt = now
        performGlobalAction(if (exit == Exit.BACK) GLOBAL_ACTION_BACK else GLOBAL_ACTION_HOME)
        try {
            startActivity(BlockedActivity.intent(this))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot show the block screen", e)
        }
    }

    private fun runWatchdog(settings: GuardSettings) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastWatchdogAt < WATCHDOG_INTERVAL_MS) return
        lastWatchdogAt = now
        container.protectionController.ensureFilterRunning(settings)
    }

    private companion object {
        const val TAG = "GuardService"
        const val INSPECTION_INTERVAL_MS = 350L
        const val BLOCK_COOLDOWN_MS = 1_500L
        const val WATCHDOG_INTERVAL_MS = 30_000L
    }
}

/** Texts and view ids visible on a screen, read with a node limit to stay fast. */
internal class ScreenSnapshot(val texts: List<String>, val viewIds: List<String>) {

    companion object {
        private const val MAX_NODES = 400
        val EMPTY = ScreenSnapshot(emptyList(), emptyList())

        fun capture(root: AccessibilityNodeInfo): ScreenSnapshot {
            val texts = ArrayList<String>()
            val viewIds = ArrayList<String>()
            val pending = ArrayDeque<AccessibilityNodeInfo>().apply { addLast(root) }
            var visited = 0
            while (pending.isNotEmpty() && visited < MAX_NODES) {
                val node = pending.removeLast()
                visited++
                node.text?.let { texts += it.toString() }
                node.contentDescription?.let { texts += it.toString() }
                node.viewIdResourceName?.let { viewIds += it }
                for (i in 0 until node.childCount) node.getChild(i)?.let { pending.addLast(it) }
            }
            return ScreenSnapshot(texts, viewIds)
        }
    }
}
