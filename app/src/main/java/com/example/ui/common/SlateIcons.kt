package com.example.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icons built from the exact SVG path data used in index.html,
 * so the shapes match the original web UI.
 */
object SlateIcons {
    private const val SEARCH =
        "M21 21l-5.197-5.197m0 0A7.5 7.5 0 1 0 5.196 5.196a7.5 7.5 0 0 0 10.607 10.607z"
    private const val HEART =
        "M21 8.25c0-2.485-2.099-4.5-4.688-4.5-1.935 0-3.597 1.126-4.312 2.733-.715-1.607-2.377-2.733-4.313-2.733C5.1 3.75 3 5.765 3 8.25c0 7.22 9 12 9 12s9-4.78 9-12z"
    private const val HISTORY = "M12 6v6h4.5m4.5 0a9 9 0 1 1-18 0 9 9 0 0 1 18 0z"
    private const val DOWNLOAD =
        "M3 16.5v2.25A2.25 2.25 0 0 0 5.25 21h13.5A2.25 2.25 0 0 0 21 18.75V16.5M16.5 12L12 16.5m0 0L7.5 12m4.5 4.5V3"
    private const val BACK = "M15 15l6-6m0 0l-6-6M21 9h-12a6 6 0 0 0 0 12h3"
    private const val DOTS =
        "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"

    val Search: ImageVector by lazy { stroke("Search", SEARCH, 2f) }
    val Heart: ImageVector by lazy { stroke("Heart", HEART, 1.5f) }
    val History: ImageVector by lazy { stroke("History", HISTORY, 1.5f) }
    val Download: ImageVector by lazy { stroke("Download", DOWNLOAD, 2.2f) }
    val Back: ImageVector by lazy { stroke("Back", BACK, 2.2f) }
    val Dots: ImageVector by lazy { fill("Dots", DOTS) }
    private const val BOLT = "M13 2L3 14h9l-1 8 10-12h-9l1-8z"
    val Bolt: ImageVector by lazy { stroke("Bolt", BOLT, 2f) }
    val Play: ImageVector by lazy { fill("Play", "M8 5v14l11-7z") }

    private fun stroke(name: String, d: String, width: Float): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()

    private fun fill(name: String, d: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black))
            .build()
}
