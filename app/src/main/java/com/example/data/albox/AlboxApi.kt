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
import java.time.Instant
import java.time.ZoneId

/** One row of the search results (same fields app.js reads). */
data class SearchItem(
    val id: String,
    val title: String,
    val year: String,
    val isSeries: Boolean,
    val image: String,
)

/** The `post_info` block of /details. */
data class PostInfo(
    val title: String,
    val image: String,
    val backgroundImage: String,
    val releaseYear: String,
    val type: String,
    val lengthSec: Long,
    val rating: String,
    val description: String,
    val views: Long,
    val likes: Long,
    val episodeId: String,
)

data class Season(val id: String, val title: String)

data class Episode(
    val id: String,
    val title: String,
    val description: String,
    val image: String,
)

data class ShowDetails(
    val info: PostInfo,
    val seasons: List<Season>,
    val episodes: List<Episode>,
    val suggestions: List<SearchItem>,
)

/** A video file for an episode (the /files endpoint). */
data class VideoFile(val url: String, val quality: String)

data class EpisodeFiles(
    val videos: List<VideoFile>,
    val subtitleUrl: String?,
    val markers: Markers,
)

/**
 * Native client for the Albox cinema API. URLs and response fields are the same
 * ones the web UI's fetch() interceptor (bridge.js / app.js) uses.
 */
object AlboxApi {
    private const val BASE = "https://cinema.albox.co"

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    suspend fun search(term: String): List<SearchItem> = withContext(Dispatchers.IO) {
        val url = "$BASE/api/v4/search?term=${encode(term)}&page_number=1&page_size=10".toHttpUrl()
        val results = getJson(url).optJSONArray("results") ?: JSONArray()
        List(results.length()) { results.getJSONObject(it) }.map { it.toSearchItem() }
    }

    /** Same as openDetails / fetchSeasonEpisodes in app.js: /details?id=..&season_id=.. */
    suspend fun details(id: String, seasonId: String? = null): ShowDetails = withContext(Dispatchers.IO) {
        val builder = "$BASE/api/v4/shows/shows/dynamic/$id".toHttpUrl().newBuilder()
        if (!seasonId.isNullOrEmpty()) builder.addQueryParameter("season_id", seasonId)
        parseDetails(getJson(builder.build()))
    }

    /** Same as the /files handler: videos, first subtitle track and markers. */
    suspend fun files(epId: String): EpisodeFiles = withContext(Dispatchers.IO) {
        val url = "$BASE/api/v4/shows/episodes/$epId/files".toHttpUrl()
        val json = getJson(url)
        val videos = json.optJSONArray("videos") ?: JSONArray()
        val parsedVideos = List(videos.length()) { videos.getJSONObject(it) }.mapNotNull { v ->
            val raw = v.optString("url")
            if (raw.isEmpty()) return@mapNotNull null
            VideoFile(url = absolute(raw), quality = v.optString("quality"))
        }
        val subtitles = json.optJSONArray("subtitles")
        val vtt = subtitles?.optJSONObject(0)?.optString("vtt").orEmpty()
        EpisodeFiles(
            videos = parsedVideos,
            subtitleUrl = if (vtt.isEmpty()) null else absolute(vtt),
            markers = extractMarkers(json),
        )
    }

    private fun absolute(raw: String): String =
        if (raw.startsWith("http://") || raw.startsWith("https://")) raw
        else BASE + (if (raw.startsWith("/")) "" else "/") + raw

    private fun parseDetails(data: JSONObject): ShowDetails {
        val infoJson = data.optJSONObject("post_info") ?: JSONObject()
        val info = PostInfo(
            title = infoJson.optString("title"),
            image = infoJson.optString("image"),
            backgroundImage = infoJson.optString("background_image"),
            releaseYear = releaseYear(infoJson.optString("release_date")),
            type = infoJson.optString("type"),
            lengthSec = infoJson.optLong("length", 0L),
            rating = infoJson.optJSONObject("rating")?.optString("value").orEmpty().ifEmpty { "9.1" },
            description = infoJson.optString("description"),
            views = infoJson.optLong("views", 0L),
            likes = infoJson.optLong("likes", 0L),
            episodeId = infoJson.optString("episode_id").ifEmpty { infoJson.optString("id") },
        )

        val seasons = mutableListOf<Season>()
        val episodes = mutableListOf<Episode>()
        var suggestions: JSONArray? = null
        val sections = data.optJSONArray("sections") ?: JSONArray()
        for (s in 0 until sections.length()) {
            val section = sections.getJSONObject(s)
            val items = section.optJSONArray("data") ?: JSONArray()
            if (section.optString("title") == "مقترحات" || section.optString("section_type") == "normalPoster") {
                suggestions = items
            }
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                when (item.optString("type")) {
                    "season" -> {
                        val id = item.optString("id")
                        val title = item.optString("title")
                        if (seasons.none { it.id == id || it.title == title }) {
                            seasons.add(Season(id = id, title = title))
                        }
                    }
                    "episode" -> episodes.add(item.toEpisode())
                }
            }
        }

        val suggestionList = suggestions?.let { arr ->
            List(minOf(arr.length(), 10)) { arr.getJSONObject(it).toSearchItem() }
        }.orEmpty()

        return ShowDetails(info, seasons, episodes, suggestionList)
    }

    private fun releaseYear(raw: String): String {
        val millis = raw.toLongOrNull() ?: return ""
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).year.toString()
    }

    private fun JSONObject.toSearchItem() = SearchItem(
        id = optString("id"),
        title = optString("title"),
        year = optString("year"),
        isSeries = optString("type") == "SERIES",
        image = optJSONObject("style")?.optString("image").orEmpty(),
    )

    private fun JSONObject.toEpisode() = Episode(
        id = optString("id"),
        title = optString("title"),
        description = optString("description"),
        image = optString("image"),
    )

    private fun getJson(url: HttpUrl): JSONObject {
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        Http.client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            return JSONObject(body)
        }
    }
}
