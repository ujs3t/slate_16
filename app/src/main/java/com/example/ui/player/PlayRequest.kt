package com.example.ui.player

/**
 * Everything the player needs. Online items carry only the episode id. Downloaded items
 * also carry [localPath], and the player plays that file instead of calling the API.
 */
data class PlayRequest(
    val title: String,
    val episodeId: String,
    val poster: String,
    val showId: String? = null,
    val type: String = "EPISODE",
    val seasonId: String? = null,
    val seasonTitle: String? = null,
    val localPath: String? = null,
    val localQuality: String? = null,
)
