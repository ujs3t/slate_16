package com.example.ui.player

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.media3.common.PlaybackException
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.data.albox.AlboxApi
import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import android.view.View
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.media3.exoplayer.DefaultLoadControl
import com.example.data.albox.extractMarkers
import com.example.data.albox.EpisodeFiles
import com.example.data.albox.Markers
import com.example.data.albox.Segment
import com.example.data.albox.VideoFile
import com.example.data.library.HistoryItem
import com.example.data.library.LibraryStore
import com.example.data.prefs.PlaybackPrefs
import org.json.JSONObject
import java.io.File
import com.example.ui.common.IosSwitch
import com.example.ui.common.SlateIcons
import com.example.ui.theme.SlateColors
import androidx.compose.material3.Icon
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext

/** Quality label as in app.js: "<n>p" for numeric qualities, otherwise "Auto". */
internal fun qualityLabel(q: String): String {
    val n = q.toIntOrNull()
    return if (n != null) "${n}p" else "Auto"
}

/** Mirrors the web app's time formatting (formatTime in app.js). */
internal fun formatClock(seconds: Double): String {
    if (seconds.isNaN() || seconds.isInfinite()) return "0:00"
    val total = seconds.toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val ss = if (s < 10) "0$s" else "$s"
    return if (h > 0) {
        val mm = if (m < 10) "0$m" else "$m"
        "$h:$mm:$ss"
    } else {
        "$m:$ss"
    }
}

/** Which skip button, if any, should be shown at the given position. */
internal data class SkipTarget(val kind: Kind, val segment: Segment, val key: String) {
    enum class Kind { INTRO, OUTRO, CUT }
}

/**
 * Port of the segment lookup in checkAutoSkip (app.js). Segments longer than 80% of the
 * duration are ignored. Intro and outro are checked first, then cuts.
 */
internal fun findSkipTarget(markers: Markers, currentT: Double, dur: Double): SkipTarget? {
    if (dur <= 0 || dur.isNaN()) return null
    markers.intro?.let { s ->
        if ((s.end - s.start) / dur <= 0.8 && currentT >= s.start && currentT < s.end - 0.5) {
            return SkipTarget(SkipTarget.Kind.INTRO, s, "intro_${s.start}_${s.end}")
        }
    }
    markers.outro?.let { s ->
        if ((s.end - s.start) / dur <= 0.8 && currentT >= s.start && currentT < s.end - 0.5) {
            return SkipTarget(SkipTarget.Kind.OUTRO, s, "outro_${s.start}_${s.end}")
        }
    }
    markers.cuts.forEachIndexed { i, c ->
        if ((c.end - c.start) / dur > 0.8) return@forEachIndexed
        if (currentT >= c.start && currentT < c.end - 0.3) {
            return SkipTarget(SkipTarget.Kind.CUT, c, "cut_${i}_${c.start}_${c.end}")
        }
    }
    return null
}

/** Downloaded episode: the local video, its .vtt subtitles, and its saved markers. */
private fun localFiles(request: PlayRequest): EpisodeFiles {
    val video = File(request.localPath!!)
    val base = video.name.replace(Regex("\\.[a-zA-Z0-9]+$"), "")
    val sub = File(video.parentFile, "$base.vtt").takeIf { it.exists() }
    val markersFile = File(video.parentFile, ".$base.markers.json")
    val markers = if (markersFile.exists()) {
        try { extractMarkers(JSONObject(markersFile.readText())) } catch (e: Exception) { Markers() }
    } else {
        Markers()
    }
    return EpisodeFiles(
        videos = listOf(VideoFile(url = Uri.fromFile(video).toString(), quality = request.localQuality.orEmpty())),
        subtitleUrl = sub?.let { Uri.fromFile(it).toString() },
        markers = markers,
    )
}

/** Writes the position to history, using the same rules as openPlayer's saveHistory call. */
private fun saveHistory(library: LibraryStore, request: PlayRequest, seconds: Double, duration: Double) {
    if (seconds <= 0.0) return
    library.saveHistory(
        HistoryItem(
            showId = request.showId ?: request.episodeId,
            epId = request.episodeId,
            title = request.title.ifEmpty { "فيديو" },
            image = request.poster,
            currentTime = seconds,
            duration = duration,
            type = request.type,
            seasonId = request.seasonId,
            seasonTitle = request.seasonTitle,
        )
    )
}

/**
 * Player with browser-like request headers. The default ExoPlayer agent is refused by some
 * video hosts, which then sit in buffering forever with no picture.
 */
