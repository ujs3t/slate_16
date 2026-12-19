package com.example.data.albox

import org.json.JSONArray
import org.json.JSONObject

/** A time range in seconds (intro, outro, or a recap/cut). */
data class Segment(val start: Double, val end: Double)

data class Markers(
    val intro: Segment? = null,
    val outro: Segment? = null,
    val cuts: List<Segment> = emptyList(),
) {
    val hasAny: Boolean get() = intro != null || outro != null || cuts.isNotEmpty()
}

/*
 * Port of parseTimeToSeconds / parseMarker / extractMarkers in app.js.
 * The server sends times as numbers (seconds or milliseconds) or strings ("mm:ss" / "hh:mm:ss").
 */

private fun isTruthy(v: Any?): Boolean = when (v) {
    null, JSONObject.NULL -> false
    is Boolean -> v
    is Number -> v.toDouble() != 0.0 && !v.toDouble().isNaN()
    is String -> v.isNotEmpty()
    else -> true
}

/** First key whose value is truthy in JS terms (the `a || b || c` chains in app.js). */
private fun JSONObject?.firstTruthy(vararg keys: String): Any? {
    if (this == null) return null
    for (k in keys) {
        val v = opt(k)
        if (isTruthy(v)) return v
    }
    return null
}

/** First key that is not null/undefined (the `a ?? b` chains in parseMarker). */
private fun JSONObject.firstNonNull(vararg keys: String): Any? {
    for (k in keys) {
        val v = opt(k)
        if (v != null && v != JSONObject.NULL) return v
    }
    return null
}

private fun numberOf(v: Any?): Double? = when (v) {
    is Number -> v.toDouble()
    is String -> v.trim().toDoubleOrNull()
    else -> null
}

internal fun parseTimeToSeconds(time: Any?, assumeMs: Boolean = false): Double {
    return when (time) {
        null, JSONObject.NULL -> 0.0
        is Number -> {
            val d = time.toDouble()
            if (assumeMs || d > 10000) d / 1000 else d
        }
        is String -> {
            val trimmed = time.trim()
            val parsed = trimmed.toDoubleOrNull()
            if (parsed != null && trimmed.isNotEmpty()) {
                if (assumeMs || parsed > 10000) parsed / 1000 else parsed
            } else {
                val parts = time.split(":")
                fun part(i: Int) = parts[i].replace(",", ".").trim().toDoubleOrNull() ?: Double.NaN
                when (parts.size) {
                    3 -> part(0) * 3600 + part(1) * 60 + part(2)
                    2 -> part(0) * 60 + part(1)
                    else -> 0.0
                }
            }
        }
        else -> 0.0
    }
}

internal fun parseMarker(m: JSONObject?, assumeMs: Boolean = false): Segment? {
    if (m == null) return null
    val start = parseTimeToSeconds(m.firstNonNull("start", "from", "begin", "startTime"), assumeMs)
    val end = parseTimeToSeconds(m.firstNonNull("end", "to", "finish", "endTime"), assumeMs)
    return if (!start.isNaN() && !end.isNaN() && end > start) Segment(start, end) else null
}

/** The first element of an array, or the object itself (mirrors `Array.isArray(x) ? x[0] : x`). */
private fun Any?.asMarkerObject(): JSONObject? = when (this) {
    is JSONArray -> optJSONObject(0)
    is JSONObject -> this
    else -> null
}

fun extractMarkers(data: JSONObject?): Markers {
    if (data == null) return Markers()

    val pa = data.firstTruthy("parental_access", "skip_times", "chapters", "markers") as? JSONObject ?: JSONObject()
    val length = numberOf(data.firstTruthy("length", "duration")) ?: 0.0

    var assumeMs = false
    val paIntroEnd = pa.optJSONObject("intro")?.let { numberOf(it.opt("end")) }
    val paOutroEnd = pa.optJSONObject("outro")?.let { numberOf(it.opt("end")) }
    if (length > 0 && paIntroEnd != null && paIntroEnd > length) assumeMs = true
    if (!assumeMs && length > 0 && paOutroEnd != null && paOutroEnd > length) assumeMs = true

    val intro = parseMarker(
        pa.firstTruthy("intro", "opening", "op").asMarkerObject()
            ?: data.firstTruthy("intro", "opening", "op").asMarkerObject(),
        assumeMs,
    )
    val outro = parseMarker(
        pa.firstTruthy("outro", "ending", "ed").asMarkerObject()
            ?: data.firstTruthy("outro", "ending", "ed").asMarkerObject(),
        assumeMs,
    )

    val raw = mutableListOf<JSONObject>()
    fun collect(arr: JSONArray?) {
        if (arr == null) return
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { raw.add(it) }
    }
    pa.optJSONArray("levels")?.let { levels ->
        for (i in 0 until levels.length()) collect(levels.optJSONObject(i)?.optJSONArray("cuts"))
    }
    collect(pa.optJSONArray("cuts"))
    collect(data.optJSONArray("cuts"))
    collect(pa.optJSONArray("recaps"))
    collect(data.optJSONArray("recaps"))
    collect(data.optJSONArray("segments"))

    val cuts = raw.mapNotNull { parseMarker(it, assumeMs) }.sortedBy { it.start }
    return Markers(intro = intro, outro = outro, cuts = cuts)
}
