package com.example.ui.library

import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DownloadEntity
import com.example.data.downloads.DownloadsRepo
import com.example.data.library.LibraryStore
import com.example.ui.common.CircleIconButton
import com.example.ui.common.IosSwitch
import com.example.data.update.UiUpdate
import com.example.ui.common.iosGlow
import com.example.ui.common.RemoteImage
import com.example.ui.common.SlateIcons
import com.example.ui.theme.ReadexPro
import com.example.ui.theme.SlateColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One card in the favorites or history grid. */
data class PosterEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val image: String,
    val progress: Float? = null,
)

/** Centred title with the back button at the start (right in RTL), as the web list screens. */
@Composable
internal fun CenteredTitleHeader(title: String, onBack: () -> Unit, safeTop: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = safeTop, start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        CircleIconButton(
            icon = SlateIcons.Back,
            iconSize = 24.dp,
            onClick = onBack,
            modifier = Modifier.size(44.dp).align(Alignment.TopStart),
        )
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun BackHeader(title: String, onBack: () -> Unit, safeTop: Dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = safeTop, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon = SlateIcons.Back,
            iconSize = 20.dp,
            onClick = onBack,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
        )
    }
}

/** Favorites and history: a grid of poster cards, with an empty-state message. */
@Composable
fun PosterGridScreen(
    title: String,
    entries: List<PosterEntry>,
    emptyText: String,
    onBack: () -> Unit,
    onClick: (PosterEntry) -> Unit,
    onRemove: ((PosterEntry) -> Unit)?,
    safeTop: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(SlateColors.Background)) {
        CenteredTitleHeader(title = title, onBack = onBack, safeTop = safeTop)
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(emptyText, color = SlateColors.Muted, fontFamily = ReadexPro, fontSize = 15.sp)
            }
        } else {
            // Two columns, as .list-grid on the web.
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(entries, key = { it.id }) { entry ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onClick(entry) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.85f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(SlateColors.PosterBackground),
                        ) {
                            RemoteImage(url = entry.image, modifier = Modifier.fillMaxSize())
                            if (onRemove != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(30.dp)
                                        .clip(CircleIconButtonShape)
                                        .background(SlateColors.ButtonBackground)
                                        .clickable { onRemove(entry) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("✕", color = SlateColors.White, fontSize = 13.sp)
                                }
                            }
                            entry.progress?.let { p ->
                                LinearProgressIndicator(
                                    progress = { p.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(4.dp),
                                    color = SlateColors.FavoriteRed,
                                    trackColor = Color(0x33FFFFFF),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = entry.title,
                            color = SlateColors.White,
                            fontFamily = ReadexPro,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            maxLines = 2,
                        )
                        if (entry.subtitle.isNotEmpty()) {
                            Text(
                                text = entry.subtitle,
                                color = SlateColors.Muted,
                                fontFamily = ReadexPro,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val CircleIconButtonShape = CircleShape

/** Builds the favorites grid entries from the store. */
fun favoriteEntries(store: LibraryStore): List<PosterEntry> =
    store.getFavorites().map { PosterEntry(id = it.id, title = it.title, subtitle = "", image = it.image) }

/** Builds the history grid entries from the store (progress and subtitle as on the web). */
fun historyEntries(store: LibraryStore): List<PosterEntry> =
    store.getHistory().map { h ->
        val progress = if (h.duration > 0) (h.currentTime / h.duration).toFloat() else null
        PosterEntry(
            id = h.epId,
            title = h.title.ifEmpty { "فيديو" },
            subtitle = h.seasonTitle.orEmpty(),
            image = h.image,
            progress = progress,
        )
    }

/** Downloads screen with the two tabs from the web: running and completed. */
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlayCompleted: (DownloadEntity) -> Unit,
    safeTop: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<DownloadEntity>>(emptyList()) }
    var completedTab by remember { mutableStateOf(false) }

    // The web app refreshes its list from native events. Here we poll the database once a second.
    LaunchedEffect(Unit) {
        while (true) {
            items = DownloadsRepo.all(context)
            delay(1000)
        }
    }

    val active = items.filter { it.status != "completed" }
    val completed = items.filter { it.status == "completed" }
    val shown = if (completedTab) completed else active

    Column(modifier = modifier.fillMaxSize().background(SlateColors.Background)) {
        DownloadsHeader(onBack = onBack, safeTop = safeTop)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TabChip("التحميلات الجارية (${active.size})", !completedTab, Modifier.weight(1f)) { completedTab = false }
            TabChip("التحميلات المكتملة (${completed.size})", completedTab, Modifier.weight(1f)) { completedTab = true }
        }
        BatteryBanner()
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "لا توجد تحميلات في هذا القسم.",
                    color = SlateColors.Muted,
                    fontFamily = ReadexPro,
                    fontSize = 15.sp,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                listItems(shown, key = { it.id }) { entity ->
                    DownloadRow(
                        entity = entity,
                        onPause = { scope.launch { DownloadsRepo.pause(context, entity.id) } },
                        onResume = { scope.launch { DownloadsRepo.resume(context, entity.id) } },
                        onDelete = { scope.launch { DownloadsRepo.delete(context, entity.id) } },
                        onPlay = { onPlayCompleted(entity) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadsHeader(onBack: () -> Unit, safeTop: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = safeTop, start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        CircleIconButton(
            icon = SlateIcons.Back,
            iconSize = 20.dp,
            onClick = onBack,
            modifier = Modifier.size(44.dp).align(Alignment.TopStart),
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "التحميلات",
                color = SlateColors.White,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "إدارة ومتابعة تحميلاتك للأفلام والمسلسلات",
                color = SlateColors.Muted,
                fontFamily = ReadexPro,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** .battery-opt-banner: asks Android to exempt the app from battery optimisation, as the web did. */
@Composable
private fun BatteryBanner() {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SlateColors.Surface)
            .iosGlow(RoundedCornerShape(16.dp))
            .clickable {
                try {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:" + context.packageName),
                    )
                    context.startActivity(intent)
                } catch (e: Exception) {
                    // Some devices do not offer this screen; nothing else to do.
                }
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x330A84FF)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                imageVector = SlateIcons.Bolt,
                contentDescription = null,
                tint = SlateColors.Accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "تحسين استمرار التحميل بالخلفية",
                color = SlateColors.White,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "انقر هنا للسماح بالتحميل المستمر دون توقف في الخلفية",
                color = SlateColors.Muted,
                fontFamily = ReadexPro,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun TabChip(text: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) SlateColors.Accent else SlateColors.Surface)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

private fun statusText(status: String): String = when (status) {
    "queued" -> "في الانتظار"
    "downloading" -> "جارٍ التحميل"
    "paused" -> "متوقف مؤقتاً"
    "failed" -> "فشل التحميل"
    "completed" -> "مكتمل"
    else -> status
}

@Composable
private fun DownloadRow(
    entity: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
) {
    val completed = entity.status == "completed"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SlateColors.Surface)
            .then(if (completed) Modifier.clickable(onClick = onPlay) else Modifier)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .background(SlateColors.PosterBackground),
        ) {
            RemoteImage(url = entity.seriesPoster, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entity.title ?: entity.filename ?: "فيديو",
                color = SlateColors.White,
                fontFamily = ReadexPro,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                maxLines = 2,
            )
            Spacer(Modifier.height(4.dp))
            val pct = if (entity.totalBytes > 0) " • ${(entity.progress)}%" else ""
            Text(
                text = statusText(entity.status) + if (completed) "" else pct,
                color = if (entity.status == "failed") SlateColors.Error else SlateColors.Muted,
                fontFamily = ReadexPro,
                fontSize = 12.sp,
            )
            if (!completed) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (entity.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = SlateColors.Accent,
                    trackColor = Color(0x33FFFFFF),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (!completed) {
                if (entity.status == "paused" || entity.status == "failed") {
                    SmallAction("استئناف", SlateColors.Accent, onResume)
                } else {
                    SmallAction("إيقاف", SlateColors.Muted, onPause)
                }
                Spacer(Modifier.height(6.dp))
            }
            SmallAction("حذف", SlateColors.Error, onDelete)
        }
    }
}

@Composable
private fun SmallAction(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SlateColors.Field)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(text, color = color, fontFamily = ReadexPro, fontWeight = FontWeight.Medium, fontSize = 12.sp)
    }
}

/**
 * Settings modal, as .modal-overlay / .modal-box on the web: a centred 90% (max 400dp) card
 * on a 72% black scrim, fading in while scaling from 0.85.
 */
@Composable
fun SettingsOverlay(visible: Boolean, onClose: () -> Unit, perfMode: Boolean, onPerfChange: (Boolean) -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(250)),
        exit = fadeOut(tween(250)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8000000))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .widthIn(max = 400.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SlateColors.Surface)
                    .iosGlow(RoundedCornerShape(24.dp))
                    .clickable(enabled = false) {}
                    .padding(25.dp),
            ) {
                Text(
                    "الإعدادات",
                    color = SlateColors.White,
                    fontFamily = ReadexPro,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
                // .perf-toggle-container
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SlateColors.Field)
                        .padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تسريع الموقع", color = SlateColors.White, fontFamily = ReadexPro, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                        Spacer(Modifier.height(3.dp))
                        Text("للأجهزة الضعيفة (يوقف البلور)", color = SlateColors.Muted, fontFamily = ReadexPro, fontSize = 12.sp)
                    }
                    IosSwitch(checked = perfMode, onCheckedChange = onPerfChange)
                }
                Spacer(Modifier.height(12.dp))
                UpdateCheckRow()
                // divider: border-top rgba(255,255,255,0.08) above the reset button
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
                Spacer(Modifier.height(14.dp))
                // #resetSettingsBtn
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x1AFF453A))
                        .border(1.dp, Color(0x4DFF453A), RoundedCornerShape(12.dp))
                        .clickable {
                            onPerfChange(false)
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("إعادة ضبط الإعدادات", color = Color(0xFFFF453A), fontFamily = ReadexPro, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
                Spacer(Modifier.height(12.dp))
                // .modal-close-btn
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateColors.Field)
                        .iosGlow(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClose)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("إغلاق", color = SlateColors.White, fontFamily = ReadexPro, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
            }
        }
    }
}

/** The "check for update" button under the performance toggle. Shows the result under it. */
@Composable
private fun UpdateCheckRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateColors.Field)
            .clickable(enabled = !checking) {
                checking = true
                message = null
                scope.launch {
                    message = when (UiUpdate.checkForUpdate(context)) {
                        UiUpdate.UpdateResult.UPDATED -> "تم تنزيل التحديث، يُطبَّق عند إعادة فتح التطبيق."
                        UiUpdate.UpdateResult.UP_TO_DATE -> "التطبيق محدّث."
                        UiUpdate.UpdateResult.FAILED -> "تعذر التحقق من التحديث. تحقق من الاتصال."
                    }
                    checking = false
                }
            }
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (checking) "جاري التحقق..." else "التحقق من التحديث",
            color = SlateColors.White,
            fontFamily = ReadexPro,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
        )
    }
    message?.let {
        Spacer(Modifier.height(6.dp))
        Text(text = it, color = SlateColors.Muted, fontFamily = ReadexPro, fontSize = 12.sp)
    }
}
