package com.example.ui.navigation

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.DownloadEntity
import com.example.data.albox.AlboxApi
import com.example.data.albox.Episode
import com.example.data.albox.SearchItem
import com.example.data.albox.Season
import com.example.data.albox.ShowDetails
import com.example.data.albox.cleanEpisodeTitle
import com.example.data.downloads.DownloadsRepo
import com.example.data.library.FavoriteItem
import com.example.data.library.LibraryStore
import com.example.ui.common.Motion
import com.example.ui.details.DetailsRequest
import com.example.ui.details.DetailsScreen
import com.example.ui.downloads.QualityDialog
import com.example.ui.downloads.SeasonDownloadDialog
import com.example.ui.episodes.EpisodesScreen
import com.example.ui.library.DownloadsScreen
import com.example.ui.library.PosterGridScreen
import com.example.ui.library.SettingsOverlay
import com.example.ui.library.favoriteEntries
import com.example.ui.library.historyEntries
import com.example.ui.player.PlayRequest
import com.example.ui.player.PlayerScreen
import com.example.ui.search.SearchScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The episodes screen needs the show id for season requests, plus the loaded details. */
private data class EpisodesTarget(val showId: String, val show: ShowDetails)

/** A pending download that needs a quality choice first. */
private data class QualityRequest(
    val title: String,
    val folder: String,
    val filename: String,
    val poster: String,
    val episodeId: String,
    val qualities: List<String>,
)

/** Full-screen lists opened from the search screen's shortcuts. */
private enum class ListScreen { None, Favorites, History, Downloads }

/**
 * Root navigation. Search is always underneath. Lists (favorites, history, downloads) slide in
 * over it, details slides over those, and the episodes screen and the player sit on top.
 * Back closes the topmost layer, as window.handleAndroidBack does in index.html.
 */
