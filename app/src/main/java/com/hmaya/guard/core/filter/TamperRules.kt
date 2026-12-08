package com.hmaya.guard.core.filter

/**
 * Decides when a system screen must be closed because a child could use it to
 * disable or uninstall the protection. Pure logic, fed with what the
 * accessibility service reads on screen, so it can be unit-tested.
 */
object TamperRules {

    const val VPN_DIALOGS_PACKAGE = "com.android.vpndialogs"

    private val protectedPackages = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.google.android.apps.wellbeing",
        "com.samsung.android.forest",
        "com.samsung.android.lool",
        VPN_DIALOGS_PACKAGE,
    )

    /** Android's own view ids for the "Private DNS" dialog (AOSP based settings). */
    private const val PRIVATE_DNS_VIEW_ID = "private_dns"

    fun isProtectedPackage(packageName: String): Boolean = packageName in protectedPackages

    fun shouldBlock(
        packageName: String,
        screenTexts: List<String>,
        viewIds: List<String>,
        appLabel: String,
    ): Boolean {
        if (!isProtectedPackage(packageName)) return false
        // Any VPN consent/disconnect dialog: connecting another VPN would replace the filter.
        if (packageName == VPN_DIALOGS_PACKAGE) return true
        if (viewIds.any { it.contains(PRIVATE_DNS_VIEW_ID, ignoreCase = true) }) return true
        // App info, uninstall dialog, accessibility toggle, device admin, VPN list...
        return screenTexts.any { it.contains(appLabel, ignoreCase = true) }
    }
}
