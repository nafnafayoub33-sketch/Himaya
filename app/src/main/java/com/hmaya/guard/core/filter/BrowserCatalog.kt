package com.hmaya.guard.core.filter

/**
 * Known browsers and the view id of their address bar. Best effort: browsers can
 * rename ids in updates. Sites in unknown browsers are still blocked by the DNS filter.
 */
object BrowserCatalog {

    private val addressBarIds: Map<String, List<String>> = buildMap {
        listOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
            "com.brave.browser", "com.microsoft.emmx", "com.kiwibrowser.browser", "com.vivaldi.browser",
        ).forEach { put(it, listOf("$it:id/url_bar")) }
        put("com.sec.android.app.sbrowser", listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"))
        listOf("org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix").forEach {
            put(it, listOf("$it:id/mozac_browser_toolbar_url_view", "$it:id/mozac_browser_toolbar_edit_url_view"))
        }
        listOf("com.opera.browser", "com.opera.mini.native").forEach { put(it, listOf("$it:id/url_field")) }
        put("com.duckduckgo.mobile.android", listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"))
    }

    fun isBrowser(packageName: String): Boolean = packageName in addressBarIds

    fun addressBarIds(packageName: String): List<String> = addressBarIds[packageName].orEmpty()
}
