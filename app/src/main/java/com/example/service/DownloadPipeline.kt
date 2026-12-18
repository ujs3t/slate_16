package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.WebView
import com.example.data.DownloadDatabase
import com.example.data.DownloadEntity
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object DownloadPipeline {
    private const val TAG = "Slate-Pipeline"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    var webViewRef: WebView? = null
    var onActiveCountChanged: ((Int) -> Unit)? = null

    fun getCandidateDownloadDirs(context: Context): List<File> {
        val dirs = LinkedHashSet<File>()
        try {
            context.getExternalFilesDirs("Movies")?.filterNotNull()?.forEach {
                dirs.add(File(it, "Slate Downloads"))
                dirs.add(it)
            }
        } catch (ignored: Exception) {}
        try {
            context.getExternalFilesDirs(null)?.filterNotNull()?.forEach {
                dirs.add(File(it, "Slate Downloads"))
                dirs.add(File(it, "Movies/Slate Downloads"))
                dirs.add(it)
            }
        } catch (ignored: Exception) {}
        try {
            dirs.add(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Slate Downloads"))
            dirs.add(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Series"))
            dirs.add(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Movies"))
            dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES))
        } catch (ignored: Exception) {}
        try {
            dirs.add(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Slate Downloads"))
        } catch (ignored: Exception) {}
        try {
            dirs.add(File(Environment.getExternalStorageDirectory(), "Movies/Slate Downloads"))
            dirs.add(File(Environment.getExternalStorageDirectory(), "Slate Downloads"))
            dirs.add(File(Environment.getExternalStorageDirectory(), "Movies"))
            dirs.add(File(Environment.getExternalStorageDirectory(), "Series"))
        } catch (ignored: Exception) {}
        try {
            dirs.add(File(context.filesDir, "Slate Downloads"))
        } catch (ignored: Exception) {}
        return dirs.filter { it.exists() && it.isDirectory }
    }

    fun getDownloadDir(context: Context, folder: String?): File {
        val base = File(context.getExternalFilesDir("Movies"), "Slate Downloads")
        val target = if (!folder.isNullOrEmpty()) File(base, folder) else base
        if (!target.exists()) target.mkdirs()
        return target
    }

    fun startDownload(
        context: Context,
        id: String,
        url: String,
        title: String,
        folder: String,
        filename: String,
        subUrl: String?,
        quality: String?,
        posterUrl: String?,
        markersJson: String?
    ) {
        if (activeJobs.containsKey(id)) return

        val job = scope.launch {
            val db = DownloadDatabase.getInstance(context)
            val downloadDir = getDownloadDir(context, folder)
            val cleanFilename = sanitizeFileName(filename)
            val targetFile = File(downloadDir, cleanFilename)
            val partFile = File(downloadDir, "$cleanFilename.part")

            if (subUrl != null && subUrl.isNotEmpty()) {
                downloadSubtitleAsync(subUrl, downloadDir, cleanFilename)
            }
            if (markersJson != null && markersJson.isNotEmpty() && markersJson != "{}" && markersJson != "null") {
                saveMarkersLocally(markersJson, downloadDir, cleanFilename)
            }

            var downloadedBytes = if (partFile.exists()) partFile.length() else 0L

            var entity = db.downloadDao().getById(id) ?: DownloadEntity(
                id = id,
                title = title,
                url = url,
                folder = folder,
                filename = cleanFilename,
                subUrl = subUrl,
                quality = quality ?: "1080p",
                seriesPoster = posterUrl,
                localPath = targetFile.absolutePath,
                status = "downloading",
                downloadedBytes = downloadedBytes,
                totalBytes = 0L,
                progress = 0
            )
            entity = entity.copy(status = "downloading")
            db.downloadDao().insertOrUpdate(entity)
            notifyJsUpdate(entity)
            updateServiceCount()

            try {
                val reqBuilder = Request.Builder().url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                if (downloadedBytes > 0) {
                    reqBuilder.header("Range", "bytes=$downloadedBytes-")
                }

                val response = client.newCall(reqBuilder.build()).execute()
                if (!response.isSuccessful && response.code != 206) {
                    throw Exception("HTTP ${response.code}: ${response.message}")
                }

                val body = response.body ?: throw Exception("Empty response body")
                val responseContentLength = body.contentLength()
                val totalBytes = if (response.code == 206) {
                    downloadedBytes + responseContentLength
                } else {
                    downloadedBytes = 0L
                    responseContentLength
                }

                entity = entity.copy(totalBytes = totalBytes)
                db.downloadDao().insertOrUpdate(entity)

                val raf = RandomAccessFile(partFile, "rw")
                if (response.code == 206) {
                    raf.seek(downloadedBytes)
                } else {
                    raf.setLength(0)
                }

                val buffer = ByteArray(64 * 1024)
                val inputStream: InputStream = body.byteStream()
                var bytesRead = 0
                var lastProgressUpdate = System.currentTimeMillis()

                while (isActive && inputStream.read(buffer).also { bytesRead = it } != -1) {
                    raf.write(buffer, 0, bytesRead)
                    downloadedBytes += bytesRead

                    val now = System.currentTimeMillis()
                    if (now - lastProgressUpdate > 500) {
                        lastProgressUpdate = now
                        val progress = if (totalBytes > 0) ((downloadedBytes * 100) / totalBytes).toInt() else 0
                        entity = entity.copy(
                            progress = progress,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes
                        )
                        db.downloadDao().updateProgress(id, "downloading", progress, downloadedBytes, totalBytes)
                        notifyJsUpdate(entity)
                        DownloadService.instance?.updateProgress(entity.title ?: "تحميل حلقة", progress, activeJobs.size)
                    }
                }
                raf.close()
                inputStream.close()

                if (isActive) {
                    if (partFile.renameTo(targetFile)) {
                        entity = entity.copy(
                            status = "completed",
                            progress = 100,
                            downloadedBytes = targetFile.length(),
                            totalBytes = targetFile.length(),
                            fileSize = targetFile.length(),
                            localPath = targetFile.absolutePath,
                            downloadDate = System.currentTimeMillis()
                        )
                        db.downloadDao().insertOrUpdate(entity)
                        notifyJsUpdate(entity)
                        saveMetadataLocally(downloadDir, cleanFilename, entity, markersJson)
                        if (!posterUrl.isNullOrEmpty()) {
                            downloadPosterAsync(posterUrl, downloadDir)
                        }
                    }
                }
            } catch (e: CancellationException) {
                // Cancelled or paused
            } catch (e: Exception) {
                Log.e(TAG, "Download failed for $id", e)
                entity = entity.copy(status = "failed", lastError = e.message)
                db.downloadDao().insertOrUpdate(entity)
                notifyJsUpdate(entity)
            } finally {
                activeJobs.remove(id)
                updateServiceCount()
                checkAndStartNextQueued(context)
            }
        }
        activeJobs[id] = job
        updateServiceCount()
    }

    fun pauseDownload(context: Context, id: String) {
        val job = activeJobs.remove(id)
        job?.cancel()
        scope.launch {
            val db = DownloadDatabase.getInstance(context)
            val entity = db.downloadDao().getById(id)
            if (entity != null) {
                val updated = entity.copy(status = "paused")
                db.downloadDao().insertOrUpdate(updated)
                notifyJsUpdate(updated)
            }
            updateServiceCount()
        }
    }

    fun resumeDownload(context: Context, id: String) {
        scope.launch {
            val db = DownloadDatabase.getInstance(context)
            val entity = db.downloadDao().getById(id)
            if (entity != null && entity.url != null) {
                startDownload(
                    context = context,
                    id = entity.id,
                    url = entity.url,
                    title = entity.title ?: "Video",
                    folder = entity.folder ?: "Movies",
                    filename = entity.filename ?: "${entity.id}.mp4",
                    subUrl = entity.subUrl,
                    quality = entity.quality,
                    posterUrl = entity.seriesPoster,
                    markersJson = null
                )
            }
        }
    }

    fun cancelDownload(context: Context, id: String) {
        val job = activeJobs.remove(id)
        job?.cancel()
        scope.launch {
            val db = DownloadDatabase.getInstance(context)
            val entity = db.downloadDao().getById(id)
            if (entity != null) {
                entity.localPath?.let { path ->
                    File(path).delete()
                    File("$path.part").delete()
                }
                db.downloadDao().deleteById(id)
            }
            Handler(Looper.getMainLooper()).post {
                webViewRef?.evaluateJavascript("window.onDownloadCancel && window.onDownloadCancel('$id');", null)
            }
            updateServiceCount()
        }
    }

    fun isJobActive(id: String): Boolean {
        return activeJobs.containsKey(id)
    }

    fun enqueueBatch(context: Context, jsonArrayStr: String) {
        scope.launch {
            try {
                val array = org.json.JSONArray(jsonArrayStr)
                val db = DownloadDatabase.getInstance(context)
                val toInsert = mutableListOf<DownloadEntity>()
                val base = File(context.getExternalFilesDir("Movies"), "Slate Downloads")
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val title = obj.optString("title", "")
                    val folder = obj.optString("folder", "Series")
                    val filename = obj.optString("filename", "$id.mp4")
                    val quality = obj.optString("quality", "1080p")
                    val posterUrl = obj.optString("poster", "")
                    
                    val existing = db.downloadDao().getById(id)
                    if (existing == null) {
                        val downloadDir = getDownloadDir(context, folder)
                        val cleanFilename = sanitizeFileName(filename)
                        val targetFile = File(downloadDir, cleanFilename)
                        val entity = DownloadEntity(
                            id = id,
                            title = title,
                            url = null,
                            folder = folder,
                            filename = cleanFilename,
                            quality = quality,
                            seriesPoster = posterUrl,
                            localPath = targetFile.absolutePath,
                            status = "queued",
                            progress = 0,
                            downloadedBytes = 0L,
                            totalBytes = 0L,
                            createdAt = System.currentTimeMillis() + i
                        )
                        toInsert.add(entity)
                    } else if (existing.status != "completed" && existing.status != "downloading") {
                        toInsert.add(existing.copy(status = "queued"))
                    }
                }
                if (toInsert.isNotEmpty()) {
                    db.downloadDao().insertOrUpdateAll(toInsert)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in enqueueBatch", e)
            }
        }
    }

    fun pauseBatch(context: Context, ids: List<String>) {
        ids.forEach { id ->
            val job = activeJobs.remove(id)
            job?.cancel()
        }
        scope.launch {
            val db = DownloadDatabase.getInstance(context)
            db.downloadDao().updateStatusForIds(ids, "paused")
            updateServiceCount()
        }
    }

    fun resumeBatch(context: Context, ids: List<String>) {
        scope.launch {
            val db = DownloadDatabase.getInstance(context)
            db.downloadDao().updateStatusForIds(ids, "queued")
        }
    }

    fun cancelBatch(context: Context, ids: List<String>) {
        ids.forEach { id ->
            val job = activeJobs.remove(id)
            job?.cancel()
        }
        scope.launch {
            val db = DownloadDatabase.getInstance(context)
            ids.forEach { id ->
                val entity = db.downloadDao().getById(id)
                if (entity != null) {
                    entity.localPath?.let { path ->
                        File(path).delete()
                        File("$path.part").delete()
                    }
                }
            }
            db.downloadDao().deleteByIds(ids)
            updateServiceCount()
        }
    }

    fun deleteDownload(context: Context, id: String) {
        cancelDownload(context, id)
    }

    fun rescanDirectory(context: Context): List<DownloadEntity> = runBlocking {
        val db = DownloadDatabase.getInstance(context)
        val existingDownloads = db.downloadDao().getAll().associateBy { it.id }.toMutableMap()
        val candidateDirs = getCandidateDownloadDirs(context)
        val foundIds = mutableSetOf<String>()

        for (baseDir in candidateDirs) {
            if (baseDir.exists() && baseDir.isDirectory) {
                scanDirRecursive(context, baseDir, baseDir, db, existingDownloads, foundIds)
            }
        }

        // Clean up any "completed" entries whose local files were removed
        val allAfterScan = db.downloadDao().getAll()
        val toDelete = mutableListOf<String>()
        for (item in allAfterScan) {
            if (item.status == "completed" && item.localPath != null) {
                val f = File(item.localPath)
                if (!f.exists() || f.length() == 0L) {
                    toDelete.add(item.id)
                }
            }
        }
        if (toDelete.isNotEmpty()) {
            db.downloadDao().deleteByIds(toDelete)
        }

        val updatedList = db.downloadDao().getAll()

        // Notify JS webview
        Handler(Looper.getMainLooper()).post {
            val array = org.json.JSONArray()
            updatedList.forEach { entity ->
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
            webViewRef?.evaluateJavascript("window.onDownloadsSynced && window.onDownloadsSynced($array);", null)
        }

        updatedList
    }

    private suspend fun scanDirRecursive(
        context: Context,
        dir: File,
        rootDir: File,
        db: DownloadDatabase,
        existing: MutableMap<String, DownloadEntity>,
        foundIds: MutableSet<String>
    ) {
        val files = dir.listFiles() ?: return
        for (f in files) {
            if (f.isDirectory) {
                scanDirRecursive(context, f, rootDir, db, existing, foundIds)
            } else if (isVideoFile(f.name) && !f.name.endsWith(".part")) {
                val cleanBase = f.nameWithoutExtension

                val metaFile = listOf(
                    File(dir, ".$cleanBase.meta.json"),
                    File(dir, "$cleanBase.meta.json"),
                    File(dir, "metadata.json")
                ).firstOrNull { it.exists() && it.isFile }

                var id = cleanBase
                var title = cleanBase
                var relFolder = ""
                var quality = "1080p"
                var poster = ""
                var subUrl = ""
                var markersStr: String? = null

                if (metaFile != null) {
                    try {
                        val json = JSONObject(metaFile.readText())
                        if (json.has("id")) id = json.optString("id", cleanBase)
                        if (json.has("title")) title = json.optString("title", cleanBase)
                        if (json.has("folder")) relFolder = json.optString("folder", "")
                        if (json.has("quality")) quality = json.optString("quality", "1080p")
                        if (json.has("poster")) poster = json.optString("poster", "")
                        if (json.has("subUrl")) subUrl = json.optString("subUrl", "")
                        if (json.has("markers")) markersStr = json.optString("markers", null)
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing meta json for ${f.name}", e)
                    }
                }

                if (relFolder.isEmpty()) {
                    val relPath = f.parentFile?.relativeToOrNull(rootDir)?.path?.replace('\\', '/') ?: ""
                    relFolder = when {
                        relPath.contains("Series", ignoreCase = true) -> {
                            val idx = relPath.indexOf("Series", ignoreCase = true)
                            relPath.substring(idx)
                        }
                        relPath.contains("Movies", ignoreCase = true) -> "Movies"
                        relPath.isNotEmpty() -> {
                            val parts = relPath.split('/').filter { it.isNotEmpty() }
                            if (parts.size >= 2) "Series/${parts[0]}/${parts[1]}"
                            else if (parts.size == 1) "Series/${parts[0]}"
                            else "Movies"
                        }
                        else -> "Movies"
                    }
                }

                if (poster.isEmpty()) {
                    val localPoster = listOf(
                        File(dir, "poster.jpg"),
                        File(dir, "poster.png"),
                        File(dir.parentFile ?: dir, "poster.jpg"),
                        File(dir.parentFile ?: dir, "poster.png")
                    ).firstOrNull { it.exists() && it.isFile }
                    if (localPoster != null) {
                        poster = "file://${localPoster.absolutePath}"
                    } else {
                        val prefs = context.getSharedPreferences("slate_native_prefs", Context.MODE_PRIVATE)
                        poster = prefs.getString("slate_download_poster_$id", "") ?: ""
                    }
                }

                if (markersStr.isNullOrEmpty()) {
                    val markerFile = listOf(
                        File(dir, ".$cleanBase.markers.json"),
                        File(dir, "$cleanBase.markers.json")
                    ).firstOrNull { it.exists() && it.isFile }
                    if (markerFile != null) {
                        markersStr = markerFile.readText()
                    }
                }
                if (!markersStr.isNullOrEmpty() && markersStr != "{}" && markersStr != "null") {
                    val prefs = context.getSharedPreferences("slate_native_prefs", Context.MODE_PRIVATE)
                    prefs.edit()
                        .putString("markers_$id", markersStr)
                        .putString("markers_${id.removePrefix("local_")}", markersStr)
                        .apply()
                }

                foundIds.add(id)

                val existingEntity = existing[id]
                if (existingEntity == null || existingEntity.status != "completed" || existingEntity.localPath != f.absolutePath) {
                    val entity = DownloadEntity(
                        id = id,
                        title = title,
                        folder = relFolder,
                        filename = f.name,
                        localPath = f.absolutePath,
                        fileSize = f.length(),
                        totalBytes = f.length(),
                        downloadedBytes = f.length(),
                        progress = 100,
                        status = "completed",
                        quality = quality,
                        seriesPoster = poster.ifEmpty { existingEntity?.seriesPoster },
                        subUrl = subUrl.ifEmpty { existingEntity?.subUrl },
                        downloadDate = f.lastModified()
                    )
                    db.downloadDao().insertOrUpdate(entity)
                    existing[id] = entity
                }
            }
        }
    }

    private fun isVideoFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm") ||
               lower.endsWith(".ts") || lower.endsWith(".mov") || lower.endsWith(".m4v")
    }

    private fun updateServiceCount() {
        val count = activeJobs.size
        onActiveCountChanged?.invoke(count)
    }

    fun notifyJsUpdate(entity: DownloadEntity) {
        val json = JSONObject().apply {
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
        }.toString()

        Handler(Looper.getMainLooper()).post {
            webViewRef?.evaluateJavascript("window.onDownloadUpdate && window.onDownloadUpdate($json);", null)
        }
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[/\\\\?%*:|\"<>~#&]"), "-").trim()
    }

    private fun downloadSubtitleAsync(url: String, dir: File, baseName: String) {
        scope.launch {
            try {
                val fullUrl = if (url.startsWith("http")) url else "https://cinema.albox.co/$url"
                val req = Request.Builder().url(fullUrl).build()
                val res = client.newCall(req).execute()
                if (res.isSuccessful) {
                    val subName = baseName.replace(Regex("\\.[a-zA-Z0-9]+$"), "") + ".vtt"
                    val subFile = File(dir, subName)
                    res.body?.byteStream()?.use { input ->
                        FileOutputStream(subFile).use { output -> input.copyTo(output) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Sub download error", e)
            }
        }
    }

    private fun saveMarkersLocally(json: String, dir: File, baseName: String) {
        try {
            val nameWithoutExt = baseName.replace(Regex("\\.[a-zA-Z0-9]+$"), "")
            val markerFile = File(dir, ".$nameWithoutExt.markers.json")
            markerFile.writeText(json)
        } catch (e: Exception) {
            Log.e(TAG, "Save markers error", e)
        }
    }

    private fun saveMetadataLocally(dir: File, baseName: String, entity: DownloadEntity, markersJson: String?) {
        try {
            val nameWithoutExt = baseName.replace(Regex("\\.[a-zA-Z0-9]+$"), "")
            val metaFile = File(dir, ".$nameWithoutExt.meta.json")
            val obj = JSONObject().apply {
                put("id", entity.id)
                put("title", entity.title ?: "")
                put("folder", entity.folder ?: "")
                put("filename", entity.filename ?: baseName)
                put("quality", entity.quality ?: "1080p")
                put("poster", entity.seriesPoster ?: "")
                put("subUrl", entity.subUrl ?: "")
                put("totalBytes", entity.totalBytes)
                put("downloadDate", entity.downloadDate)
                if (!markersJson.isNullOrEmpty() && markersJson != "{}" && markersJson != "null") {
                    put("markers", markersJson)
                }
            }
            metaFile.writeText(obj.toString())
        } catch (e: Exception) {
            Log.e(TAG, "Save metadata error", e)
        }
    }

    private fun downloadPosterAsync(url: String, dir: File) {
        scope.launch {
            try {
                val posterFile = File(dir, "poster.jpg")
                if (posterFile.exists()) return@launch
                val fullUrl = if (url.startsWith("http")) url else "https://cinema.albox.co/$url"
                val req = Request.Builder().url(fullUrl).build()
                val res = client.newCall(req).execute()
                if (res.isSuccessful) {
                    res.body?.byteStream()?.use { input ->
                        FileOutputStream(posterFile).use { output -> input.copyTo(output) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Poster download error", e)
            }
        }
    }

    fun checkAndStartNextQueued(context: Context) {
        scope.launch {
            try {
                val db = DownloadDatabase.getInstance(context)
                val next = db.downloadDao().getNextQueued() ?: return@launch
                if (activeJobs.containsKey(next.id)) return@launch

                var videoUrl = next.url
                var subUrl = next.subUrl
                val markersJson: String? = null
                var posterUrl = next.seriesPoster

                if (videoUrl.isNullOrEmpty()) {
                    try {
                        val req = Request.Builder()
                            .url("https://cinema.albox.co/api/v4/shows/episodes/${next.id}/files")
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                            .build()
                        val res = client.newCall(req).execute()
                        if (res.isSuccessful) {
                            val body = res.body?.string() ?: ""
                            val json = JSONObject(body)
                            if (json.has("videos")) {
                                val vArray = json.getJSONArray("videos")
                                if (vArray.length() > 0) {
                                    val targetQ = (next.quality ?: "720p").replace("p", "")
                                    var chosenUrl = ""
                                    for (i in 0 until vArray.length()) {
                                        val vObj = vArray.getJSONObject(i)
                                        val q = vObj.optString("quality", "")
                                        if (q == targetQ) {
                                            chosenUrl = vObj.optString("url", "")
                                            break
                                        }
                                    }
                                    if (chosenUrl.isEmpty() && vArray.length() > 0) {
                                        chosenUrl = vArray.getJSONObject(0).optString("url", "")
                                    }
                                    if (chosenUrl.isNotEmpty() && !chosenUrl.startsWith("http")) {
                                        chosenUrl = "https://cinema.albox.co" + (if (chosenUrl.startsWith("/")) "" else "/") + chosenUrl
                                    }
                                    videoUrl = chosenUrl
                                }
                            }
                            if (json.has("subtitles")) {
                                val subArr = json.getJSONArray("subtitles")
                                if (subArr.length() > 0) {
                                    subUrl = subArr.getJSONObject(0).optString("vtt", "")
                                }
                            }
                            if (json.has("poster") && posterUrl.isNullOrEmpty()) {
                                posterUrl = json.optString("poster", "")
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Native files fetch fallback notice: ${e.message}")
                    }
                }

                if (!videoUrl.isNullOrEmpty()) {
                    val serviceIntent = Intent(context, DownloadService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                    startDownload(
                        context = context,
                        id = next.id,
                        url = videoUrl,
                        title = next.title ?: "Episode",
                        folder = next.folder ?: "Series",
                        filename = next.filename ?: "${next.id}.mp4",
                        subUrl = subUrl,
                        quality = next.quality,
                        posterUrl = posterUrl,
                        markersJson = markersJson
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in checkAndStartNextQueued", e)
            }
        }
    }

    fun resumeFailedDownloads(context: Context) {
        scope.launch {
            try {
                val db = DownloadDatabase.getInstance(context)
                db.downloadDao().resetFailedToQueued()
                checkAndStartNextQueued(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error in resumeFailedDownloads", e)
            }
        }
    }
}