private fun buildPlayer(context: Context): ExoPlayer {
    val http = DefaultHttpDataSource.Factory()
        .setUserAgent("Mozilla/5.0")
        .setAllowCrossProtocolRedirects(true)
        .setDefaultRequestProperties(mapOf("Referer" to "${AlboxApi.BASE}/"))
    val sources = DefaultMediaSourceFactory(
        DefaultDataSource.Factory(context, http),
    )
    // Start after a short buffer instead of the default ~2.5s, so the episode starts sooner.
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 15_000,
            /* maxBufferMs = */ 50_000,
            /* bufferForPlaybackMs = */ 500,
            /* bufferForPlaybackAfterRebufferMs = */ 1_000,
        )
        .build()
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(sources)
        .setLoadControl(loadControl)
        .build()
}

/** Finds the hosting Activity; the player needs it to lock orientation. */
private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun buildMediaItem(video: VideoFile, subtitleUrl: String?): MediaItem {
    // Spaces in a URL make the request fail, so encode them.
    val builder = MediaItem.Builder().setUri(video.url.replace(" ", "%20"))
    if (!subtitleUrl.isNullOrEmpty()) {
        val sub = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitleUrl))
            .setMimeType(MimeTypes.TEXT_VTT)
            .setLanguage("ar")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        builder.setSubtitleConfigurations(listOf(sub))
    }
    return builder.build()
}

