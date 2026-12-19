package com.example.data.downloads

import android.content.Context
import com.example.data.DownloadDatabase
import com.example.data.DownloadEntity
import com.example.service.DownloadPipeline
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native replacement for the web downloadManager. Uses the same Room database and
 * DownloadPipeline that the app already had, without any WebView bridge.
 */
object DownloadsRepo {

    /** Same rule as downloadManager.sanitize in app.js. */
    fun sanitize(str: String?): String {
        if (str.isNullOrEmpty()) return "video"
        return str.replace(Regex("[\\\\/?%*:|\"<>~#&]"), "-").replace(Regex("\\s+"), " ").trim()
    }

    /** Folder and file name used by downloadEpisode in app.js. */
    fun pathFor(showTitle: String?, seasonTitle: String?, cleanTitle: String): Pair<String, String> {
        val folder = if (!showTitle.isNullOrEmpty()) {
            "Series/" + sanitize(showTitle) + "/" + sanitize(seasonTitle ?: "Season 1")
        } else {
            "Movies"
        }
        return folder to (sanitize(cleanTitle) + ".mp4")
    }

    suspend fun all(context: Context): List<DownloadEntity> =
        DownloadDatabase.getInstance(context).downloadDao().getAll()

    /** One item to queue, with the same fields as the web enqueue payload. */
    data class QueueItem(
        val id: String,
        val title: String,
        val folder: String,
        val filename: String,
        val quality: String,
        val poster: String,
    )

    /**
     * Queues items in one batch, then starts the next queued job. The pipeline fetches the
     * video URL itself when it has none.
     */
    suspend fun enqueue(context: Context, items: List<QueueItem>) {
        if (items.isEmpty()) return
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("folder", it.folder)
                    .put("filename", it.filename)
                    .put("quality", it.quality)
                    .put("poster", it.poster)
            )
        }
        DownloadPipeline.enqueueBatch(context, arr.toString())
        // enqueueBatch writes to the database on its own coroutine; give it a moment before starting.
        delay(400)
        DownloadPipeline.checkAndStartNextQueued(context)
    }

    fun pause(context: Context, id: String) = DownloadPipeline.pauseDownload(context, id)
    fun resume(context: Context, id: String) = DownloadPipeline.resumeDownload(context, id)
    fun cancel(context: Context, id: String) = DownloadPipeline.cancelDownload(context, id)
    fun delete(context: Context, id: String) = DownloadPipeline.deleteDownload(context, id)
}
