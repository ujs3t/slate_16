package com.example.ui.episodes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.albox.AlboxApi
import com.example.data.albox.Episode
import com.example.data.albox.Season
import com.example.data.albox.ShowDetails
import com.example.data.albox.cleanEpisodeTitle
import com.example.ui.common.CircleIconButton
import com.example.ui.common.RemoteImage
import com.example.ui.common.SlateIcons
import com.example.ui.common.SlateSpinner
import com.example.ui.theme.Outfit
import com.example.ui.theme.ReadexPro
import com.example.ui.theme.SlateColors
import kotlinx.coroutines.CancellationException

/**
 * Native port of #episodes-screen. Shows the season tabs and the episode cards.
 * Season lists are cached in memory, like episodesMemoryCache in app.js.
 */
@Composable
fun EpisodesScreen(
    showId: String,
    show: ShowDetails,
    onBack: () -> Unit,
    onEpisodeClick: (Episode, index: Int, title: String) -> Unit,
    onDownloadClick: (Episode) -> Unit,
    safeTop: Dp,
) {
    val seasons: List<Season> = show.seasons
    var activeSeasonIndex by remember { mutableStateOf(0) }

    // Seeded with the first season's episodes, like openDetails() does.
    val cache = remember(showId, show.seasons) {
        mutableStateMapOf<String, List<Episode>>().also { map ->
            if (seasons.isNotEmpty()) map[seasons[0].id] = show.episodes
        }
    }
    var loadFailed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val activeSeasonId = seasons.getOrNull(activeSeasonIndex)?.id
    LaunchedEffect(activeSeasonId) {
        if (activeSeasonId == null || cache.containsKey(activeSeasonId)) return@LaunchedEffect
        loading = true
        loadFailed = false
        try {
            cache[activeSeasonId] = AlboxApi.details(showId, activeSeasonId).episodes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadFailed = true
        } finally {
            loading = false
        }
    }

    val episodes: List<Episode> = if (activeSeasonId == null) show.episodes else cache[activeSeasonId].orEmpty()
    val defaultPoster = show.info.image.ifEmpty { "" }

    Box(modifier = Modifier.fillMaxSize().background(SlateColors.Background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 85.dp + safeTop, bottom = 60.dp),
        ) {
            // .ep-header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 25.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = show.info.title,
                    color = SlateColors.White,
                    fontFamily = Outfit,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
                Text(
                    text = "اختر الحلقة التي تريد مشاهدتها",
                    color = SlateColors.Muted,
                    fontFamily = ReadexPro,
                    fontSize = 14.sp,
                )
            }

            // .seasons-tabs: horizontal scroll, gap 10
            if (seasons.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 25.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    seasons.forEachIndexed { index, season ->
                        SeasonTab(
                            title = season.title,
                            active = index == activeSeasonIndex,
                            onClick = { activeSeasonIndex = index },
                        )
                    }
                }
            }

            // .episodes-list: column, gap 12, padding 0 16
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "جاري التحميل...", color = SlateColors.Muted, fontFamily = ReadexPro)
                    }
                    loadFailed -> Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "فشل تحميل الحلقات.", color = SlateColors.Error, fontFamily = ReadexPro)
                    }
                    episodes.isEmpty() -> Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "لا توجد حلقات.", color = SlateColors.Muted, fontFamily = ReadexPro)
                    }
                    else -> episodes.forEachIndexed { index, episode ->
                        EpisodeCard(
                            episode = episode,
                            index = index,
                            fallbackPoster = defaultPoster,
                            onClick = {
                                val clean = cleanEpisodeTitle(episode.title.ifEmpty { (index + 1).toString() })
                                onEpisodeClick(episode, index, clean)
                            },
                            onDownload = { onDownloadClick(episode) },
                        )
                    }
                }
            }
        }

        // .back-button (right 20px)
        CircleIconButton(
            icon = SlateIcons.Back,
            iconSize = 24.dp,
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 14.dp + safeTop, end = 20.dp),
        )
    }
}

@Composable
private fun SeasonTab(title: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) SlateColors.Accent else SlateColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(
            text = title,
            color = if (active) SlateColors.White else Color(0xFFAEAEB2),
            fontFamily = ReadexPro,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun EpisodeCard(
    episode: Episode,
    index: Int,
    fallbackPoster: String,
    onClick: () -> Unit,
    onDownload: () -> Unit,
) {
    val cleanTitle = cleanEpisodeTitle(episode.title.ifEmpty { (index + 1).toString() })
    val thumb = episode.image.ifEmpty { fallbackPoster }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(90.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SlateColors.Surface)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // .ep-thumb: 140 wide, full height, dark gradient at the bottom
        Box(
            modifier = Modifier
                .width(140.dp)
                .fillMaxHeight()
                .background(SlateColors.PosterBackground),
        ) {
            RemoteImage(url = thumb, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.5f),
                        ),
                    ),
            )
        }

        // .ep-info: padding 12px 16px, right-aligned, title in blue, description clamped to 2 lines
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = cleanTitle,
                color = SlateColors.Accent,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                textAlign = TextAlign.Right,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
            Text(
                text = episode.description.ifEmpty { "حلقة" },
                color = SlateColors.White,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 19.6.sp,
                textAlign = TextAlign.Right,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // .ep-download-btn: 36px circle, #2A2A2C, icon 18px
        Box(
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(0xFF2A2A2C))
                .clickable(onClick = onDownload),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SlateIcons.Download,
                contentDescription = null,
                tint = Color(0xFFAEAEB2),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