@Composable
fun PlayerScreen(
    request: PlayRequest,
    onClose: () -> Unit,
) {
    val title = request.title
    val episodeId = request.episodeId
    val context = LocalContext.current
    val prefs = remember { PlaybackPrefs(context) }
    val library = remember { LibraryStore(context) }
    // Latest position and duration, read by the save-on-close step below.
    val progress = remember { doubleArrayOf(0.0, 0.0) }
    val player = remember { buildPlayer(context) }

    var loading by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<EpisodeFiles?>(null) }
    var selectedQuality by remember { mutableStateOf<VideoFile?>(null) }
    var showQualities by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var skip by remember { mutableStateOf<SkipTarget?>(null) }
    var lastSkipKey by remember { mutableStateOf<String?>(null) }
    var lastSkipAt by remember { mutableLongStateOf(0L) }
    var skipIntro by remember { mutableStateOf(prefs.skipIntro) }
    var skipOutro by remember { mutableStateOf(prefs.skipOutro) }
    var skipCuts by remember { mutableStateOf(prefs.skipCuts) }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    // Playback is always landscape, in either direction (sensor landscape), as required.
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val previous = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        // Full screen: hide the status and navigation bars while the player is open.
        val insets = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            if (activity != null && previous != null) activity.requestedOrientation = previous
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Resume where the user left off, as openPlayer does with the saved progress.
    val resumeMs = remember {
        library.getHistory().firstOrNull { it.epId == episodeId }
            ?.let { h -> if (h.currentTime > 5 && (h.duration <= 0 || h.currentTime < h.duration - 10)) (h.currentTime * 1000).toLong() else 0L }
            ?: 0L
    }

    LaunchedEffect(episodeId) {
        loading = true
        error = null
        try {
            val result = if (request.localPath != null) localFiles(request) else AlboxApi.files(episodeId)
            if (result.videos.isEmpty()) {
                error = "لا توجد روابط مشاهدة متاحة لهذا المحتوى."
            } else {
                files = result
                val best = result.videos.maxByOrNull { it.quality.toIntOrNull() ?: -1 }
                    ?: result.videos.first()
                selectedQuality = best
                player.setMediaItem(buildMediaItem(best, result.subtitleUrl), resumeMs)
                player.prepare()
                player.playWhenReady = true
            }
        } catch (e: Exception) {
            error = "تعذر تحميل الفيديو. تحقق من الاتصال وحاول مرة أخرى."
        }
        loading = false
    }

    // Save progress every few seconds and once more when the player closes.
    DisposableEffect(episodeId) {
        onDispose {
            saveHistory(library, request, progress[0], progress[1])
        }
    }

    // Changing quality keeps the playback position, as the web player does.
    fun switchQuality(video: VideoFile) {
        val current = selectedQuality
        if (current == video) {
            showQualities = false
            return
        }
        val position = player.currentPosition
        val wasPlaying = player.playWhenReady
        selectedQuality = video
        showQualities = false
        player.setMediaItem(buildMediaItem(video, files?.subtitleUrl), position)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    // Auto-skip loop, the equivalent of the timer that calls checkAutoSkip in app.js.
    LaunchedEffect(files, skipIntro, skipOutro, skipCuts) {
        val markers = files?.markers ?: return@LaunchedEffect
        var lastSave = 0L
        while (currentCoroutineContext().isActive) {
            val durMs = player.duration
            val dur = if (durMs == C.TIME_UNSET || durMs <= 0) 0.0 else durMs / 1000.0
            val current = player.currentPosition / 1000.0
            progress[0] = current
            progress[1] = dur
            val target = findSkipTarget(markers, current, dur)
            if (target == null) {
                skip = null
            } else {
                val enabled = when (target.kind) {
                    SkipTarget.Kind.INTRO -> skipIntro
                    SkipTarget.Kind.OUTRO -> skipOutro
                    SkipTarget.Kind.CUT -> skipCuts
                }
                val now = System.currentTimeMillis()
                if (enabled) {
                    if (!(lastSkipKey == target.key && now - lastSkipAt < 2000)) {
                        lastSkipKey = target.key
                        lastSkipAt = now
                        skip = null
                        player.seekTo((minOf(dur, target.segment.end + 0.3) * 1000).toLong())
                    }
                } else {
                    skip = target
                }
            }
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastSave >= 5000) {
                lastSave = nowMs
                saveHistory(library, request, progress[0], progress[1])
            }
            delay(250)
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
            }

            override fun onPlayerError(playbackError: PlaybackException) {
                // Keep the screen up and show the message.
                // The error code makes a report from the device diagnosable.
                error = "تعذر تشغيل الفيديو (${playbackError.errorCodeName})."
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    setShowSubtitleButton(true)
                    // The top bar follows the player controls: it hides and shows with them.
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisible = visibility == View.VISIBLE
                        },
                    )
                }
            },
            update = { view -> view.player = player },
        )

        // Top bar: close button and title. Hidden with the player controls, but kept while a menu is open.
        AnimatedVisibility(
            visible = controlsVisible || showSettings || showQualities,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xE61C1C1E))
                    .clickable { onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xE61C1C1E))
                    .clickable { showSettings = !showSettings; showQualities = false },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SlateIcons.Dots,
                    contentDescription = "الإعدادات",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            if ((files?.videos?.size ?: 0) > 1) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xE61C1C1E))
                        .clickable { showQualities = !showQualities }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = selectedQuality?.let { qualityLabel(it.quality) } ?: "Auto",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        }

        // Player settings: auto-skip toggles (the web's #settingsMenu).
        if (showSettings) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 56.dp, end = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xF21C1C1E))
                    .padding(16.dp)
                    .width(260.dp),
            ) {
                Text("التخطي التلقائي", color = Color(0x8AFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                AutoSkipRow("تخطي المقدمة (Intro)", skipIntro) { skipIntro = it; prefs.skipIntro = it }
                AutoSkipRow("تخطي النهاية (Outro)", skipOutro) { skipOutro = it; prefs.skipOutro = it }
                AutoSkipRow("Family Cut (تخطي المشاهد)", skipCuts) { skipCuts = it; prefs.skipCuts = it }
            }
        }

        // Quality list.
        if (showQualities && files != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 56.dp, end = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xF21C1C1E))
                    .padding(vertical = 6.dp)
                    .width(120.dp),
            ) {
                files!!.videos.sortedByDescending { it.quality.toIntOrNull() ?: -1 }.forEach { v ->
                    val active = v == selectedQuality
                    Text(
                        text = qualityLabel(v.quality),
                        color = if (active) SlateColors.Accent else Color.White,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { switchQuality(v) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // Skip button, shown when the auto-skip for this segment is off.
        skip?.let { target ->
            val label = when (target.kind) {
                SkipTarget.Kind.INTRO -> "تخطي المقدمة"
                SkipTarget.Kind.OUTRO -> "تخطي النهاية"
                SkipTarget.Kind.CUT -> "تخطي المشهد"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xE6FFFFFF))
                    .clickable {
                        val dur = player.duration.let { if (it == C.TIME_UNSET || it <= 0) 0.0 else it / 1000.0 }
                        lastSkipKey = target.key
                        lastSkipAt = System.currentTimeMillis()
                        skip = null
                        player.seekTo((minOf(dur, target.segment.end + 0.3) * 1000).toLong())
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(label, color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Spinner while the episode is fetched and while the video buffers.
        if ((loading || buffering) && error == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = SlateColors.Accent,
            )
        }

        error?.let { msg ->
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(msg, color = Color.White, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun AutoSkipRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IosSwitch(checked = checked, onCheckedChange = onChange)
    }
}