@Composable
fun SlateNavigation(startOnDownloads: Boolean = false) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val safeTop: Dp = maxOf(38.dp, statusTop)

    val library = remember { LibraryStore(context) }
    var favVersion by remember { mutableIntStateOf(0) }
    var historyVersion by remember { mutableIntStateOf(0) }
    var perfMode by remember { mutableStateOf(readPerfMode(context)) }

    var detailsRequest by remember { mutableStateOf<DetailsRequest?>(null) }
    var detailsOpen by remember { mutableStateOf(false) }
    var episodesTarget by remember { mutableStateOf<EpisodesTarget?>(null) }
    var episodesOpen by remember { mutableStateOf(false) }
    var listScreen by remember { mutableStateOf(if (startOnDownloads) ListScreen.Downloads else ListScreen.None) }
    var playing by remember { mutableStateOf<PlayRequest?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var qualityRequest by remember { mutableStateOf<QualityRequest?>(null) }
    var seasonsFor by remember { mutableStateOf<ShowDetails?>(null) }
    var seasonsShowId by remember { mutableStateOf("") }

    // One handler decides which layer Back closes, from the top down.
    val anythingOpen = playing != null || settingsOpen || episodesOpen || detailsOpen || listScreen != ListScreen.None
    BackHandler(enabled = anythingOpen) {
        when {
            playing != null -> playing = null
            settingsOpen -> settingsOpen = false
            episodesOpen -> episodesOpen = false
            detailsOpen -> detailsOpen = false
            listScreen != ListScreen.None -> listScreen = ListScreen.None
        }
    }

    val searchShift by animateFloatAsState(
        targetValue = if (detailsOpen) -0.25f else 0f,
        animationSpec = tween(320, easing = Motion.Sheet),
        label = "searchShift",
    )
    val searchAlpha by animateFloatAsState(
        targetValue = if (detailsOpen) 0.35f else 1f,
        animationSpec = tween(320, easing = Motion.Sheet),
        label = "searchAlpha",
    )

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun openDetails(id: String, title: String, image: String) {
        episodesOpen = false
        detailsRequest = DetailsRequest(id = id, title = title, image = image)
        detailsOpen = true
    }

    fun openEpisodes(target: EpisodesTarget) {
        episodesTarget = target
        episodesOpen = true
    }

    fun startPlayback(request: PlayRequest) {
        playing = request
    }

    fun play(request: DetailsRequest, show: ShowDetails) {
        val info = show.info
        val poster = info.image.ifEmpty { request.image }
        val isMovie = info.type == "MOVIE" ||
            (info.type != "SERIES" && show.seasons.isEmpty() && show.episodes.isEmpty())
        when {
            isMovie -> {
                val epId = info.episodeId.ifEmpty { show.episodes.firstOrNull()?.id ?: request.id }
                startPlayback(PlayRequest(info.title.ifEmpty { request.title }, epId, poster, showId = request.id, type = "MOVIE"))
            }
            show.seasons.isNotEmpty() || show.episodes.isNotEmpty() ->
                openEpisodes(EpisodesTarget(showId = request.id, show = show))
            info.episodeId.isNotEmpty() ->
                startPlayback(PlayRequest(info.title.ifEmpty { request.title }, info.episodeId, poster, showId = request.id))
        }
    }

    /** Movie download, or a series picker, as the details download button does on the web. */
    fun onDetailsDownload(request: DetailsRequest, show: ShowDetails) {
        val isMovie = show.info.type == "MOVIE" ||
            (show.info.type != "SERIES" && show.seasons.isEmpty() && show.episodes.isEmpty())
        if (isMovie) {
            scope.launch {
                try {
                    val epId = show.info.episodeId.ifEmpty { show.episodes.firstOrNull()?.id ?: request.id }
                    val files = withContext(Dispatchers.IO) { AlboxApi.files(epId) }
                    val qualities = files.videos.map { it.quality }.distinct()
                        .sortedByDescending { it.toIntOrNull() ?: 0 }
                    if (qualities.isEmpty()) {
                        toast("لا توجد روابط تحميل متاحة")
                        return@launch
                    }
                    val title = show.info.title.ifEmpty { request.title }
                    val (folder, filename) = DownloadsRepo.pathFor(null, null, cleanEpisodeTitle(title))
                    qualityRequest = QualityRequest(
                        title = title,
                        folder = folder,
                        filename = filename,
                        poster = show.info.image.ifEmpty { request.image },
                        episodeId = epId,
                        qualities = qualities,
                    )
                } catch (e: Exception) {
                    toast("تعذر تجهيز التحميل")
                }
            }
        } else {
            seasonsFor = show
            seasonsShowId = request.id
        }
    }

    /** Download of one episode from the episodes screen: fetch qualities first. */
    fun onEpisodeDownload(episode: Episode, showTitle: String, seasonTitle: String?, poster: String) {
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) { AlboxApi.files(episode.id) }
                val qualities = files.videos.map { it.quality }.distinct()
                    .sortedByDescending { it.toIntOrNull() ?: 0 }
                if (qualities.isEmpty()) {
                    toast("لا توجد روابط تحميل متاحة")
                    return@launch
                }
                val clean = cleanEpisodeTitle(episode.title).replace(Regex("\\.mp4$", RegexOption.IGNORE_CASE), "").trim()
                val (folder, filename) = DownloadsRepo.pathFor(showTitle, seasonTitle, clean)
                val fullTitle = if (showTitle.isNotEmpty()) {
                    showTitle + " - " + (seasonTitle?.let { "$it - " } ?: "") + clean
                } else clean
                qualityRequest = QualityRequest(
                    title = fullTitle,
                    folder = folder,
                    filename = filename,
                    poster = poster,
                    episodeId = episode.id,
                    qualities = qualities,
                )
            } catch (e: Exception) {
                toast("فشل تجهيز التحميل")
            }
        }
    }

    fun enqueueOne(request: QualityRequest, quality: String) {
        qualityRequest = null
        scope.launch {
            DownloadsRepo.enqueue(
                context,
                listOf(
                    DownloadsRepo.QueueItem(
                        id = request.episodeId,
                        title = request.title,
                        folder = request.folder,
                        filename = request.filename,
                        quality = "${quality.removeSuffix("p")}p",
                        poster = request.poster,
                    )
                ),
            )
            toast("بدأ تحميل ${request.title}")
        }
    }

    /** Whole season, as downloadSeason does on the web. */
    fun downloadSeasons(show: ShowDetails, showId: String, seasons: List<Season>) {
        seasonsFor = null
        scope.launch {
            try {
                var total = 0
                for (season in seasons) {
                    val details = withContext(Dispatchers.IO) { AlboxApi.details(showId, season.id) }
                    val items = details.episodes.map { ep ->
                        val clean = cleanEpisodeTitle(ep.title).replace(Regex("\\.mp4$", RegexOption.IGNORE_CASE), "").trim()
                        val (folder, filename) = DownloadsRepo.pathFor(show.info.title, season.title, clean)
                        DownloadsRepo.QueueItem(
                            id = ep.id,
                            title = show.info.title + " - " + season.title + " - " + clean,
                            folder = folder,
                            filename = filename,
                            quality = "1080p",
                            poster = show.info.image,
                        )
                    }
                    total += items.size
                    DownloadsRepo.enqueue(context, items)
                }
                toast(if (total > 0) "تمت إضافة $total حلقة للتحميل" else "لا توجد حلقات للتحميل")
            } catch (e: Exception) {
                toast("فشل تجهيز التحميل")
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            // Search stays underneath; it shifts left and dims while details is open.
            SearchScreen(
                onOpenDetails = { item: SearchItem -> openDetails(item.id, item.title, item.image) },
                onOpenFavorites = { listScreen = ListScreen.Favorites },
                onOpenHistory = { listScreen = ListScreen.History },
                onOpenDownloads = { listScreen = ListScreen.Downloads },
                onOpenMenu = { settingsOpen = true },
                modifier = Modifier.graphicsLayer {
                    translationX = searchShift * widthPx
                    alpha = searchAlpha
                },
            )

            // Favorites, history, and downloads: full screens over search.
            AnimatedVisibility(
                visible = listScreen == ListScreen.Favorites,
                enter = slideInHorizontally(tween(320, easing = Motion.Sheet)) { it },
                exit = slideOutHorizontally(tween(320, easing = Motion.Sheet)) { it },
            ) {
                // Read the version so the list refreshes after changes.
                val entries = remember(favVersion) { favoriteEntries(library) }
                PosterGridScreen(
                    title = "المفضلة",
                    entries = entries,
                    emptyText = "لا توجد عناصر في المفضلة بعد.",
                    onBack = { listScreen = ListScreen.None },
                    onClick = { e -> openDetails(e.id, e.title, e.image) },
                    onRemove = { e ->
                        library.toggleFavorite(FavoriteItem(e.id, e.title, e.image))
                        favVersion++
                    },
                    safeTop = safeTop,
                )
            }
            AnimatedVisibility(
                visible = listScreen == ListScreen.History,
                enter = slideInHorizontally(tween(320, easing = Motion.Sheet)) { it },
                exit = slideOutHorizontally(tween(320, easing = Motion.Sheet)) { it },
            ) {
                val entries = remember(historyVersion) { historyEntries(library) }
                val history = remember(historyVersion) { library.getHistory() }
                PosterGridScreen(
                    title = "السجل",
                    entries = entries,
                    emptyText = "لم تشاهد أي شيء بعد.",
                    onBack = { listScreen = ListScreen.None },
                    onClick = { e ->
                        history.firstOrNull { it.epId == e.id }?.let { h ->
                            startPlayback(
                                PlayRequest(
                                    title = h.title.ifEmpty { "فيديو" },
                                    episodeId = h.epId,
                                    poster = h.image,
                                    showId = h.showId,
                                    type = h.type,
                                    seasonId = h.seasonId,
                                    seasonTitle = h.seasonTitle,
                                )
                            )
                        }
                    },
                    onRemove = { e ->
                        library.deleteHistoryItem(e.id)
                        historyVersion++
                    },
                    safeTop = safeTop,
                )
            }
            AnimatedVisibility(
                visible = listScreen == ListScreen.Downloads,
                enter = slideInHorizontally(tween(320, easing = Motion.Sheet)) { it },
                exit = slideOutHorizontally(tween(320, easing = Motion.Sheet)) { it },
            ) {
                DownloadsScreen(
                    onBack = { listScreen = ListScreen.None },
                    onPlayCompleted = { entity: DownloadEntity ->
                        startPlayback(
                            PlayRequest(
                                title = entity.title ?: entity.filename ?: "فيديو",
                                episodeId = entity.id,
                                poster = entity.seriesPoster.orEmpty(),
                                localPath = entity.localPath,
                                localQuality = entity.quality?.removeSuffix("p"),
                            )
                        )
                    },
                    safeTop = safeTop,
                )
            }

            AnimatedVisibility(
                visible = detailsOpen,
                enter = slideInHorizontally(tween(320, easing = Motion.Sheet)) { it },
                exit = slideOutHorizontally(tween(320, easing = Motion.Sheet)) { it },
            ) {
                val request = detailsRequest
                if (request != null) {
                    DetailsScreen(
                        request = request,
                        isFavorite = remember(favVersion, request.id) { library.isFavorite(request.id) },
                        onBack = { if (episodesOpen) episodesOpen = false else detailsOpen = false },
                        onToggleFavorite = { poster ->
                            // store the resolved poster so the favourites grid can load it
                            library.toggleFavorite(FavoriteItem(request.id, request.title, poster.ifEmpty { request.image }))
                            favVersion++
                        },
                        onPlay = { show -> play(request, show) },
                        onOpenSuggestion = { item -> openDetails(item.id, item.title, item.image) },
                        onDownload = { show -> onDetailsDownload(request, show) },
                        perfMode = perfMode,
                        safeTop = safeTop,
                    )
                }
            }

            AnimatedVisibility(
                visible = episodesOpen,
                enter = slideInHorizontally(tween(250, easing = Motion.Sheet)) { it },
                exit = slideOutHorizontally(tween(250, easing = Motion.Sheet)) { it },
            ) {
                val target = episodesTarget
                if (target != null) {
                    val showTitle = target.show.info.title.ifEmpty { detailsRequest?.title.orEmpty() }
                    EpisodesScreen(
                        showId = target.showId,
                        show = target.show,
                        onBack = { episodesOpen = false },
                        onEpisodeClick = { episode, _, cleanTitle ->
                            startPlayback(
                                PlayRequest(
                                    title = "$showTitle - $cleanTitle",
                                    episodeId = episode.id,
                                    poster = target.show.info.image,
                                    showId = target.showId,
                                )
                            )
                        },
                        onDownloadClick = { episode ->
                            onEpisodeDownload(episode, showTitle, null, target.show.info.image)
                        },
                        safeTop = safeTop,
                    )
                }
            }

            AnimatedVisibility(
                visible = playing != null,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(250)),
            ) {
                val request = playing
                if (request != null) {
                    PlayerScreen(
                        request = request,
                        onClose = {
                            playing = null
                            historyVersion++
                        },
                    )
                }
            }

            SettingsOverlay(
                visible = settingsOpen,
                onClose = { settingsOpen = false },
                perfMode = perfMode,
                onPerfChange = { on ->
                    perfMode = on
                    writePerfMode(context, on)
                },
            )

            qualityRequest?.let { req ->
                QualityDialog(
                    qualities = req.qualities,
                    onPick = { q -> enqueueOne(req, q) },
                    onDismiss = { qualityRequest = null },
                )
            }

            seasonsFor?.let { show ->
                SeasonDownloadDialog(
                    seasons = show.seasons,
                    onSeason = { s -> downloadSeasons(show, seasonsShowId, listOf(s)) },
                    onAll = { downloadSeasons(show, seasonsShowId, show.seasons) },
                    onDismiss = { seasonsFor = null },
                )
            }
        }
    }
}

private const val PERF_PREFS = "slate_prefs"
private const val PERF_KEY = "albox_perf_mode"

private fun readPerfMode(context: Context): Boolean =
    context.getSharedPreferences(PERF_PREFS, Context.MODE_PRIVATE).getBoolean(PERF_KEY, false)

private fun writePerfMode(context: Context, on: Boolean) {
    context.getSharedPreferences(PERF_PREFS, Context.MODE_PRIVATE).edit().putBoolean(PERF_KEY, on).apply()
}
