package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/** Colors copied from style.css so the native screens match the original look. */
object SlateColors {
    /** Replaces one colour at launch from the cached UI update. Unknown names are ignored. */
    fun override(name: String, color: Color) {
        when (name) {
            "Background" -> Background = color
            "Surface" -> Surface = color
            "SurfaceHover" -> SurfaceHover = color
            "Field" -> Field = color
            "Muted" -> Muted = color
            "Placeholder" -> Placeholder = color
            "PosterBackground" -> PosterBackground = color
            "Error" -> Error = color
            "Accent" -> Accent = color
            "FavoriteRed" -> FavoriteRed = color
            "Success" -> Success = color
            "White" -> White = color
            "Border" -> Border = color
            "ButtonBackground" -> ButtonBackground = color
            else -> Unit
        }
    }

    var Background = Color(0xFF121212)
        private set
    var Surface = Color(0xFF1C1C1E)
        private set
    var SurfaceHover = Color(0xFF2C2C2E)
        private set
    var Field = Color(0xFF2A2A2C)
        private set
    var Muted = Color(0xFF8E8E93)
        private set
    var Placeholder = Color(0xFF6B6B70)
        private set
    var PosterBackground = Color(0xFF3A3A3C)
        private set
    var Error = Color(0xFFFF3B30)
        private set
    var Accent = Color(0xFF0A84FF)
        private set
    var FavoriteRed = Color(0xFFE50914)
        private set
    var Success = Color(0xFF30D158)
        private set
    var White = Color(0xFFFFFFFF)
        private set
    var Border = Color(0x1FFFFFFF) // rgba(255,255,255,0.12)
        private set
    var ButtonBackground = Color(0xEB1C1C1E) // rgba(28,28,30,0.92)
        private set
}
