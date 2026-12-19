package com.example.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontFamily
import com.example.data.albox.AlboxApi
import com.example.data.albox.SearchItem
import com.example.ui.common.iosGlow
import androidx.compose.ui.unit.toDp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import com.example.ui.common.Motion
import com.example.ui.common.RemoteImage
import com.example.ui.common.SlateIcons
import com.example.ui.common.popIn
import com.example.ui.theme.Outfit
import com.example.ui.theme.ReadexPro
import com.example.ui.theme.SlateColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Native port of the web search screen (#search-screen in index.html).
 * Positions, colors, radii and animation timings come from style.css.
 */
@Composable
fun SearchScreen(
    onOpenDetails: (SearchItem) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var panelOpen by remember { mutableStateOf(false) }
    var errorShown by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<SearchItem>>(emptyList()) }
    var resultsVersion by remember { mutableIntStateOf(0) }

    // Same 300 ms debounce as the web input handler. A new query cancels the previous lookup.
    LaunchedEffect(query) {
        val term = query.trim()
        if (term.isEmpty()) {
            panelOpen = false
            errorShown = false
            results = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        try {
            results = AlboxApi.search(term)
            errorShown = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorShown = true
        }
        panelOpen = true
        resultsVersion++
    }

    val insetDensity = LocalDensity.current
    val statusTop = with(insetDensity) { WindowInsets.statusBars.getTop(this).toDp() }
    val safeTop = maxOf(38.dp, statusTop)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val panelMaxHeight = minOf(screenHeight * 0.42f, screenHeight - 280.dp)
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val fieldFraction = if (screenWidth <= 480.dp) 0.9f else 0.85f
    val compact = focused || panelOpen

    // body.keyboard-open -> -140px, body.has-search-results -> -95px
    val lift by animateDpAsState(
        targetValue = when {
            focused -> (-140).dp
            panelOpen -> (-95).dp
            else -> 0.dp
        },
        animationSpec = tween(320, easing = Motion.Smooth),
        label = "lift",
    )
    val logoBottom by animateDpAsState(
        targetValue = if (compact) 18.dp else 38.dp,
        animationSpec = tween(280, easing = Motion.Sheet),
        label = "logoBottom",
    )
    val logoScale by animateFloatAsState(
        targetValue = if (compact) 0.9f else 1f,
        animationSpec = tween(280, easing = Motion.Sheet),
        label = "logoScale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SlateColors.Background),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 90.dp + safeTop, bottom = 24.dp)
                    .graphicsLayer { translationY = lift.toPx() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Logo is always LTR (".logo-container { direction: ltr }").
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Logo(
                        modifier = Modifier
                            .padding(bottom = logoBottom)
                            .graphicsLayer {
                                scaleX = logoScale
                                scaleY = logoScale
                            },
                    )
                }

                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onFocusChanged = { focused = it },
                    focused = focused,
                    panelOpen = panelOpen,
                    fraction = fieldFraction,
                    panel = {
                        ResultsPanel(
                            open = panelOpen,
                            errorShown = errorShown,
                            results = results,
                            version = resultsVersion,
                            maxHeight = panelMaxHeight,
                            onItemClick = onOpenDetails,
                        )
                    },
                )

                if (!compact) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(fieldFraction * 0.94f)
                            .widthIn(max = 520.dp)
                            .padding(top = 30.dp),
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        ShortcutButton(
                            label = "المفضلة",
                            icon = SlateIcons.Heart,
                            delayMillis = 150,
                            onClick = onOpenFavorites,
                            modifier = Modifier.weight(1f),
                        )
                        ShortcutButton(
                            label = "السجل",
                            icon = SlateIcons.History,
                            delayMillis = 150,
                            onClick = onOpenHistory,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        TopBar(
            safeTop = safeTop,
            onOpenMenu = onOpenMenu,
            onOpenDownloads = onOpenDownloads,
        )
    }
}

@Composable
private fun Logo(modifier: Modifier = Modifier) {
    val sScale = remember { Animatable(2.2f) }
    val sAlpha = remember { Animatable(0f) }
    val restProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // animateS 0.85s: 0% scale 2.2 / opacity 0, 40% scale 1.1 / opacity 1, 100% scale 1
        launch {
            sScale.animateTo(
                1f,
                keyframes {
                    durationMillis = 850
                    2.2f at 0 using Motion.Pop
                    1.1f at 340 using Motion.Pop
                    1f at 850 using Motion.Pop
                },
            )
        }
        launch {
            sAlpha.animateTo(
                1f,
                keyframes {
                    durationMillis = 850
                    0f at 0 using Motion.Pop
                    1f at 340 using Motion.Pop
                    1f at 850
                },
            )
        }
        // animateWordRest 0.85s with 0.15s delay: hidden until 35%, then expands to 140dp.
        launch {
            delay(150)
            restProgress.animateTo(1f, tween(850, easing = LinearEasing))
        }
    }

    // Width of "late" itself, so the logo is centred on the text, not on an empty 140dp box.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val restWidth = with(density) {
        measurer.measure(
            text = AnnotatedString("late"),
            style = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 44.sp),
        ).size.width.toDp()
    }

    val p = restProgress.value
    val reveal = if (p < 0.35f) 0f else Motion.Smooth.transform(((p - 0.35f) / 0.65f).coerceIn(0f, 1f))
    val slide = Motion.Smooth.transform(p)

    Row(
        modifier = modifier
            .height(52.dp)
            .wrapContentWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "S",
            modifier = Modifier.graphicsLayer {
                scaleX = sScale.value
                scaleY = sScale.value
                alpha = sAlpha.value
            },
            color = SlateColors.White,
            fontFamily = Outfit,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            maxLines = 1,
            softWrap = false,
        )
        Box(
            modifier = Modifier.width(restWidth * reveal),
        ) {
            Text(
                text = "late",
                modifier = Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .graphicsLayer {
                        alpha = reveal
                        translationX = -6.dp.toPx() * (1f - slide)
                    },
                color = SlateColors.White,
                fontFamily = Outfit,
                fontWeight = FontWeight.Bold,
                fontSize = 44.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    focused: Boolean,
    panelOpen: Boolean,
    fraction: Float,
    panel: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var containerHeightPx by remember { mutableIntStateOf(0) }
    val containerScale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1f,
        animationSpec = tween(260, easing = Motion.Smooth),
        label = "containerScale",
    )
    val shadowElevation by animateDpAsState(
        targetValue = if (focused) 36.dp else 20.dp,
        animationSpec = tween(260, easing = Motion.Smooth),
        label = "containerShadow",
    )

    // Container and results panel are laid out like the web version:
    // the panel is absolutely positioned under the field (top: 100%, margin-top 12px),
    // so it does not move the logo or the field.
    Layout(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .widthIn(max = 550.dp)
            .popIn(delayMillis = 100),
        content = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { containerHeightPx = it.height }
                    .graphicsLayer {
                        scaleX = containerScale
                        scaleY = containerScale
                    }
                    .shadow(
                        elevation = shadowElevation,
                        shape = RoundedCornerShape(50.dp),
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                    .clip(RoundedCornerShape(50.dp))
                    .background(SlateColors.Field)
                    .iosGlow(RoundedCornerShape(50.dp))
                    .padding(horizontal = 25.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Icon(
                    imageVector = SlateIcons.Search,
                    contentDescription = null,
                    tint = SlateColors.Muted,
                    modifier = Modifier.size(22.dp),
                )
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = SlateColors.White,
                        fontSize = 17.sp,
                        fontFamily = ReadexPro,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Right,
                    ),
                    cursorBrush = SolidColor(SlateColors.White),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Search,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 15.dp)
                        .onFocusChanged { onFocusChanged(it.isFocused) },
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "اكتب ما تريد ان تبحثه",
                                    modifier = Modifier.fillMaxWidth(),
                                    color = SlateColors.Placeholder,
                                    fontFamily = ReadexPro,
                                    fontWeight = FontWeight.Light,
                                    fontSize = 17.sp,
                                    textAlign = TextAlign.Right,
                                    maxLines = 1,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            panel()
        },
    ) { measurables, constraints ->
        val fieldMeasurable = measurables[0]
        val panelMeasurable = measurables[1]
        val field = fieldMeasurable.measure(constraints)
        val panelPlaceable = panelMeasurable.measure(
            Constraints(
                minWidth = field.width,
                maxWidth = field.width,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            ),
        )
        layout(field.width, field.height) {
            field.placeRelative(0, 0)
            val gap = with(density) { 12.dp.roundToPx() }
            panelPlaceable.placeRelative(0, containerHeightPx + gap)
        }
    }
}

