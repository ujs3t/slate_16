package com.example.data.albox

import kotlin.math.roundToLong

/** Port of formatDuration() in app.js: "1س 5د" / "45د". */
fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return ""
    val mins = (seconds / 60.0).roundToLong()
    val hrs = mins / 60
    val remMins = mins % 60
    return if (hrs > 0) "${hrs}س ${remMins}د" else "${mins}د"
}

/** Port of formatNumbers() in app.js: 1.2K, 3.4M, or 1,234. */
fun formatNumbers(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.1f", n / 1_000_000.0).removeSuffix(".0") + "M"
    n >= 1_000 -> String.format("%.1f", n / 1_000.0).removeSuffix(".0") + "K"
    else -> String.format("%,d", n)
}

private val episodeTitleRules: List<Pair<Regex, String>> = listOf(
    Regex("""الحلقة\s+episode\s*-\s*(\d+)\s+الحلقة\s+episode\s+\1""", RegexOption.IGNORE_CASE) to "الحلقة $1",
    Regex("""الحلقة\s+episode\s*-\s*(\d+)\s+الحلقة\s+episode\s*-\s*\1""", RegexOption.IGNORE_CASE) to "الحلقة $1",
    Regex("""الحلقة\s+(\d+)\s+الحلقة\s+\1""", RegexOption.IGNORE_CASE) to "الحلقة $1",
    Regex("""episode\s+(\d+)\s+episode\s+\1""", RegexOption.IGNORE_CASE) to "الحلقة $1",
    Regex("""الحلقة\s+الحلقة""") to "الحلقة",
    Regex("""الحلقة\s+episode""", RegexOption.IGNORE_CASE) to "الحلقة",
    Regex("""episode\s*-\s*(\d+)""", RegexOption.IGNORE_CASE) to "الحلقة $1",
    Regex("""episode\s*(\d+)""", RegexOption.IGNORE_CASE) to "الحلقة $1",
    Regex("""الحلقة\s*-\s*(\d+)""") to "الحلقة $1",
)

private val digitsOnly = Regex("""^\d+$""")
private val whitespaceRun = Regex("""\s+""")

/** Port of cleanEpisodeTitle() in app.js. */
fun cleanEpisodeTitle(title: String): String {
    if (title.isBlank()) return ""
    var str = title.trim()
    for ((regex, replacement) in episodeTitleRules) {
        str = regex.replace(str, replacement)
    }
    str = whitespaceRun.replace(str, " ").trim()
    if (digitsOnly.matches(str)) str = "الحلقة $str"
    return str
}
