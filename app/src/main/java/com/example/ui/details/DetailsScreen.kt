package com.example.ui.details

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.albox.AlboxApi
import com.example.data.albox.SearchItem
import com.example.data.albox.ShowDetails
import com.example.data.albox.formatDuration
import com.example.data.albox.formatNumbers
import com.example.ui.common.CircleIconButton
import com.example.ui.common.Motion
import com.example.ui.common.RemoteImage
import com.example.ui.common.SlateIcons
import com.example.ui.common.SlateSpinner
import com.example.ui.common.negativeTopMargin
import com.example.ui.theme.Outfit
import com.example.ui.theme.ReadexPro
import com.example.ui.theme.SlateColors
import kotlinx.coroutines.CancellationException

/** What the details screen needs to open: the same triple openDetails() receives. */
data class DetailsRequest(val id: String, val title: String, val image: String)

private sealed interface LoadState {
    data object Loading : LoadState
    data class Loaded(val show: ShowDetails?) : LoadState
}

/**
 * Native port of #details-screen. Layout values come from style.css:
 * hero 45vh, info card pulled up 120px, poster 150x225 at -100px, etc.
 */
@Composable
fun DetailsScreen(
    request: DetailsRequest,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: (poster: String) -> Unit,
    onPlay: (ShowDetails) -> Unit,
    onOpenSuggestion: (SearchItem) -> Unit,
    onDownload: (ShowDetails) -> Unit,
    perfMode: Boolean,
    safeTop: Dp,
) {
    var state by remember(request.id) { mutableStateOf<LoadState>(LoadState.Loading) }
    LaunchedEffect(request.id) {
        state = LoadState.Loading
        state = try {
            LoadState.Loaded(AlboxApi.details(request.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadState.Loaded(null)
        }
    }

    val loaded = state as? LoadState.Loaded
    val show = loaded?.show
    val isLoaded = loaded != null
    val heroHeight = LocalConfiguration.current.screenHeightDp.dp * 0.45f
    val slidePx = with(LocalDensity.current) { 12.dp.roundToPx() }

    Box(modifier = Modifier.fillMaxSize().background(SlateColors.Background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 60.dp),
        ) {
            AnimatedVisibility(
                visible = isLoaded,
                enter = fadeIn(tween(250)) + slideInVertically(tween(250, easing = Motion.Sheet)) { slidePx },
                exit = fadeOut(tween(200)),
            ) {
                DetailsContent(
                    request = request,
                    show = show,
                    heroHeight = heroHeight,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onPlay = { show?.let(onPlay) },
                    onOpenSuggestion = onOpenSuggestion,
                    onDownload = onDownload,
                    perfMode = perfMode,
                )
            }
        }

        // .details-loader: centered spinner that fades out once loaded
        AnimatedVisibility(
            visible = !isLoaded,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            SlateSpinner()
        }

        // .back-button (right 20px) and .menu-button (left 20px)
        Box(modifier = Modifier.fillMaxSize()) {
            // RTL: TopStart is the physical right edge (as the web's right:20px back button)
            CircleIconButton(
                icon = SlateIcons.Back,
                iconSize = 24.dp,
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 14.dp + safeTop, start = 20.dp),
            )
            CircleIconButton(
                icon = SlateIcons.Dots,
                iconSize = 22.dp,
                onClick = {},
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp + safeTop, end = 20.dp),
            )
        }
    }
}

