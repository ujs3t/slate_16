package com.example.data.albox

import com.example.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** One row of the search results (same fields app.js reads). */
data class SearchItem(
    val id: String,
    val title: String,
    val year: String,
    val isSeries: Boolean,
    val image: String,
)

/**
 * Native client for the Albox cinema API. The URLs and response fields are the
 * same ones the web UI's fetch() interceptor in bridge.js / app.js uses.
 */
object AlboxApi {
    private const val BASE = "https://cinema.albox.co"

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    suspend fun search(term: String): List<SearchItem> = withContext(Dispatchers.IO) {
        val url = "$BASE/api/v4/search?term=${encode(term)}&page_number=1&page_size=10".toHttpUrl()
        val json = getJson(url)
        val results = json.optJSONArray("results") ?: JSONArray()
        List(results.length()) { results.getJSONObject(it) }.map { o ->
            SearchItem(
                id = o.optString("id"),
                title = o.optString("title"),
                year = o.optString("year"),
                isSeries = o.optString("type") == "SERIES",
                image = o.optJSONObject("style")?.optString("image").orEmpty(),
            )
        }
    }

    private fun getJson(url: HttpUrl): JSONObject {
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        Http.client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            return JSONObject(body)
        }
    }
}
