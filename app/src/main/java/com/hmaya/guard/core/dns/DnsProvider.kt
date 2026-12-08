package com.hmaya.guard.core.dns

/**
 * Upstream family-safe DNS services. They block adult sites (millions of domains,
 * kept up to date by the provider) and force SafeSearch on search engines.
 */
enum class DnsProvider(val servers: List<String>) {
    /** Adult content, proxies/VPNs and mixed-content sites; SafeSearch on Google, Bing and YouTube. */
    CLEANBROWSING_FAMILY(listOf("185.228.168.168", "185.228.169.168")),

    /** Adult content, ads and trackers; Safe Search / Safe Mode where possible. */
    ADGUARD_FAMILY(listOf("94.140.14.15", "94.140.15.16")),
    ;

    /** Servers to try in order: this provider first, then the other family provider as backup. */
    fun serversWithFallback(): List<String> =
        servers + entries.filter { it != this }.flatMap { it.servers }

    companion object {
        val DEFAULT = CLEANBROWSING_FAMILY

        fun fromName(name: String?): DnsProvider = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Public resolvers that apps or browsers could use directly to bypass the filter.
 * The VPN routes them into the tunnel: plain DNS to them is answered by the filter,
 * anything else (DNS-over-HTTPS/TLS) is dropped.
 */
object BypassResolvers {
    val IPV4: List<String> = listOf(
        "8.8.8.8", "8.8.4.4",                  // Google
        "1.1.1.1", "1.0.0.1",                  // Cloudflare
        "9.9.9.9", "149.112.112.112",          // Quad9
        "208.67.222.222", "208.67.220.220",    // OpenDNS
        "94.140.14.14", "94.140.15.15",        // AdGuard (default, no adult filter)
        "94.140.14.140", "94.140.14.141",      // AdGuard (unfiltered)
        "185.228.168.9", "185.228.169.9",      // CleanBrowsing security (no adult filter)
        "76.76.2.0", "76.76.10.0",             // Control D
        "185.222.222.222", "45.11.45.11",      // DNS.SB
        "8.26.56.26", "8.20.247.20",           // Comodo
    )
}
