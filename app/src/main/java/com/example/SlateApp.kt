package com.example

import android.app.Application
import android.os.Build
import android.util.Log
import android.webkit.WebView
import java.io.File

class SlateApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val processName = getProcessName()
                if (packageName != processName) {
                    WebView.setDataDirectorySuffix(processName)
                }
            }

            // Pre-create cache and code cache directory hierarchies to prevent
            // Chromium simple_backend_impl directory creation errors
            val baseCache = cacheDir
            if (!baseCache.exists()) baseCache.mkdirs()

            val webViewDir = File(baseCache, "WebView")
            if (!webViewDir.exists()) webViewDir.mkdirs()

            val defaultDir = File(webViewDir, "Default")
            if (!defaultDir.exists()) defaultDir.mkdirs()

            val httpCache = File(defaultDir, "HTTP Cache")
            if (!httpCache.exists()) httpCache.mkdirs()

            val codeCache = File(httpCache, "Code Cache")
            if (!codeCache.exists()) codeCache.mkdirs()

            val jsCache = File(codeCache, "js")
            if (!jsCache.exists()) jsCache.mkdirs()

            val wasmCache = File(codeCache, "wasm")
            if (!wasmCache.exists()) wasmCache.mkdirs()

            val gpuCache = File(defaultDir, "GPUCache")
            if (!gpuCache.exists()) gpuCache.mkdirs()

            codeCacheDir.mkdirs()
        } catch (e: Exception) {
            Log.w("SlateApp", "Cache directories initialization notice: ${e.message}")
        }
    }
}
