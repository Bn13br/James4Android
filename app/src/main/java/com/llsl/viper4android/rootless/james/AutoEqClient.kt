package com.llsl.viper4android.rootless.james

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client of the AutoEQ web service that RootlessJamesDSP uses (https://github.com/timschneeb/AutoEqApi):
 *
 *   GET {base}/results/search/{query}  ->  [{"n": name, "s": source, "r": rank, "i": id}, ...]
 *   GET {base}/results/{id}            ->  text/plain "GraphicEQ: 20 -1.2; 21 ..."
 */
object AutoEqClient {
    const val DEFAULT_URL = "https://aeq.timschneeberger.me/"

    data class Entry(
        val name: String,
        val source: String,
        val rank: Int,
        val id: Long,
    )

    data class SearchResult(
        val entries: List<Entry>,
        /** The server had more matches than it returned. */
        val partial: Boolean,
    )

    private fun base(url: String): String {
        val u = url.trim().ifEmpty { DEFAULT_URL }
        return if (u.endsWith("/")) u else "$u/"
    }

    private fun get(address: String): Pair<HttpURLConnection, String> {
        val conn = URL(address).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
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

    /** Blocking: call off the main thread. */
    @Throws(IOException::class)
    fun search(
        baseUrl: String,
        query: String,
    ): SearchResult {
        val q = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val (conn, body) = get(base(baseUrl) + "results/search/" + q)
        val partial = conn.getHeaderField("X-Partial-Result") == "1"
        return try {
            val arr = JSONArray(body)
            val list =
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Entry(o.optString("n"), o.optString("s"), o.optInt("r"), o.optLong("i"))
                }
            SearchResult(list, partial)
        } catch (e: org.json.JSONException) {
            throw IOException("bad response")
        }
    }

    /** The GraphicEQ text of a result. Blocking. */
    @Throws(IOException::class)
    fun fetch(
        baseUrl: String,
        id: Long,
    ): String {
        val (_, body) = get(base(baseUrl) + "results/" + id)
        if (!body.trimStart().startsWith("GraphicEQ", ignoreCase = true)) throw IOException("bad response")
        return body.trim()
    }
}
