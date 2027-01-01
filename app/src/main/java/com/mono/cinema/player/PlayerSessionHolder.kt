package com.mono.cinema.player

import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.StreamSource
import com.mono.cinema.core.model.SubtitleTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackRequest(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val episode: Episode? = null,
    val nextEpisode: Episode? = null,
    val stream: StreamSource,
    val resumePositionMs: Long = 0L,
    val addonSubtitles: List<SubtitleTrack> = emptyList()
)

@Singleton
class PlayerSessionHolder @Inject constructor() {
    private val _currentRequest = MutableStateFlow<PlaybackRequest?>(null)
    val currentRequest: StateFlow<PlaybackRequest?> = _currentRequest.asStateFlow()

    fun setRequest(request: PlaybackRequest) {
        _currentRequest.value = request
    }

    fun clear() {
        _currentRequest.value = null
    }
}
