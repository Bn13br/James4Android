package com.llsl.viper4android.rootless.james

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * AutoEQ profile search for the JamesDSP Graphic EQ.
 *
 * Two kinds of source, picked from the address:
 *  - The public AutoEQ repository (default): the profile list is `results/INDEX.md` and each profile has a
 *    `<name> GraphicEQ.txt` file next to it. This needs no special server.
 *  - A server that implements https://github.com/timschneeb/AutoEqApi (`results/search/{query}` and
 *    `results/{id}`). Note that the public instance of that service only answers the official
 *    RootlessJamesDSP app, so this is meant for a self-hosted copy.
 */
object AutoEqClient {
    const val DEFAULT_URL = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"

    /** Address used by older builds; it rejects other apps with HTTP 404, so it is treated as the default. */
    private const val LEGACY_URL_HOST = "aeq.timschneeberger.me"

    private const val LIMIT = 100

    data class Entry(
        val name: String,
        val source: String,
        val rank: Int,
        /** Repository path (repository mode) or numeric id (API mode). */
        val id: String,
    )

    data class SearchResult(
        val entries: List<Entry>,
        /** There were more matches than [LIMIT]. */
        val partial: Boolean,
    )

    fun normalize(url: String): String {
        val u = url.trim()
        if (u.isEmpty() || u.contains(LEGACY_URL_HOST)) return DEFAULT_URL
        return if (u.endsWith("/")) u else "$u/"
    }

    private fun isRepository(base: String) = base.contains("raw.githubusercontent.com") || base.contains("github.com")

    private fun get(address: String): Pair<HttpURLConnection, String> {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "James4Android")
        try {
            val code = conn.responseCode
            if (code != 200) throw IOException("HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return conn to body
        } finally {
            conn.disconnect()
        }
    }

    // ---- repository mode --------------------------------------------------------------------------------

    @Volatile private var indexCache: Pair<String, List<Entry>>? = null

    private fun loadIndex(base: String): List<Entry> {
        indexCache?.let { if (it.first == base) return it.second }
        val (_, body) = get(base + "INDEX.md")
        val list = ArrayList<Entry>(8000)
        for (line in body.lineSequence()) {
            if (!line.startsWith("- [")) continue
            val split = line.indexOf("](./")
            val end = line.lastIndexOf(") by ")
            if (split < 0 || end < split) continue
            val name = line.substring(3, split)
            val path = line.substring(split + 4, end)
            val by = line.substring(end + 5).trim()
            list.add(Entry(name, by, 0, path))
        }
        if (list.isEmpty()) throw IOException("bad response")
        indexCache = base to list
        return list
    }

    private fun searchRepository(
        base: String,
        query: String,
    ): SearchResult {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val q = words.joinToString(" ")
        val matches =
            loadIndex(base)
                .filter { e ->
                    val n = e.name.lowercase()
                    words.all { it in n }
                }.sortedWith(
                    compareBy<Entry>(
                        { if (it.name.lowercase() == q) 0 else if (it.name.lowercase().startsWith(q)) 1 else 2 },
                        { it.name.length },
                        { it.name.lowercase() },
                    ),
                )
        val top = matches.take(LIMIT).mapIndexed { i, e -> e.copy(rank = i + 1) }
        return SearchResult(top, matches.size > LIMIT)
    }

    private fun fetchRepository(
        base: String,
        path: String,
    ): String {
        // The index already holds the path percent-encoded; the file is "<last segment> GraphicEQ.txt".
        val last = path.substringAfterLast('/')
        val (_, body) = get("$base$path/$last%20GraphicEQ.txt")
        return body
    }

    // ---- AutoEqApi server mode --------------------------------------------------------------------------

    private fun searchApi(
        base: String,
        query: String,
    ): SearchResult {
        val q = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val (conn, body) = get(base + "results/search/" + q)
        val partial = conn.getHeaderField("X-Partial-Result") == "1"
        return try {
            val arr = JSONArray(body)
            val list =
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Entry(o.optString("n"), o.optString("s"), o.optInt("r"), o.optLong("i").toString())
                }
            SearchResult(list, partial)
        } catch (e: org.json.JSONException) {
            throw IOException("bad response")
        }
    }

    // ---- public ------------------------------------------------------------------------------------------

    /** Blocking: call off the main thread. */
    @Throws(IOException::class)
    fun search(
        baseUrl: String,
        query: String,
    ): SearchResult {
        val base = normalize(baseUrl)
        return if (isRepository(base)) searchRepository(base, query) else searchApi(base, query)
    }

    /** The GraphicEQ text of a result. Blocking. */
    @Throws(IOException::class)
    fun fetch(
        baseUrl: String,
        id: String,
    ): String {
        val base = normalize(baseUrl)
        val body = if (isRepository(base)) fetchRepository(base, id) else get(base + "results/" + id).second
        if (!body.trimStart().startsWith("GraphicEQ", ignoreCase = true)) throw IOException("bad response")
        return body.trim()
    }
}
