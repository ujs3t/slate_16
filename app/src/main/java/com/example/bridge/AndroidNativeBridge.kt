package com.example.bridge

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import com.example.MainActivity
import com.example.data.DownloadDatabase
import com.example.server.LocalMediaServer
import com.example.service.DownloadPipeline
import com.example.service.DownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class AndroidNativeBridge(
    private val activity: MainActivity,
    private val webView: WebView,
    private val mediaServer: LocalMediaServer
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs = activity.getSharedPreferences("slate_native_prefs", Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @JavascriptInterface
    fun startDownload(
        id: String,
        url: String,
        title: String,
        folder: String,
        filename: String,
        subUrl: String?
    ) {
        startDownloadWithQuality(id, url, title, folder, filename, subUrl, "1080p", 0, "", null)
    }

    @JavascriptInterface
    fun startDownloadWithQuality(
        id: String,
        url: String,
        title: String,
        folder: String,
        filename: String,
        subUrl: String?,
        quality: String?,
        size: Long,
        posterUrl: String?,
        markersJson: String? = null
    ) {
        val serviceIntent = Intent(activity, DownloadService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.startForegroundService(serviceIntent)
        } else {
            activity.startService(serviceIntent)
        }

        DownloadPipeline.startDownload(
            context = activity,
            id = id,
            url = url,
            title = title,
            folder = folder,
            filename = filename,
            subUrl = subUrl,
            quality = quality,
            posterUrl = posterUrl,
            markersJson = markersJson
        )
    }

    @JavascriptInterface
    fun pauseDownload(id: String) {
        DownloadPipeline.pauseDownload(activity, id)
    }

    @JavascriptInterface
    fun resumeDownload(id: String) {
        val serviceIntent = Intent(activity, DownloadService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.startForegroundService(serviceIntent)
        } else {
            activity.startService(serviceIntent)
        }
        DownloadPipeline.resumeDownload(activity, id)
    }

    @JavascriptInterface
    fun cancelDownload(id: String) {
        DownloadPipeline.cancelDownload(activity, id)
    }

    @JavascriptInterface
    fun enqueueBatchDownloads(jsonArrayStr: String) {
        DownloadPipeline.enqueueBatch(activity, jsonArrayStr)
    }

    @JavascriptInterface
    fun pauseBatchDownloads(idsJson: String) {
        try {
            val array = JSONArray(idsJson)
            val list = mutableListOf<String>()
            for (i in 0 until array.length()) list.add(array.getString(i))
            DownloadPipeline.pauseBatch(activity, list)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @JavascriptInterface
    fun resumeBatchDownloads(idsJson: String) {
        try {
            val array = JSONArray(idsJson)
            val list = mutableListOf<String>()
            for (i in 0 until array.length()) list.add(array.getString(i))
            DownloadPipeline.resumeBatch(activity, list)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @JavascriptInterface
    fun cancelBatchDownloads(idsJson: String) {
        try {
            val array = JSONArray(idsJson)
            val list = mutableListOf<String>()
            for (i in 0 until array.length()) list.add(array.getString(i))
            DownloadPipeline.cancelBatch(activity, list)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @JavascriptInterface
    fun isJobActive(id: String): Boolean {
        return DownloadPipeline.isJobActive(id)
    }

    @JavascriptInterface
    fun deleteDownload(id: String) {
        DownloadPipeline.deleteDownload(activity, id)
    }

    private fun formatEntitiesJson(list: List<com.example.data.DownloadEntity>): String {
        val array = JSONArray()
        list.forEach { entity ->
            val obj = JSONObject().apply {
                put("id", entity.id)
                put("title", entity.title ?: "")
                put("status", entity.status)
                put("progress", entity.progress)
                put("downloadedBytes", entity.downloadedBytes)
                put("totalBytes", entity.totalBytes)
                put("folder", entity.folder ?: "")
                put("filename", entity.filename ?: "")
                put("quality", entity.quality ?: "1080p")
                put("poster", entity.seriesPoster ?: "")
                put("subUrl", entity.subUrl ?: "")
                put("createdAt", entity.createdAt)
            }
            array.put(obj)
        }
        return array.toString()
    }

    @JavascriptInterface
    fun getDownloadsJson(): String {
        val db = DownloadDatabase.getInstance(activity)
        var list = runBlocking { db.downloadDao().getAll() }
        if (list.isEmpty()) {
            list = DownloadPipeline.rescanDirectory(activity)
        }
        return formatEntitiesJson(list)
    }

    @JavascriptInterface
    fun isDownloaded(id: String): Boolean {
        val cleanId = id.removePrefix("local_")
        val db = DownloadDatabase.getInstance(activity)
        val entity = runBlocking {
            db.downloadDao().getById(cleanId) ?: db.downloadDao().getById(id)
        }
        if (entity != null && entity.status == "completed" && entity.localPath != null) {
            val f = File(entity.localPath)
            if (f.exists() && f.length() > 0L) return true
        }
        for (dir in DownloadPipeline.getCandidateDownloadDirs(activity)) {
            val direct = File(dir, "slate_$cleanId.mp4")
            if (direct.exists() && direct.length() > 0L) return true
            val legacy = File(dir, "$cleanId.mp4")
            if (legacy.exists() && legacy.length() > 0L) return true
        }
        return false
    }

    private fun findFileRecursively(dir: File, target: String): File? {
        val files = dir.listFiles() ?: return null
        for (f in files) {
            if (f.isDirectory) {
                val found = findFileRecursively(f, target)
                if (found != null) return found
            } else if (f.name.contains(target, ignoreCase = true) && !f.name.endsWith(".part") && !f.name.endsWith(".json") && !f.name.endsWith(".vtt") && !f.name.endsWith(".srt")) {
                return f
            }
        }
        return null
    }

    @JavascriptInterface
    fun rescanDownloads(): String {
        val list = DownloadPipeline.rescanDirectory(activity)
        return formatEntitiesJson(list)
    }

    @JavascriptInterface
    fun rescanLocalDownloads(): String {
        val list = DownloadPipeline.rescanDirectory(activity)
        return formatEntitiesJson(list)
    }

    @JavascriptInterface
    fun syncDownloads(): String {
        val list = DownloadPipeline.rescanDirectory(activity)
        return formatEntitiesJson(list)
    }

    @JavascriptInterface
    fun playVideo(url: String, title: String? = null) {
        // Enforce strictly in-app player per user requirement; do not launch external device players
        Log.i("AndroidNativeBridge", "playVideo called for url=$url title=$title - playback kept strictly in-app")
    }

    @JavascriptInterface
    fun getLocalVideoUrl(id: String): String {
        val port = mediaServer.getPort()
        return "http://127.0.0.1:$port/video/$id"
    }

    @JavascriptInterface
    fun getLocalSubUrl(id: String): String {
        val port = mediaServer.getPort()
        return "http://127.0.0.1:$port/sub/$id"
    }

    @JavascriptInterface
    fun getLocalMarkersJson(id: String): String {
        val cleanId = id.removePrefix("local_")
        return prefs.getString("markers_$cleanId", null)
            ?: prefs.getString("markers_$id", "{}") ?: "{}"
    }

    @JavascriptInterface
    fun saveLocalMarkersJson(id: String, json: String) {
        val cleanId = id.removePrefix("local_")
        prefs.edit()
            .putString("markers_$cleanId", json)
            .putString("markers_$id", json)
            .apply()
    }

    @JavascriptInterface
    fun getFavoritesJson(): String {
        return prefs.getString("albox_favorites", "[]") ?: "[]"
    }

    @JavascriptInterface
    fun saveFavoritesJson(json: String) {
        prefs.edit().putString("albox_favorites", json).apply()
    }

    @JavascriptInterface
    fun getHistoryJson(): String {
        return prefs.getString("albox_history", "[]") ?: "[]"
    }

    @JavascriptInterface
    fun saveHistoryJson(json: String) {
        prefs.edit().putString("albox_history", json).apply()
    }

    @JavascriptInterface
    fun httpGet(callId: String, url: String, headersJson: String) {
        scope.launch {
            try {
                val reqBuilder = Request.Builder().url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                val headersObj = JSONObject(headersJson)
                val keys = headersObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    reqBuilder.header(k, headersObj.getString(k))
                }

                val response = httpClient.newCall(reqBuilder.build()).execute()
                val code = response.code
                val isSuccess = response.isSuccessful
                val bodyStr = response.body?.string() ?: ""

                mainHandler.post {
                    val escapedData = JSONObject.quote(bodyStr)
                    val js = "window.__nativeHttpCallback && window.__nativeHttpCallback('$callId', $isSuccess, $code, $escapedData, null);"
                    webView.evaluateJavascript(js, null)
                }
            } catch (e: Exception) {
                mainHandler.post {
                    val errorMsg = JSONObject.quote(e.message ?: "Network error")
                    val js = "window.__nativeHttpCallback && window.__nativeHttpCallback('$callId', false, 0, null, $errorMsg);"
                    webView.evaluateJavascript(js, null)
                }
            }
        }
    }

    @JavascriptInterface
    fun setFullscreen(fullscreen: Boolean) {
        mainHandler.post {
            activity.setFullscreenMode(fullscreen)
        }
    }

    @JavascriptInterface
    fun setScreenOrientation(landscape: Boolean) {
        mainHandler.post {
            activity.setLandscapeOrientation(landscape)
        }
    }

    @JavascriptInterface
    fun setSystemVolume(level: Int) {
        val audioManager = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val targetVolume = (level * maxVolume / 100).coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
    }

    @JavascriptInterface
    fun getSystemVolume(): Int {
        val audioManager = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return if (maxVolume > 0) (currentVolume * 100 / maxVolume) else 50
    }

    @JavascriptInterface
    fun setSystemBrightness(brightness: Float) {
        mainHandler.post {
            val lp = activity.window.attributes
            lp.screenBrightness = brightness.coerceIn(0.01f, 1.0f)
            activity.window.attributes = lp
        }
    }

    @JavascriptInterface
    fun getSystemBrightness(): Float {
        val lp = activity.window.attributes
        return if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
    }

    @JavascriptInterface
    fun isIgnoringBatteryOptimizations(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
            return powerManager.isIgnoringBatteryOptimizations(activity.packageName)
        }
        return true
    }

    @JavascriptInterface
    fun requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${activity.packageName}")
                }
                activity.startActivity(intent)
            } catch (e: Exception) {
                try {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    activity.startActivity(intent)
                } catch (ignored: Exception) {}
            }
        }
    }

    @JavascriptInterface
    fun showToast(msg: String) {
        mainHandler.post {
            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun showProgressNotification(epId: String, title: String, progress: Int) {
        mainHandler.post {
            DownloadService.instance?.updateProgress(title, progress, 1)
        }
    }

    @JavascriptInterface
    fun resumeQueuedDownloads() {
        DownloadPipeline.resumeFailedDownloads(activity)
    }
}