@Composable
private fun ResultsPanel(
    open: Boolean,
    errorShown: Boolean,
    results: List<SearchItem>,
    version: Int,
    maxHeight: Dp,
    onItemClick: (SearchItem) -> Unit,
) {
    // Always emit a node so the custom layout gets a stable child count.
    Box {
    AnimatedVisibility(
        visible = open,
        enter = fadeIn(tween(200)) + scaleIn(
            initialScale = 0.98f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f),
            animationSpec = tween(250, easing = Motion.Sheet),
        ),
        exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.98f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = Color.Black,
                    spotColor = Color.Black,
                )
                .clip(RoundedCornerShape(24.dp))
                .background(SlateColors.Surface)
                .iosGlow(RoundedCornerShape(24.dp))
                .border(1.dp, SlateColors.Border, RoundedCornerShape(24.dp))
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp),
        ) {
            when {
                errorShown -> Text(
                    text = "فشل الاتصال بالخادم",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    color = SlateColors.Error,
                    fontFamily = ReadexPro,
                    textAlign = TextAlign.Center,
                )
                results.isEmpty() -> Text(
                    text = "لا توجد نتائج مطابقة",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    color = SlateColors.Muted,
                    fontFamily = ReadexPro,
                    textAlign = TextAlign.Center,
                )
                else -> results.forEachIndexed { index, item ->
                    CascadeIn(index = index, version = version) { itemModifier ->
                        ResultItem(
                            item = item,
                            onClick = { onItemClick(item) },
                            modifier = itemModifier,
                        )
                    }
                }
            }
        }
    }
    }
}

