package io.github.harshaggarwal18.nomi.core

import org.json.JSONObject

/**
 * "Is there a newer Nomi?" GitHub's latest full release, read from its public API.
 * Only links into this repo's own releases are ever trusted, so a strange reply can't send you elsewhere.
 */
object Updates {
    const val REPO = "HarshAggarwal18/Nomi"
    const val LATEST_API = "https://api.github.com/repos/$REPO/releases/latest"
    const val LATEST_PAGE = "https://github.com/$REPO/releases/latest"
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
    private const val PAGES = "https://github.com/$REPO/releases/"

    /** [apkUrl] is null when the release has no APK; then [pageUrl] is the place to go. */
    data class Release(val version: String, val apkUrl: String?, val pageUrl: String)

    /** "v1.2.3", "1.2", "1.0.0-beta" → [1, 2, 3], [1, 2], [1, 0, 0]. Null if it isn't a version. */
    fun parts(version: String): List<Int>? {
        val core = version.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        if (core.isEmpty()) return null
        return core.split('.').map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
    }

    /** True only when [latest] is a higher version than [current]; anything unreadable is "not newer". */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parts(latest) ?: return false
        val b = parts(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Reads GitHub's /releases/latest reply. Drafts and pre-releases don't count. */
    fun parseLatest(json: String): Release? = runCatching {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val tag = o.optString("tag_name").takeIf { parts(it) != null } ?: return null
        val page = o.optString("html_url").takeIf { it.startsWith(PAGES) } ?: LATEST_PAGE
        val assets = o.optJSONArray("assets")
        var apk: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val url = a.optString("browser_download_url")
                if (a.optString("name").endsWith(".apk") && url.startsWith(DOWNLOADS) && url.endsWith(".apk")) {
                    apk = url
                    break
                }
            }
        }
        Release(tag.removePrefix("v").removePrefix("V"), apk, page)
    }.getOrNull()
}
