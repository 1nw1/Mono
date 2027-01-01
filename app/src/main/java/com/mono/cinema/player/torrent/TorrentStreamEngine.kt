package com.mono.cinema.player.torrent

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionHandle
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.swig.settings_pack
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TorrentStreamEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(TorrentStreamState())
    val state: StateFlow<TorrentStreamState> = _state.asStateFlow()

    private val lock = Any()
    private var sessionManager: SessionManager? = null
    private var activeHandle: TorrentHandle? = null
    private var httpServer: LocalTorrentHttpServer? = null
    private var streamJob: Job? = null
    private var telemetryJob: Job? = null

    private val cacheRootDir: File
        get() = File(context.cacheDir, "mono_torrents").apply { mkdirs() }

    private fun ensureSession(): SessionManager = synchronized(lock) {
        val existing = sessionManager
        if (existing != null && existing.isRunning) return@synchronized existing

        val settings = SettingsPack().apply {
            setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
            setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
            setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
            setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
            setInteger(settings_pack.int_types.connections_limit.swigValue(), 180)
            setInteger(settings_pack.int_types.active_downloads.swigValue(), 2)
            setInteger(settings_pack.int_types.active_seeds.swigValue(), 1)
            setInteger(settings_pack.int_types.active_limit.swigValue(), 4)
            setInteger(settings_pack.int_types.alert_queue_size.swigValue(), 2000)
            setString(
                settings_pack.string_types.dht_bootstrap_nodes.swigValue(),
                "router.bittorrent.com:6881,router.utorrent.com:6881,dht.transmissionbt.com:6881,dht.aelitis.com:6881"
            )
            setString(settings_pack.string_types.user_agent.swigValue(), "Mono/1.1.0 libtorrent4j")
        }

        val manager = SessionManager()
        manager.start(SessionParams(settings))
        sessionManager = manager
        manager
    }

    fun startStream(
        infoHashOrMagnet: String,
        fileIdx: Int? = null,
        displayName: String? = null,
        trackers: List<String> = emptyList()
    ): StateFlow<TorrentStreamState> {
        stop()

        val hash = MagnetBuilder.extractInfoHash(infoHashOrMagnet)
        if (hash == null && !infoHashOrMagnet.startsWith("magnet:", ignoreCase = true)) {
            _state.value = TorrentStreamState(
                status = TorrentStreamStatus.ERROR,
                errorMessage = "Invalid InfoHash / Magnet link"
            )
            return state
        }

        _state.value = TorrentStreamState(
            status = TorrentStreamStatus.CONNECTING,
            infoHash = hash,
            fileName = displayName
        )

        streamJob = scope.launch {
            try {
                val manager = ensureSession()
                val magnetUri = MagnetBuilder.buildMagnetUri(
                    infoHashOrMagnet = infoHashOrMagnet,
                    displayName = displayName,
                    extraTrackers = trackers
                )

                val sessionDir = File(cacheRootDir, hash ?: "active_${System.currentTimeMillis()}").apply {
                    mkdirs()
                }

                _state.value = _state.value.copy(
                    status = TorrentStreamStatus.FETCHING_METADATA
                )

                val metadataBytes = manager.fetchMagnet(magnetUri, METADATA_TIMEOUT_SECONDS, sessionDir)
                if (!currentCoroutineContext().isActive) return@launch

                if (metadataBytes == null || metadataBytes.isEmpty()) {
                    _state.value = _state.value.copy(
                        status = TorrentStreamStatus.ERROR,
                        errorMessage = "Failed to fetch torrent metadata (no active peers/seeds found)."
                    )
                    return@launch
                }

                val torrentInfo = TorrentInfo(metadataBytes)
                val targetIndex = selectVideoFileIndex(torrentInfo, fileIdx)
                if (targetIndex < 0) {
                    _state.value = _state.value.copy(
                        status = TorrentStreamStatus.ERROR,
                        errorMessage = "No playable video file found in this torrent."
                    )
                    return@launch
                }

                val files = torrentInfo.files()
                val numFiles = files.numFiles()
                val selectedFileName = files.fileName(targetIndex)
                val selectedFilePath = files.filePath(targetIndex)
                val selectedFileSize = files.fileSize(targetIndex)
                val selectedFileOffset = files.fileOffset(targetIndex)
                val pieceLength = torrentInfo.pieceLength().coerceAtLeast(16 * 1024)
                val priorities = Array(numFiles) { idx ->
                    if (idx == targetIndex) Priority.DEFAULT else Priority.IGNORE
                }

                val backingFile = File(sessionDir, selectedFilePath)

                // Start download with sequential mode and only the selected file enabled
                manager.download(torrentInfo, sessionDir, null, priorities, null, TorrentFlags.SEQUENTIAL_DOWNLOAD)

                val handle = awaitHandle(manager, torrentInfo) ?: run {
                    _state.value = _state.value.copy(
                        status = TorrentStreamStatus.ERROR,
                        errorMessage = "Unable to initialize torrent stream handle."
                    )
                    return@launch
                }

                synchronized(lock) {
                    activeHandle = handle
                }

                handle.prioritizeFiles(priorities)
                handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)

                val firstPiece = (selectedFileOffset / pieceLength.toLong()).toInt().coerceAtLeast(0)
                val lastPiece = ((selectedFileOffset + selectedFileSize - 1L) / pieceLength.toLong()).toInt().coerceAtLeast(firstPiece)

                // Prioritize initial head pieces + tail piece (for MKV Cues / MP4 moov atom)
                prioritizeWindow(handle, firstPiece, (firstPiece + INITIAL_PREBUFFER_PIECES).coerceAtMost(lastPiece))
                if (lastPiece > firstPiece) {
                    handle.setPieceDeadline(lastPiece, 100)
                }

                val server = LocalTorrentHttpServer(
                    file = backingFile,
                    fileSize = selectedFileSize,
                    mimeType = LocalTorrentHttpServer.guessMimeType(selectedFileName),
                    pieceLength = pieceLength,
                    fileOffsetInTorrent = selectedFileOffset,
                    isPieceReady = { pieceIdx ->
                        runCatching { handle.isValid && handle.havePiece(pieceIdx) }.getOrDefault(false)
                    },
                    onPrioritizeRange = { startPiece, endPiece ->
                        runCatching {
                            if (handle.isValid) {
                                prioritizeWindow(handle, startPiece, endPiece)
                            }
                        }
                    }
                )
                val localUrl = server.start()
                synchronized(lock) {
                    httpServer = server
                }

                _state.value = _state.value.copy(
                    status = TorrentStreamStatus.BUFFERING,
                    fileName = selectedFileName,
                    fileSizeBytes = selectedFileSize,
                    localUrl = localUrl
                )

                startTelemetryLoop(handle, firstPiece, lastPiece)

                // Pre-buffer the head piece(s) so ExoPlayer starts cleanly without stalling
                val prebufferCount = minOf(INITIAL_READY_PIECES, lastPiece - firstPiece + 1).coerceAtLeast(1)
                val prebufferEnd = firstPiece + prebufferCount - 1
                val bufferDeadline = System.currentTimeMillis() + PREBUFFER_TIMEOUT_MS

                while (currentCoroutineContext().isActive && System.currentTimeMillis() < bufferDeadline) {
                    val readyPieces = (firstPiece..prebufferEnd).count { idx ->
                        runCatching { handle.isValid && handle.havePiece(idx) }.getOrDefault(false)
                    }
                    val fraction = readyPieces.toFloat() / prebufferCount.toFloat()
                    _state.value = _state.value.copy(bufferProgress = fraction.coerceIn(0f, 1f))
                    if (readyPieces >= prebufferCount && backingFile.exists()) {
                        break
                    }
                    delay(250L)
                }

                if (!currentCoroutineContext().isActive) return@launch

                _state.value = _state.value.copy(
                    status = TorrentStreamStatus.STREAMING,
                    bufferProgress = 1f,
                    localUrl = localUrl
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    status = TorrentStreamStatus.ERROR,
                    errorMessage = t.localizedMessage ?: "P2P streaming engine error"
                )
            }
        }

        return state
    }

    private fun startTelemetryLoop(handle: TorrentHandle, firstPiece: Int, lastPiece: Int) {
        telemetryJob?.cancel()
        telemetryJob = scope.launch {
            while (isActive) {
                runCatching {
                    if (handle.isValid) {
                        val st = handle.status()
                        val totalPieces = (lastPiece - firstPiece + 1).coerceAtLeast(1)
                        val progress = st.progress().coerceIn(0f, 1f)
                        _state.value = _state.value.copy(
                            progress = progress,
                            downloadRateBytesPerSec = st.downloadRate().toLong().coerceAtLeast(0L),
                            uploadRateBytesPerSec = st.uploadRate().toLong().coerceAtLeast(0L),
                            numPeers = st.numPeers().coerceAtLeast(0),
                            numSeeds = st.numSeeds().coerceAtLeast(0)
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    private suspend fun awaitHandle(manager: SessionManager, info: TorrentInfo): TorrentHandle? {
        val hash = info.infoHash()
        val deadline = System.currentTimeMillis() + 10_000L
        while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
            val found = runCatching { manager.find(hash) }.getOrNull()
            if (found != null && found.isValid) return found
            delay(150L)
        }
        return null
    }

    private fun prioritizeWindow(handle: TorrentHandle, startPiece: Int, endPiece: Int) {
        val safeEnd = endPiece.coerceAtLeast(startPiece)
        var deadlineMs = 0
        for (p in startPiece..safeEnd) {
            if (!handle.havePiece(p)) {
                handle.setPieceDeadline(p, deadlineMs)
                deadlineMs += 150
            }
        }
    }

    private fun selectVideoFileIndex(info: TorrentInfo, requestedIdx: Int?): Int {
        val files = info.files()
        val count = files.numFiles()
        if (count <= 0) return -1

        if (requestedIdx != null && requestedIdx in 0 until count) {
            val reqName = files.fileName(requestedIdx)
            if (VIDEO_EXTENSIONS.any { reqName.endsWith(it, ignoreCase = true) }) {
                return requestedIdx
            }
        }

        var bestVideoIdx = -1
        var bestVideoSize = -1L
        var largestIdx = 0
        var largestSize = -1L

        for (i in 0 until count) {
            val size = files.fileSize(i)
            val name = files.fileName(i)
            if (size > largestSize) {
                largestSize = size
                largestIdx = i
            }
            if (VIDEO_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) } && size > bestVideoSize) {
                bestVideoSize = size
                bestVideoIdx = i
            }
        }

        return if (bestVideoIdx >= 0) bestVideoIdx else largestIdx
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        telemetryJob?.cancel()
        telemetryJob = null

        val serverToStop: LocalTorrentHttpServer?
        val handleToRemove: TorrentHandle?
        val manager: SessionManager?
        synchronized(lock) {
            serverToStop = httpServer
            httpServer = null
            handleToRemove = activeHandle
            activeHandle = null
            manager = sessionManager
        }

        runCatching { serverToStop?.stop() }
        if (handleToRemove != null && manager != null) {
            runCatching {
                if (handleToRemove.isValid) {
                    manager.remove(handleToRemove, SessionHandle.DELETE_FILES)
                }
            }
        }

        // Clean leftover cache directories to save mobile storage
        scope.launch {
            runCatching {
                cacheRootDir.listFiles()?.forEach { child ->
                    child.deleteRecursively()
                }
            }
        }

        _state.value = TorrentStreamState(status = TorrentStreamStatus.IDLE)
    }

    fun release() {
        stop()
        synchronized(lock) {
            runCatching { sessionManager?.stop() }
            sessionManager = null
        }
    }

    companion object {
        private const val METADATA_TIMEOUT_SECONDS = 45
        private const val PREBUFFER_TIMEOUT_MS = 35_000L
        private const val INITIAL_PREBUFFER_PIECES = 12
        private const val INITIAL_READY_PIECES = 2
        private val VIDEO_EXTENSIONS = listOf(".mkv", ".mp4", ".avi", ".webm", ".mov", ".m4v", ".ts", ".m2ts", ".wmv")
    }
}