/** `.search-results.active .result-item` = resultItemCascade 0.18s ease-out, delayed by index. */
@Composable
private fun CascadeIn(
    index: Int,
    version: Int,
    content: @Composable (Modifier) -> Unit,
) {
    val progress = remember(version) { Animatable(0f) }
    LaunchedEffect(version) {
        delay(
            when (index) {
                0 -> 20L
                1 -> 40L
                2 -> 60L
                else -> 80L
            },
        )
        progress.animateTo(1f, tween(180, easing = Motion.EaseOut))
    }
    val p = progress.value
    content(
        Modifier.graphicsLayer {
            alpha = p
            translationY = (p - 1f) * 4.dp.toPx()
        },
    )
}

@Composable
private fun ResultItem(
    item: SearchItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteImage(
            url = item.image,
            modifier = Modifier
                .padding(end = 15.dp)
                .size(width = 45.dp, height = 68.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SlateColors.PosterBackground),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = SlateColors.White,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
            Text(
                text = "${item.year} • " + (if (item.isSeries) "مسلسل" else "فيلم"),
                modifier = Modifier.fillMaxWidth(),
                color = SlateColors.Muted,
                fontFamily = ReadexPro,
                fontSize = 13.sp,
                textAlign = TextAlign.Right,
            )
        }
    }
}

@Composable
private fun ShortcutButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    delayMillis: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .popIn(delayMillis)
            .clip(RoundedCornerShape(20.dp))
            .background(SlateColors.Surface)
            .iosGlow(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SlateColors.White,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = label,
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun TopBar(
    safeTop: Dp,
    onOpenMenu: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(75.dp + safeTop)
            .background(
                Brush.verticalGradient(
                    0f to Color(0xF2121212),
                    0.65f to Color(0x99121212),
                    1f to Color.Transparent,
                ),
            ),
    )
    // .search-menu-btn (left 20px) and .downloads-menu-btn (left 78px), 48px circles.
    // Forced LTR so the offsets are measured from the left edge, as on the web.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(modifier = Modifier.fillMaxWidth()) {
        CircleButton(
            icon = SlateIcons.Dots,
            iconSize = 22.dp,
            iconStroke = false,
            modifier = Modifier
                .offset(x = 20.dp, y = 14.dp + safeTop)
                .popIn(0),
            onClick = onOpenMenu,
        )
        CircleButton(
            icon = SlateIcons.Download,
            iconSize = 22.dp,
            iconStroke = true,
            modifier = Modifier
                .offset(x = 78.dp, y = 14.dp + safeTop)
                .popIn(0),
            onClick = onOpenDownloads,
        )
    }
    }
}

@Composable
private fun CircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconSize: Dp,
    iconStroke: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .shadow(16.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(SlateColors.ButtonBackground)
            .iosGlow(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SlateColors.White,
            modifier = Modifier.size(iconSize),
        )
    }
}
