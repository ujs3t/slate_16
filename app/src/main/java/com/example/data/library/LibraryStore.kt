package com.example.data.library

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A favorite entry. Same shape as the web app: { id, title, image }. */
data class FavoriteItem(val id: String, val title: String, val image: String)

/**
 * A watch-history entry. Same shape as saveHistory in app.js:
 * { showId, epId, title, image, currentTime, duration, type, seasonId, seasonTitle }.
 */
data class HistoryItem(
    val showId: String,
    val epId: String,
    val title: String,
    val image: String,
    val currentTime: Double,
    val duration: Double,
    val type: String,
    val seasonId: String?,
    val seasonTitle: String?,
) {
    /** Same grouping rule as getShowKey in app.js (simplified to the fields we store). */
    val showKey: String
        get() {
            val cleanShow = showId.replace(Regex("^local_"), "")
            val cleanEp = epId.replace(Regex("^local_"), "")
            if (cleanShow.isNotEmpty() && cleanShow != cleanEp && !cleanShow.startsWith("local_")) {
                return "show_id_$cleanShow"
            }
            return "ep_$cleanEp"
        }
}

/**
 * Favorites and history in SharedPreferences, under the same keys the web app used
 * (albox_favorites / albox_history). Keeps the same limits: history is capped at 50 entries
 * and shows appear only once.
 */
class LibraryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("slate_library", Context.MODE_PRIVATE)

    fun getFavorites(): List<FavoriteItem> {
        val arr = parseArray(prefs.getString(KEY_FAV, "[]"))
        return List(arr.length()) { arr.getJSONObject(it) }.map {
            FavoriteItem(it.optString("id"), it.optString("title"), it.optString("image"))
        }
    }

    fun isFavorite(id: String): Boolean = getFavorites().any { it.id == id }

    /** Adds or removes the item, like toggleFavorite in app.js. Returns true if now favorite. */
    fun toggleFavorite(item: FavoriteItem): Boolean {
        val list = getFavorites().toMutableList()
        val index = list.indexOfFirst { it.id == item.id }
        val nowFavorite = if (index > -1) {
            list.removeAt(index)
            false
        } else {
            list.add(0, item)
            true
        }
        saveFavorites(list)
        return nowFavorite
    }

    fun getHistory(): List<HistoryItem> {
        val arr = parseArray(prefs.getString(KEY_HISTORY, "[]"))
        val seen = HashSet<String>()
        val out = mutableListOf<HistoryItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("epId").isEmpty() && o.optString("id").isEmpty()) continue
            val item = o.toHistory() ?: continue
            if (seen.add(item.showKey)) out.add(item)
        }
        return out
    }

    /** Puts the entry at the top, replacing any entry for the same show. */
    fun saveHistory(item: HistoryItem) {
        val existing = getHistory()
        val key = item.showKey
        val previous = existing.firstOrNull { it.showKey == key }
        val fixed = item.copy(
            image = item.image.ifEmpty { previous?.image.orEmpty() },
            showId = if (previous != null && previous.showId.isNotEmpty() &&
                previous.showId != previous.epId && !previous.showId.startsWith("local_") &&
                (item.showId.isEmpty() || item.showId == item.epId || item.showId.startsWith("local_"))
            ) previous.showId else item.showId,
        )
        val list = existing.filter { it.showKey != key }.toMutableList()
        list.add(0, fixed)
        while (list.size > 50) list.removeAt(list.size - 1)
        saveHistory(list)
    }

    /** Removes the entry for this episode id, and the show group it belongs to. */
    fun deleteHistoryItem(epId: String) {
        val clean = epId.replace(Regex("^local_"), "")
        val target = getHistory().firstOrNull { it.epId.replace(Regex("^local_"), "") == clean }
        val targetKey = target?.showKey
        val remaining = getHistory().filter {
            val normEp = it.epId.replace(Regex("^local_"), "")
            val normShow = it.showId.replace(Regex("^local_"), "")
            !(normEp == clean || normShow == clean || (targetKey != null && it.showKey == targetKey))
        }
        saveHistory(remaining)
    }

    private fun saveFavorites(list: List<FavoriteItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("image", it.image))
        }
        prefs.edit().putString(KEY_FAV, arr.toString()).apply()
    }

    private fun saveHistory(list: List<HistoryItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("showId", it.showId)
                    .put("epId", it.epId)
                    .put("title", it.title)
                    .put("image", it.image)
                    .put("currentTime", it.currentTime)
                    .put("duration", it.duration)
                    .put("type", it.type)
                    .put("seasonId", it.seasonId ?: JSONObject.NULL)
                    .put("seasonTitle", it.seasonTitle ?: JSONObject.NULL)
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun JSONObject.toHistory(): HistoryItem? {
        val ep = optString("epId").ifEmpty { optString("id") }
        if (ep.isEmpty()) return null
        return HistoryItem(
            showId = optString("showId"),
            epId = ep,
            title = optString("title"),
            image = optString("image"),
            currentTime = optDouble("currentTime", 0.0),
            duration = optDouble("duration", 0.0),
            type = optString("type", "EPISODE"),
            seasonId = if (isNull("seasonId")) null else optString("seasonId").ifEmpty { null },
            seasonTitle = if (isNull("seasonTitle")) null else optString("seasonTitle").ifEmpty { null },
        )
    }

    private fun parseArray(raw: String?): JSONArray =
        try { JSONArray(raw ?: "[]") } catch (e: Exception) { JSONArray() }

    private companion object {
        const val KEY_FAV = "albox_favorites"
        const val KEY_HISTORY = "albox_history"
    }
}