@Composable
private fun DetailsContent(
    request: DetailsRequest,
    show: ShowDetails?,
    heroHeight: Dp,
    isFavorite: Boolean,
    onToggleFavorite: (poster: String) -> Unit,
    onPlay: () -> Unit,
    onOpenSuggestion: (SearchItem) -> Unit,
    onDownload: (ShowDetails) -> Unit,
    perfMode: Boolean,
) {
    val info = show?.info
    val posterUrl = info?.image?.ifEmpty { null } ?: request.image
    val backdropUrl = info?.backgroundImage?.ifEmpty { null } ?: info?.image?.ifEmpty { null } ?: request.image
    val title = info?.title?.ifEmpty { null } ?: request.title
    val isSeries = info?.type == "SERIES"

    Box(modifier = Modifier.fillMaxWidth()) {
    Column {
        // .details-hero: backdrop scaled 1.2, blur(20px) brightness(.5), bottom fade to #121212
        Box(modifier = Modifier.fillMaxWidth().height(heroHeight).clipToBounds()) {
            RemoteImage(
                url = backdropUrl,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.2f
                        scaleY = 1.2f
                    }
                    .then(if (!perfMode && Build.VERSION.SDK_INT >= 31) Modifier.blur(20.dp) else Modifier),
            )
            // brightness(0.5) is the same as a 50% black overlay
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, SlateColors.Background))),
            )
        }

        // .details-info-card: margin-top -120px, width 90%, max 500, padding 150px 20px 30px
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 500.dp)
                .negativeTopMargin(120.dp)
                .align(Alignment.CenterHorizontally)
                .shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
                // background with a shape, not clip(): the poster overlaps the top edge
                .background(SlateColors.Surface, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 150.dp, start = 20.dp, end = 20.dp, bottom = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    color = SlateColors.White,
                    fontFamily = Outfit,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))

                // .details-meta: badges with #2A2A2C background
                Row(
                    modifier = Modifier.padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val year = info?.releaseYear.orEmpty()
                    if (year.isNotEmpty()) MetaBadge(AnnotatedString(year))
                    MetaBadge(AnnotatedString(if (isSeries) "مسلسل" else "فيلم"))
                    if (!isSeries) {
                        val duration = formatDuration(info?.lengthSec ?: 0L)
                        if (duration.isNotEmpty()) MetaBadge(AnnotatedString(duration))
                    }
                    MetaBadge(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = Color(0xFFFFD60A))) { append("★") }
                            append(" " + (info?.rating ?: "9.1"))
                        },
                    )
                }

                // .details-actions: play, favorite, download placeholder
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SlateColors.Accent)
                            .clickable(onClick = onPlay)
                            .padding(15.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = SlateIcons.Play,
                            contentDescription = null,
                            tint = SlateColors.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "تشغيل الآن",
                            color = SlateColors.White,
                            fontFamily = ReadexPro,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                        )
                    }
                    ActionSquare(
                        icon = SlateIcons.Heart,
                        tint = if (isFavorite) SlateColors.FavoriteRed else SlateColors.White,
                        onClick = { onToggleFavorite(posterUrl.orEmpty()) },
                    )
                    ActionSquare(
                        icon = SlateIcons.Download,
                        tint = SlateColors.White,
                        onClick = { show?.let(onDownload) },
                    )
                }
            }

        }

        // .details-extra-info: margin 30px auto, width 90%, max 500
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 500.dp)
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 30.dp),
        ) {
            Text(
                text = "القصة",
                color = SlateColors.White,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            )
            Spacer(Modifier.height(15.dp))
            Text(
                text = info?.description?.ifEmpty { null } ?: "لا يوجد وصف متاح حالياً.",
                color = Color(0xFFAEAEB2),
                fontFamily = ReadexPro,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Right,
            )

            // .info-grid: 2 columns, gap 15, margin-top 20
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                InfoItem(label = "المشاهدات", value = formatNumbers(info?.views ?: 0L), modifier = Modifier.weight(1f))
                InfoItem(label = "الإعجابات", value = formatNumbers(info?.likes ?: 0L), modifier = Modifier.weight(1f))
            }
        }

        val suggestions = show?.suggestions.orEmpty()
        if (suggestions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .widthIn(max = 500.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 30.dp),
            ) {
                Text(
                    text = "اقتراحات أخرى",
                    color = SlateColors.White,
                    fontFamily = ReadexPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 15.dp),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 15.dp),
                ) {
                    items(suggestions) { item ->
                        SuggestionCard(item = item, onClick = { onOpenSuggestion(item) })
                    }
                }
            }
        }
    }

    // .poster: 150x225, top at card top -100dp, centered. An overlay so no card layout can cut it.
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(y = heroHeight - 220.dp)
            .size(width = 150.dp, height = 225.dp)
            .shadow(15.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(16.dp))
            .background(SlateColors.PosterBackground),
    ) {
        RemoteImage(url = posterUrl, modifier = Modifier.fillMaxSize())
    }
    }

}

@Composable
private fun MetaBadge(text: AnnotatedString) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF2A2A2C))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            color = SlateColors.Muted,
            fontFamily = ReadexPro,
            fontSize = 14.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ActionSquare(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(55.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2A2C))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun InfoItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SlateColors.Surface)
            .padding(15.dp),
    ) {
        Text(text = label, color = SlateColors.Muted, fontFamily = ReadexPro, fontSize = 12.sp)
        Spacer(Modifier.height(5.dp))
        Text(
            text = value,
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun SuggestionCard(item: SearchItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SlateColors.PosterBackground),
        ) {
            RemoteImage(url = item.image, modifier = Modifier.fillMaxSize())
        }
        Text(
            text = item.title,
            modifier = Modifier.padding(top = 8.dp),
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
