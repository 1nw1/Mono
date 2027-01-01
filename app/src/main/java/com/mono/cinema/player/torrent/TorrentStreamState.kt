package com.mono.cinema.player.torrent

enum class TorrentStreamStatus {
    IDLE,
    CONNECTING,
    FETCHING_METADATA,
    BUFFERING,
    STREAMING,
    ERROR
}

data class TorrentStreamState(
    val status: TorrentStreamStatus = TorrentStreamStatus.IDLE,
    val infoHash: String? = null,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val localUrl: String? = null,
    val progress: Float = 0f,
    val bufferProgress: Float = 0f,
    val downloadRateBytesPerSec: Long = 0L,
    val uploadRateBytesPerSec: Long = 0L,
    val numPeers: Int = 0,
    val numSeeds: Int = 0,
    val errorMessage: String? = null
) {
    val isActive: Boolean
        get() = status != TorrentStreamStatus.IDLE && status != TorrentStreamStatus.ERROR

    val isReadyToPlay: Boolean
        get() = status == TorrentStreamStatus.STREAMING && !localUrl.isNullOrBlank()
}
