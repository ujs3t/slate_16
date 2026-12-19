package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.albox.Episode
import com.example.data.albox.SearchItem
import com.example.data.albox.ShowDetails
import com.example.ui.common.Motion
import com.example.ui.details.DetailsRequest
import com.example.ui.details.DetailsScreen
import com.example.ui.episodes.EpisodesScreen
import com.example.ui.player.PlayerScreen
import com.example.ui.search.SearchScreen

/** The episodes screen needs the show id for season requests, plus the loaded details. */
private data class EpisodesTarget(val showId: String, val show: ShowDetails)

/**
 * Native replacement for the web app's screen stack:
 * search → details (slides in from the right, search moves 25% left and dims) → episodes.
 * Back handling matches window.handleAndroidBack in index.html.
 */
@Composable
fun SlateNavigation(
    onPlayEpisode: (title: String, episodeId: String, poster: String) -> Unit = { _, _, _ -> },
    onDownloadEpisode: (episode: Episode, showTitle: String, seasonTitle: String?) -> Unit = { _, _, _ -> },
) {
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val safeTop: Dp = maxOf(38.dp, statusTop)

    var detailsRequest by remember { mutableStateOf<DetailsRequest?>(null) }
    var detailsOpen by remember { mutableStateOf(false) }
    var episodesTarget by remember { mutableStateOf<EpisodesTarget?>(null) }
    var episodesOpen by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<PlayRequest?>(null) }

    BackHandler(enabled = detailsOpen && playing == null) {
        if (episodesOpen) episodesOpen = false else detailsOpen = false
    }
    BackHandler(enabled = playing != null) {
        playing = null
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

    fun openDetails(id: String, title: String, image: String) {
        episodesOpen = false
        detailsRequest = DetailsRequest(id = id, title = title, image = image)
        detailsOpen = true
    }

    fun openEpisodes(target: EpisodesTarget) {
        episodesTarget = target
        episodesOpen = true
    }

    fun startPlayback(title: String, episodeId: String, poster: String) {
        playing = PlayRequest(title = title, episodeId = episodeId)
        onPlayEpisode(title, episodeId, poster)
    }

    fun play(request: DetailsRequest, show: ShowDetails) {
        val info = show.info
        val poster = info.image.ifEmpty { request.image }
        val isMovie = info.type == "MOVIE" ||
            (info.type != "SERIES" && show.seasons.isEmpty() && show.episodes.isEmpty())
        when {
            isMovie -> {
                val epId = info.episodeId.ifEmpty { show.episodes.firstOrNull()?.id ?: request.id }
                startPlayback(info.title.ifEmpty { request.title }, epId, poster)
            }
            show.seasons.isNotEmpty() || show.episodes.isNotEmpty() ->
                openEpisodes(EpisodesTarget(showId = request.id, show = show))
            info.episodeId.isNotEmpty() ->
                startPlayback(info.title.ifEmpty { request.title }, info.episodeId, poster)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            // Search stays underneath; it shifts left and dims while details is open.
            SearchScreen(
                onOpenDetails = { item: SearchItem -> openDetails(item.id, item.title, item.image) },
                onOpenFavorites = {},
                onOpenHistory = {},
                onOpenDownloads = {},
                onOpenMenu = {},
                modifier = Modifier.graphicsLayer {
                    translationX = searchShift * widthPx
                    alpha = searchAlpha
                },
            )

            AnimatedVisibility(
                visible = detailsOpen,
                enter = slideInHorizontally(tween(320, easing = Motion.Sheet)) { it },
                exit = slideOutHorizontally(tween(320, easing = Motion.Sheet)) { it },
            ) {
                val request = detailsRequest
                if (request != null) {
                    DetailsScreen(
                        request = request,
                        isFavorite = false,
                        onBack = { if (episodesOpen) episodesOpen = false else detailsOpen = false },
                        onToggleFavorite = {},
                        onPlay = { show -> play(request, show) },
                        onOpenSuggestion = { item -> openDetails(item.id, item.title, item.image) },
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
                            startPlayback("$showTitle - $cleanTitle", episode.id, target.show.info.image)
                        },
                        onDownloadClick = { episode ->
                            onDownloadEpisode(episode, showTitle, null)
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
                        title = request.title,
                        episodeId = request.episodeId,
                        onClose = { playing = null },
                    )
                }
            }
        }
    }
}

private data class PlayRequest(val title: String, val episodeId: String)
