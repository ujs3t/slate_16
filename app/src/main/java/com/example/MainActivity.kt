package com.example

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.textclassifier.TextClassifier
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.bridge.AndroidNativeBridge
import com.example.server.LocalMediaServer
import com.example.service.DownloadPipeline
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var mediaServer: LocalMediaServer
    private lateinit var bridge: AndroidNativeBridge
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var currentSafeTopDp = 38

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()

    private val mediaOkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectionPool(okhttp3.ConnectionPool(20, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ensureCacheDirectories()
        mediaServer = LocalMediaServer(this).apply { start() }

        webView = WebView(this).apply {
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            @Suppress("DEPRECATION")
            settings.setRenderPriority(WebSettings.RenderPriority.HIGH)
            settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
            setBackgroundColor(0xFF121212.toInt())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                setTextClassifier(TextClassifier.NO_OP)
            }
        }
        DownloadPipeline.webViewRef = webView

        bridge = AndroidNativeBridge(this, webView, mediaServer)
        webView.addJavascriptInterface(bridge, "AndroidNative")

        setupWindowInsets()
        setupWebViewClient()
        setupBackHandler()
        registerNetworkMonitor()

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")

        if (intent.getBooleanExtra("open_downloads", false)) {
            webView.postDelayed({
                webView.evaluateJavascript("window.openDownloadsScreen && window.openDownloadsScreen();", null)
            }, 800)
        }
    }

    override fun onResume() {
        super.onResume()
        applySafeTopToWebView()
    }

    private fun ensureCacheDirectories() {
        try {
            val baseCache = cacheDir
            if (!baseCache.exists()) baseCache.mkdirs()
            File(baseCache, "WebView/Default/HTTP Cache/Code Cache/js").mkdirs()
            File(baseCache, "WebView/Default/HTTP Cache/Code Cache/wasm").mkdirs()
            File(baseCache, "WebView/Default/GPUCache").mkdirs()
            codeCacheDir.mkdirs()
        } catch (e: Exception) {
            Log.w("MainActivity", "Cache dirs ensure notice: ${e.message}")
        }
    }

    private fun setupWindowInsets() {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            val statusBar = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val topPx = maxOf(statusBar.top, cutout.top)
            val density = resources.displayMetrics.density
            val topDp = if (density > 0) (topPx / density).toInt() else 38
            if (topDp != currentSafeTopDp) {
                currentSafeTopDp = if (topDp >= 36) topDp else 38
                applySafeTopToWebView()
            }

            // Calculate keyboard height excluding standard navigation bars
            val imePx = maxOf(0, ime.bottom - navBars.bottom)
            val imeDp = if (density > 0) (imePx / density).toInt() else 0
            val isImeVisible = insets.isVisible(WindowInsetsCompat.Type.ime()) && imeDp > 80
            webView.post {
                webView.evaluateJavascript(
                    "if (typeof onAndroidImeInsets === 'function') onAndroidImeInsets($imeDp, $isImeVisible);",
                    null
                )
            }

            insets
        }
    }

    private fun applySafeTopToWebView() {
        webView.post {
            webView.evaluateJavascript(
                "document.documentElement.style.setProperty('--safe-area-top', '${currentSafeTopDp}px');",
                null
            )
        }
    }

    private fun setupWebViewClient() {
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                Log.d("WebViewConsole", "[${consoleMessage?.messageLevel()}] ${consoleMessage?.message()} (line ${consoleMessage?.lineNumber()})")
                return true
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                Log.w("MainActivity", "WebView render process exited, handled gracefully")
                return true
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val target = request?.url?.toString() ?: return false
                if (target.startsWith("file://") || target.startsWith("https://local-download/") || target.contains("albox.co")) {
                    return false
                }
                // Do not launch external apps/choosers for video streams or links
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                applySafeTopToWebView()
            }
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null

                if (url.startsWith("https://local-download/")) {
                    val localUrl = url.replace("https://local-download/", "http://127.0.0.1:${mediaServer.getPort()}/")
                    return interceptLocalRequest(localUrl, request.requestHeaders)
                }

                if (url.contains("cinema.albox.co") || url.contains("albox.co")) {
                    return interceptAlboxRequest(url, request.requestHeaders)
                }

                if (url.startsWith("file:///subtitle") || url.contains("/subtitle.vtt")) {
                    val actualUrl = url.substringAfter("url=").substringBefore("&")
                    if (actualUrl.isNotEmpty()) {
                        return interceptAlboxRequest(actualUrl, request.requestHeaders)
                    }
                }

                return super.shouldInterceptRequest(view, request)
            }
        }
    }

    private fun interceptAlboxRequest(url: String, originalHeaders: Map<String, String>?): WebResourceResponse? {
        return try {
            val reqBuilder = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")

            var rangeHeaderValue: String? = null
            originalHeaders?.forEach { (k, v) ->
                if (k.equals("Range", ignoreCase = true)) {
                    rangeHeaderValue = v
                } else if (!k.equals("User-Agent", ignoreCase = true) && !k.equals("Host", ignoreCase = true)) {
                    reqBuilder.header(k, v)
                }
            }
            if (!rangeHeaderValue.isNullOrEmpty()) {
                reqBuilder.header("Range", rangeHeaderValue!!)
            }

            val hasRangeHeader = !rangeHeaderValue.isNullOrEmpty()
            val isMediaUrl = url.contains("/stream", ignoreCase = true) || url.contains(".mp4", ignoreCase = true) ||
                             url.contains(".mkv", ignoreCase = true) || url.contains(".webm", ignoreCase = true) ||
                             url.contains(".m3u8", ignoreCase = true) || url.contains("/video/", ignoreCase = true) ||
                             originalHeaders?.any { it.key.equals("Accept", ignoreCase = true) && it.value.contains("video") } == true

            val clientToUse = if (hasRangeHeader || isMediaUrl) mediaOkHttpClient else okHttpClient
            val response = clientToUse.newCall(reqBuilder.build()).execute()
            val rawContentType = response.header("Content-Type")
            val mimeType = rawContentType?.substringBefore(";")?.trim() ?: if (isMediaUrl) "video/mp4" else "application/json"
            val isMedia = mimeType.startsWith("video/") || mimeType.startsWith("audio/") || response.code == 206 || hasRangeHeader || isMediaUrl
            val encoding = if (isMedia) null else "utf-8"

            val responseHeaders = mutableMapOf<String, String>()
            response.headers.names().forEach { name ->
                responseHeaders[name] = response.headers[name] ?: ""
            }
            responseHeaders["Access-Control-Allow-Origin"] = "*"
            responseHeaders["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS, HEAD"
            responseHeaders["Access-Control-Allow-Headers"] = "*"
            if (isMedia || hasRangeHeader || response.code == 206) {
                responseHeaders["Accept-Ranges"] = "bytes"
            }

            val statusMessage = when (response.code) {
                206 -> "Partial Content"
                200 -> "OK"
                else -> response.message.ifEmpty { "OK" }
            }

            val bodyStream: InputStream = response.body?.byteStream() ?: ByteArrayInputStream(ByteArray(0))
            WebResourceResponse(mimeType, encoding, response.code, statusMessage, responseHeaders, bodyStream)
        } catch (e: Exception) {
            Log.e("MainActivity", "interceptAlboxRequest error for $url: ${e.message}")
            null
        }
    }

    private fun interceptLocalRequest(url: String, originalHeaders: Map<String, String>?): WebResourceResponse? {
        return try {
            val reqBuilder = Request.Builder().url(url)
            var rangeHeaderValue: String? = null
            originalHeaders?.forEach { (k, v) ->
                if (k.equals("Range", ignoreCase = true)) {
                    rangeHeaderValue = v
                } else if (!k.equals("Host", ignoreCase = true)) {
                    reqBuilder.header(k, v)
                }
            }
            if (!rangeHeaderValue.isNullOrEmpty()) {
                reqBuilder.header("Range", rangeHeaderValue!!)
            }

            val response = mediaOkHttpClient.newCall(reqBuilder.build()).execute()
            val rawContentType = response.header("Content-Type")
            val mimeType = rawContentType?.substringBefore(";")?.trim() ?: "video/mp4"

            val responseHeaders = mutableMapOf<String, String>()
            response.headers.names().forEach { name ->
                responseHeaders[name] = response.headers[name] ?: ""
            }
            responseHeaders["Access-Control-Allow-Origin"] = "*"
            responseHeaders["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS, HEAD"
            responseHeaders["Access-Control-Allow-Headers"] = "*"
            responseHeaders["Accept-Ranges"] = "bytes"

            val statusMessage = when (response.code) {
                206 -> "Partial Content"
                200 -> "OK"
                else -> response.message.ifEmpty { "OK" }
            }
            val bodyStream = response.body?.byteStream() ?: ByteArrayInputStream(ByteArray(0))
            WebResourceResponse(mimeType, null, response.code, statusMessage, responseHeaders, bodyStream)
        } catch (e: Exception) {
            Log.e("MainActivity", "interceptLocalRequest error for $url: ${e.message}")
            null
        }
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleAndroidBack ? window.handleAndroidBack() : false") { result ->
                    val handled = result == "true"
                    if (!handled) {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    fun setFullscreenMode(fullscreen: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val controller = window.insetsController ?: return
            if (fullscreen) {
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                controller.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            }
        } else {
            @Suppress("DEPRECATION")
            if (fullscreen) {
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
            } else {
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
    }

    fun setLandscapeOrientation(landscape: Boolean) {
        requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun registerNetworkMonitor() {
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                DownloadPipeline.resumeFailedDownloads(this@MainActivity)
                runOnUiThread {
                    webView.evaluateJavascript("window.onNetworkRestored && window.onNetworkRestored();", null)
                }
            }

            override fun onLost(network: Network) {
                runOnUiThread {
                    webView.evaluateJavascript("window.onNetworkLost && window.onNetworkLost();", null)
                }
            }
        }
        val request = NetworkRequest.Builder().build()
        connectivityManager?.registerNetworkCallback(request, networkCallback!!)
    }

    override fun onDestroy() {
        DownloadPipeline.webViewRef = null
        try {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        } catch (ignored: Exception) {}
        mediaServer.stop()
        webView.destroy()
        super.onDestroy()
    }
}
