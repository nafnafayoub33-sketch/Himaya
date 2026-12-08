package com.hmaya.guard.data

import android.content.res.AssetManager
import android.util.Log
import com.hmaya.guard.core.filter.DomainMatcher
import com.hmaya.guard.core.filter.FilterPolicy
import com.hmaya.guard.core.filter.KeywordMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the lists shipped in assets/blocklist and merges them with the parent's lists. */
class BlocklistRepository(private val assets: AssetManager) {

    data class Bundled(val domains: List<String>, val keywords: List<String>) {
        fun toPolicy(lists: FilterLists) = FilterPolicy(
            domains = DomainMatcher(
                blocked = domains + lists.blockedDomains,
                allowed = lists.allowedDomains,
            ),
            keywords = KeywordMatcher.fromEntries(keywords + lists.keywords),
        )
    }

    suspend fun loadBundled(): Bundled = withContext(Dispatchers.IO) {
        Bundled(domains = readEntries(DOMAINS_FILE), keywords = readEntries(KEYWORDS_FILE))
    }

    private fun readEntries(path: String): List<String> = try {
        assets.open(path).bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        }
    } catch (e: java.io.IOException) {
        Log.e(TAG, "Cannot read $path", e)
        emptyList()
    }

    private companion object {
        const val TAG = "BlocklistRepository"
        const val DOMAINS_FILE = "blocklist/domains.txt"
        const val KEYWORDS_FILE = "blocklist/keywords.txt"
    }
}
