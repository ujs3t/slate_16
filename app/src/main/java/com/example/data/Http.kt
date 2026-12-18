package com.example.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Shared HTTP client for the native screens. */
object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}
