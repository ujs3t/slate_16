package com.example.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.albox.Season
import com.example.ui.theme.ReadexPro
import com.example.ui.theme.SlateColors

/** Quality picker before a download, as promptQualitySelection in app.js. The best quality is preselected. */
@Composable
fun QualityDialog(
    qualities: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(qualities.firstOrNull().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateColors.Surface,
        title = {
            Text("اختر الجودة", color = SlateColors.White, fontFamily = ReadexPro, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column {
                qualities.forEach { q ->
                    val active = q == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) Color(0x260A84FF) else Color(0x0DFFFFFF))
                            .clickable { selected = q }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${q}p",
                            color = SlateColors.White,
                            fontFamily = ReadexPro,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(selected) }) {
                Text("تحميل", color = SlateColors.Accent, fontFamily = ReadexPro, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = SlateColors.Muted, fontFamily = ReadexPro)
            }
        },
    )
}

/**
 * Series download picker (openSeasonsDownloadModal in app.js): one row per season, plus
 * "download the whole series".
 */
@Composable
fun SeasonDownloadDialog(
    seasons: List<Season>,
    onSeason: (Season) -> Unit,
    onAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateColors.Surface,
        title = {
            Text("تحميل المسلسل", color = SlateColors.White, fontFamily = ReadexPro, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateColors.Accent)
                        .clickable(onClick = onAll)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text("تحميل المسلسل كامل", color = SlateColors.White, fontFamily = ReadexPro, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                seasons.forEach { s ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x0DFFFFFF))
                            .clickable { onSeason(s) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(s.title, color = SlateColors.White, fontFamily = ReadexPro, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateColors.Field)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("إلغاء", color = SlateColors.White, fontFamily = ReadexPro, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = null,
    )
}
