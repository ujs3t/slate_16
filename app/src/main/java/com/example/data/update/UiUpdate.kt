package com.example.data.update

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import com.example.data.Http
import com.example.ui.theme.SlateColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

/**
 * UI-only update channel. The app downloads a small manifest with colour overrides and stores it.
 * The next launch applies it, so no new APK install is needed for those changes.
 *
 * Layout and behaviour are compiled into the APK, so they still need a normal install.
 */
object UiUpdate {
    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/ujs3t/slate_16/main/ui-update/manifest.json"

    private const val PREFS = "ui_update"
    private const val KEY_VERSION = "version"
    private const val KEY_COLORS = "colors"

    /** Applies the last stored update. Call before the first composition. */
    fun applyStored(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_COLORS, null) ?: return
        try {
            val colors = JSONObject(raw)
            for (key in colors.keys()) {
                parseColor(colors.optString(key))?.let { SlateColors.override(key, it) }
            }
        } catch (_: Exception) {
            // A broken stored update must never stop the app from starting.
            prefs.edit().remove(KEY_COLORS).remove(KEY_VERSION).apply()
        }
    }

    /** Result of an update check, shown to the user by the settings button. */
    enum class UpdateResult { UPDATED, UP_TO_DATE, FAILED }

    /** Downloads the manifest and stores it if it is newer. Applied on the next launch. */
    suspend fun checkForUpdate(context: Context): UpdateResult = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val body = try {
            Http.client.newCall(
                okhttp3.Request.Builder().url(MANIFEST_URL).header("Cache-Control", "no-cache").build(),
            ).execute().use { response ->
                if (!response.isSuccessful) return@withContext UpdateResult.FAILED
                response.body?.string() ?: return@withContext UpdateResult.FAILED
            }
        } catch (_: IOException) {
            return@withContext UpdateResult.FAILED
        }

        val manifest = try {
            JSONObject(body)
        } catch (_: Exception) {
            return@withContext UpdateResult.FAILED
        }
        val version = manifest.optInt("version", -1)
        if (version < 0) return@withContext UpdateResult.FAILED
        val storedVersion = prefs.getInt(KEY_VERSION, 0)
        if (version <= storedVersion) return@withContext UpdateResult.UP_TO_DATE

        // Keep only colours that parse and that the app knows about.
        val colors = manifest.optJSONObject("colors") ?: JSONObject()
        val valid = JSONObject()
        for (key in colors.keys()) {
            if (parseColor(colors.optString(key)) != null && isKnownColor(key)) {
                valid.put(key, colors.optString(key))
            }
        }

        prefs.edit().putInt(KEY_VERSION, version).putString(KEY_COLORS, valid.toString()).apply()
        UpdateResult.UPDATED
    }

    private fun isKnownColor(name: String): Boolean = name in KNOWN_COLORS

    private val KNOWN_COLORS = setOf(
        "Background", "Surface", "SurfaceHover", "Field", "Muted", "Placeholder", "PosterBackground",
        "Error", "Accent", "FavoriteRed", "Success", "White", "Border", "ButtonBackground",
    )

    /** Accepts #RRGGBB or #AARRGGBB. */
    private fun parseColor(value: String): Color? {
        if (!Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$").matches(value)) return null
        return try {
            Color(AndroidColor.parseColor(value))
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
