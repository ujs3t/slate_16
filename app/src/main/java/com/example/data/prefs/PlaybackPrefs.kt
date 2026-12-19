package com.example.data.prefs

import android.content.Context

/**
 * Auto-skip toggles. The web app stores these in localStorage under
 * skip_intro / skip_outro / skip_cuts with the value "true".
 */
class PlaybackPrefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("slate_prefs", Context.MODE_PRIVATE)

    var skipIntro: Boolean
        get() = prefs.getBoolean(KEY_INTRO, false)
        set(v) = prefs.edit().putBoolean(KEY_INTRO, v).apply()

    var skipOutro: Boolean
        get() = prefs.getBoolean(KEY_OUTRO, false)
        set(v) = prefs.edit().putBoolean(KEY_OUTRO, v).apply()

    var skipCuts: Boolean
        get() = prefs.getBoolean(KEY_CUTS, false)
        set(v) = prefs.edit().putBoolean(KEY_CUTS, v).apply()

    private companion object {
        const val KEY_INTRO = "skip_intro"
        const val KEY_OUTRO = "skip_outro"
        const val KEY_CUTS = "skip_cuts"
    }
}
