package com.example

import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.example.data.update.UiUpdate
import com.example.ui.navigation.SlateNavigation
import com.example.ui.theme.MyApplicationTheme

/**
 * Native Compose entry point. The app used to be a WebView over the web assets; those are
 * removed, and every screen is now Compose.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val openDownloads = intent.getBooleanExtra("open_downloads", false)
        // Apply the stored UI update before composing; fetch the next one in the background.
        UiUpdate.applyStored(this)
        lifecycleScope.launch { UiUpdate.checkForUpdate(this@MainActivity) }

        setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                SlateNavigation(startOnDownloads = openDownloads)
            }
        }
    }
}
