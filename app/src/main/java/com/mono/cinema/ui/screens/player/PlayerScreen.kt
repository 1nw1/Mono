package com.mono.cinema.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.mono.cinema.core.datastore.SettingsDataStore
import com.mono.cinema.core.model.AppSettings
import com.mono.cinema.core.model.CustomTextOverlay
import com.mono.cinema.core.model.SubtitleAlignment
import com.mono.cinema.core.model.SubtitleCue
import com.mono.cinema.core.model.SubtitleFontFamily
import com.mono.cinema.core.model.SubtitleProfile
import com.mono.cinema.core.model.SubtitleStyle
import com.mono.cinema.core.model.SubtitleTrack
import com.mono.cinema.core.model.WatchProgress
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.LibraryRepository
import com.mono.cinema.player.PlaybackRequest
import com.mono.cinema.player.PlayerSessionHolder
import com.mono.cinema.player.SubtitleParser
import com.mono.cinema.player.torrent.TorrentStreamEngine
import com.mono.cinema.player.torrent.TorrentStreamState
import com.mono.cinema.player.torrent.TorrentStreamStatus
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val sessionHolder: PlayerSessionHolder,
    val okHttpClient: OkHttpClient,
    private val torrentStreamEngine: TorrentStreamEngine,
    private val settingsDataStore: SettingsDataStore,
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    val torrentState: StateFlow<TorrentStreamState> = torrentStreamEngine.state

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val subtitleProfiles: StateFlow<List<SubtitleProfile>> = libraryRepository.subtitleProfilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun startTorrentIfNeeded(req: PlaybackRequest) {
        if (!req.stream.isTorrent) {
            torrentStreamEngine.stop()
            return
        }
        val hashOrMagnet = req.stream.infoHash?.takeIf { it.isNotBlank() }
            ?: req.stream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
            ?: return
        torrentStreamEngine.startStream(
            infoHashOrMagnet = hashOrMagnet,
            fileIdx = req.stream.fileIdx,
            displayName = req.stream.filename ?: req.title,
            trackers = req.stream.trackers
        )
    }

    fun stopTorrent() {
        torrentStreamEngine.stop()
    }

    fun saveProgress(req: PlaybackRequest, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        viewModelScope.launch {
            libraryRepository.saveWatchProgress(
                WatchProgress(
                    mediaId = req.mediaId,
                    mediaType = req.mediaType,
                    title = req.title,
                    posterUrl = req.posterUrl,
                    backdropUrl = req.backdropUrl,
                    episodeId = req.episode?.id,
                    seasonNumber = req.episode?.seasonNumber,
                    episodeNumber = req.episode?.episodeNumber,
                    episodeTitle = req.episode?.title,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            )
        }
    }

    fun updateSubtitleStyle(transform: (SubtitleStyle) -> SubtitleStyle) {
        viewModelScope.launch { settingsDataStore.updateSubtitleStyle(transform) }
    }

    fun resetSubtitleStyle() {
        viewModelScope.launch { settingsDataStore.updateSubtitleStyle { SubtitleStyle() } }
    }

    fun updateCustomOverlay(transform: (CustomTextOverlay) -> CustomTextOverlay) {
        viewModelScope.launch { settingsDataStore.updateCustomOverlay(transform) }
    }

    fun saveProfile(name: String, style: SubtitleStyle) {
        if (name.isBlank()) return
        viewModelScope.launch {
            libraryRepository.saveSubtitleProfile(
                SubtitleProfile(
                    id = "profile_${System.currentTimeMillis()}",
                    name = name.trim(),
                    style = style
                )
            )
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch { libraryRepository.deleteSubtitleProfile(id) }
    }

    suspend fun loadRemoteSubtitle(track: SubtitleTrack): List<SubtitleCue> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(track.url).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val text = resp.body?.string().orEmpty()
                SubtitleParser.parse(text, track.format)
            }
        }.getOrDefault(emptyList())
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val request by viewModel.sessionHolder.currentRequest.collectAsStateWithLifecycle()
    val torrentState by viewModel.torrentState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profiles by viewModel.subtitleProfiles.collectAsStateWithLifecycle()
    val strings = LocalMonoStrings.current
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    val req = request
    if (req == null || !req.stream.canPlayInternally) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            TextButton(onClick = onBack) { Text("No stream loaded — Go back", color = Color.White) }
        }
        return
    }

    // Lock landscape & immersive fullscreen while playing
    DisposableEffect(Unit) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        onDispose {
            activity?.requestedOrientation = prevOrientation
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Start and stop embedded P2P engine lifecycle for torrent streams
    DisposableEffect(req.stream.id) {
        if (req.stream.isTorrent) {
            viewModel.startTorrentIfNeeded(req)
        }
        onDispose {
            if (req.stream.isTorrent) {
                viewModel.stopTorrent()
            }
        }
    }

    val resolvedPlaybackUrl: String? = if (req.stream.isTorrent) {
        if (torrentState.isReadyToPlay) torrentState.localUrl else null
    } else {
        req.stream.url
    }

    if (resolvedPlaybackUrl.isNullOrBlank()) {
        TorrentPreparingOverlay(
            req = req,
            state = torrentState,
            isArabic = strings.isArabic,
            onRetry = { viewModel.startTorrentIfNeeded(req) },
            onBack = {
                viewModel.stopTorrent()
                onBack()
            }
        )
        return
    }

    // Build ExoPlayer with OkHttpDataSource supporting custom HTTP headers & longer timeout for local P2P loopback
    val exoPlayer = remember(resolvedPlaybackUrl) {
        val httpClient = if (req.stream.isTorrent) {
            viewModel.okHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .build()
        } else {
            viewModel.okHttpClient
        }
        val dataSourceFactory = OkHttpDataSource.Factory(httpClient).apply {
            if (!req.stream.isTorrent && req.stream.headers.isNotEmpty()) {
                setDefaultRequestProperties(req.stream.headers)
            }
            setUserAgent(req.stream.headers["User-Agent"] ?: "Mono-Android/1.1")
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build().apply {
                setMediaItem(Media3Item.fromUri(Uri.parse(resolvedPlaybackUrl)))
                setPlaybackSpeed(settings.defaultPlaybackSpeed)
                if (req.resumePositionMs > 5000L) {
                    seekTo(req.resumePositionMs)
                }
                prepare()
                playWhenReady = true
            }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(req.resumePositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var currentSpeed by remember { mutableFloatStateOf(settings.defaultPlaybackSpeed) }
    var isSpeedBoosted by remember { mutableStateOf(false) }

    // Subtitle state
    var activeCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var activeSubtitleLabel by remember { mutableStateOf<String?>(null) }

    // Gesture HUD overlays
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudFraction by remember { mutableFloatStateOf(0f) }
    var hudIsBrightness by remember { mutableStateOf(false) }
    var seekFeedback by remember { mutableStateOf<String?>(null) }
    var elapsedPlaySeconds by remember { mutableLongStateOf(0L) }

    // Local subtitle file picker (SRT / VTT / ASS)
    val subtitleFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
            }
            val hint = uri.toString().substringAfterLast('.', "srt")
            val parsed = SubtitleParser.parse(content, hint)
            activeCues = parsed
            activeSubtitleLabel = uri.lastPathSegment ?: "Local subtitle"
            Toast.makeText(context, "Loaded ${parsed.size} subtitle cues", Toast.LENGTH_SHORT).show()
        }
    }

    // Custom font importer (TTF / OTF)
    val fontFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                val fontsDir = File(context.filesDir, "custom_fonts").apply { mkdirs() }
                val dest = File(fontsDir, "mono_sub_font_${System.currentTimeMillis()}.ttf")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.absolutePath
            }
            viewModel.updateSubtitleStyle {
                it.copy(
                    fontFamily = SubtitleFontFamily.CUSTOM,
                    customFontPath = savedPath,
                    customFontName = uri.lastPathSegment ?: "Custom Font"
                )
            }
            Toast.makeText(context, "Custom font imported", Toast.LENGTH_SHORT).show()
        }
    }

    // ExoPlayer listener & disposal
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    playbackError = null
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
                isBuffering = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            viewModel.saveProgress(req, exoPlayer.currentPosition, exoPlayer.duration)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Position ticker + periodic auto-save every 5 seconds
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            positionMs = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (dur > 0) durationMs = dur
            if (exoPlayer.isPlaying) {
                tick++
                if (tick % 10 == 0) {
                    elapsedPlaySeconds++
                    if (elapsedPlaySeconds % 5L == 0L) {
                        viewModel.saveProgress(req, positionMs, durationMs)
                    }
                }
            }
            delay(100L)
        }
    }

    // Auto-hide HUD indicators
    LaunchedEffect(hudLabel) {
        if (hudLabel != null) {
            delay(900L)
            hudLabel = null
        }
    }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(700L)
            seekFeedback = null
        }
    }

    // Load preferred addon subtitle automatically if available
    LaunchedEffect(req.addonSubtitles, settings.subtitleStyle.preferredLanguage) {
        if (activeCues.isEmpty() && req.addonSubtitles.isNotEmpty()) {
            val pref = settings.subtitleStyle.preferredLanguage
            val match = req.addonSubtitles.firstOrNull { it.lang.startsWith(pref, true) }
                ?: req.addonSubtitles.firstOrNull()
            if (match != null) {
                val cues = viewModel.loadRemoteSubtitle(match)
                if (cues.isNotEmpty()) {
                    activeCues = cues
                    activeSubtitleLabel = match.label
                }
            }
        }
    }

    val subStyle = settings.subtitleStyle
    val activeCue = remember(activeCues, positionMs, subStyle.delayMs, subStyle.enabled) {
        if (!subStyle.enabled || activeCues.isEmpty()) null
        else SubtitleParser.findActiveCue(activeCues, positionMs, subStyle.delayMs)
    }

    val customTypeface = remember(subStyle.fontFamily, subStyle.customFontPath) {
        if (subStyle.fontFamily == SubtitleFontFamily.CUSTOM && !subStyle.customFontPath.isNullOrBlank()) {
            runCatching { FontFamily(Typeface.createFromFile(subStyle.customFontPath)) }.getOrNull()
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Touch Gesture Layer (Left = Brightness, Right = Volume, Center = Tap / Double Tap / Long Press)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, settings.gestures) {
                    detectTapGestures(
                        onTap = {
                            if (isLocked) {
                                controlsVisible = !controlsVisible
                            } else if (settings.gestures.singleTapToggleEnabled) {
                                controlsVisible = !controlsVisible
                            }
                        },
                        onDoubleTap = { offset ->
                            if (!isLocked && settings.gestures.doubleTapSeekEnabled) {
                                val deltaMs = settings.gestures.doubleTapSeekSeconds * 1000L
                                if (offset.x < size.width / 2f) {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - deltaMs).coerceAtLeast(0L))
                                    seekFeedback = "-${settings.gestures.doubleTapSeekSeconds}s"
                                } else {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + deltaMs).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                                    seekFeedback = "+${settings.gestures.doubleTapSeekSeconds}s"
                                }
                            }
                        },
                        onLongPress = {
                            if (!isLocked && settings.gestures.longPressFastForwardEnabled) {
                                isSpeedBoosted = true
                                exoPlayer.setPlaybackSpeed(2.0f)
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isSpeedBoosted) {
                                isSpeedBoosted = false
                                exoPlayer.setPlaybackSpeed(currentSpeed)
                            }
                        }
                    )
                }
        ) {
            // Left Brightness Drag Zone
            if (!isLocked && settings.gestures.brightnessGestureEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.32f)
                        .align(Alignment.CenterStart)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                val window = activity?.window ?: return@detectVerticalDragGestures
                                val lp = window.attributes
                                val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                val next = (current - dragAmount / 600f).coerceIn(0.02f, 1f)
                                lp.screenBrightness = next
                                window.attributes = lp
                                hudIsBrightness = true
                                hudFraction = next
                                hudLabel = "${(next * 100).roundToInt()}%"
                            }
                        }
                )
            }
            // Right Volume Drag Zone
            if (!isLocked && settings.gestures.volumeGestureEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.32f)
                        .align(Alignment.CenterEnd)
                        .pointerInput(Unit) {
                            var accum = 0f
                            detectVerticalDragGestures { _, dragAmount ->
                                accum -= dragAmount
                                val step = 45f
                                if (kotlin.math.abs(accum) >= step) {
                                    val dir = if (accum > 0) 1 else -1
                                    accum = 0f
                                    val curr = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val next = (curr + dir).coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                    hudIsBrightness = false
                                    hudFraction = next.toFloat() / maxVolume.toFloat()
                                    hudLabel = "${(hudFraction * 100).roundToInt()}%"
                                }
                            }
                        }
                )
            }
        }

        // Pro Subtitle Overlay (updates instantly without restarting video!)
        if (activeCue != null) {
            val resolvedFont = customTypeface ?: when (subStyle.fontFamily) {
                SubtitleFontFamily.SANS_SERIF -> FontFamily.SansSerif
                SubtitleFontFamily.SERIF -> FontFamily.Serif
                SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
                else -> FontFamily.Default
            }
            val textAlign = when (subStyle.alignment) {
                SubtitleAlignment.START -> TextAlign.Start
                SubtitleAlignment.END -> TextAlign.End
                SubtitleAlignment.CENTER -> TextAlign.Center
            }
            val shadow = if (subStyle.shadowEnabled) {
                Shadow(
                    color = Color(subStyle.shadowColorArgb.toInt()).copy(alpha = subStyle.shadowOpacity),
                    offset = Offset(2f, 2f),
                    blurRadius = subStyle.shadowRadius
                )
            } else null

            val bottomPad = (subStyle.verticalPositionPercent * 4f).dp
            val dir = if (subStyle.forceRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.9f)
                        .padding(bottom = bottomPad),
                    contentAlignment = Alignment.Center
                ) {
                    val bgModifier = if (subStyle.backgroundEnabled) {
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(subStyle.backgroundColorArgb.toInt()).copy(alpha = subStyle.backgroundOpacity))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    } else Modifier

                    Box(modifier = bgModifier, contentAlignment = Alignment.Center) {
                        if (subStyle.outlineEnabled) {
                            Text(
                                text = activeCue.text,
                                textAlign = textAlign,
                                style = TextStyle(
                                    color = Color(subStyle.outlineColorArgb.toInt()),
                                    fontSize = subStyle.fontSizeSp.sp,
                                    fontFamily = resolvedFont,
                                    fontWeight = if (subStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                                    lineHeight = (subStyle.fontSizeSp * subStyle.lineSpacingMultiplier).sp,
                                    drawStyle = Stroke(width = subStyle.outlineWidth * 2f, join = StrokeJoin.Round)
                                )
                            )
                        }
                        Text(
                            text = activeCue.text,
                            textAlign = textAlign,
                            style = TextStyle(
                                color = Color(subStyle.textColorArgb.toInt()),
                                fontSize = subStyle.fontSizeSp.sp,
                                fontFamily = resolvedFont,
                                fontWeight = if (subStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                                lineHeight = (subStyle.fontSizeSp * subStyle.lineSpacingMultiplier).sp,
                                shadow = shadow
                            )
                        )
                    }
                }
            }
        }

        // Custom User Text Overlay
        val overlay = settings.customOverlay
        if (overlay.enabled && overlay.text.isNotBlank() &&
            (overlay.durationSeconds == 0 || elapsedPlaySeconds <= overlay.durationSeconds)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = (overlay.verticalPositionPercent * 3f).dp)
            ) {
                Text(
                    text = overlay.text,
                    color = Color(overlay.textColorArgb.toInt()),
                    fontSize = overlay.fontSizeSp.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Buffering / Error state
        if (isBuffering) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        playbackError?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(0.82f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(err, color = MonoColors.Error, textAlign = TextAlign.Center, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    playbackError = null
                    exoPlayer.prepare()
                    exoPlayer.play()
                }) { Text(strings.retry, color = Color.White) }
            }
        }

        // Brightness / Volume HUD indicator
        hudLabel?.let { lbl ->
            Column(
                modifier = Modifier
                    .align(if (hudIsBrightness) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 36.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(0.75f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (hudIsBrightness) Icons.Rounded.BrightnessHigh else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { hudFraction },
                    modifier = Modifier.width(64.dp).height(5.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(0.25f)
                )
                Spacer(Modifier.height(6.dp))
                Text(lbl, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        // Seek / Speed boost pill feedback
        val topFeedback = if (isSpeedBoosted) "2x >>" else seekFeedback
        topFeedback?.let { txt ->
            Text(
                text = txt,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(0.7f))
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }

        // Player Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(0.7f),
                            0.4f to Color.Transparent,
                            0.6f to Color.Transparent,
                            1f to Color.Black.copy(0.8f)
                        )
                    )
            ) {
                if (isLocked) {
                    IconButton(
                        onClick = { isLocked = false },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 24.dp)
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(0.65f))
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = strings.unlock, tint = Color.White)
                    }
                } else {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            viewModel.saveProgress(req, positionMs, durationMs)
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(
                                req.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            req.episode?.let { ep ->
                                Text(
                                    "S${ep.seasonNumber} E${ep.episodeNumber} • ${ep.title}",
                                    color = MonoColors.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { showSpeedDialog = true }) {
                            Icon(Icons.Rounded.Speed, contentDescription = strings.speed, tint = Color.White)
                        }
                        IconButton(onClick = { showSubtitleSheet = true }) {
                            Icon(
                                Icons.Rounded.ClosedCaption,
                                contentDescription = strings.subtitles,
                                tint = if (subStyle.enabled) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                        IconButton(onClick = { isLocked = true }) {
                            Icon(Icons.Rounded.Lock, contentDescription = strings.locked, tint = Color.White)
                        }
                    }

                    // Center transport controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                            modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(0.45f))
                        ) {
                            Icon(Icons.Rounded.FastRewind, null, tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier.size(68.dp).clip(CircleShape).background(Color.White)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        IconButton(
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))) },
                            modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(0.45f))
                        ) {
                            Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }

                    // Bottom scrub bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat(),
                            onValueChange = { exoPlayer.seekTo(it.toLong()) },
                            valueRange = 0f..sliderMax,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(0.3f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                            Text(
                                "${currentSpeed}x • ${activeSubtitleLabel ?: (if (subStyle.enabled) "Sub ON" else "Sub OFF")}",
                                color = MonoColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // Playback Speed Dialog
    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            containerColor = MonoColors.SurfaceElevated,
            title = { Text(strings.speed, color = Color.White) },
            text = {
                Column {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { sp ->
                        TextButton(
                            onClick = {
                                currentSpeed = sp
                                exoPlayer.setPlaybackSpeed(sp)
                                showSpeedDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${sp}x",
                                color = if (sp == currentSpeed) MaterialTheme.colorScheme.primary else Color.White,
                                fontWeight = if (sp == currentSpeed) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text(strings.close) }
            }
        )
    }

    // Live Pro Subtitle Customization Sheet
    if (showSubtitleSheet) {
        SubtitleStyleSheet(
            style = subStyle,
            overlay = settings.customOverlay,
            profiles = profiles,
            addonSubtitles = req.addonSubtitles,
            activeSubtitleLabel = activeSubtitleLabel,
            onUpdateStyle = { viewModel.updateSubtitleStyle(it) },
            onResetStyle = { viewModel.resetSubtitleStyle() },
            onUpdateOverlay = { viewModel.updateCustomOverlay(it) },
            onSaveProfile = { name -> viewModel.saveProfile(name, subStyle) },
            onDeleteProfile = { id -> viewModel.deleteProfile(id) },
            onApplyProfile = { p -> viewModel.updateSubtitleStyle { p.style } },
            onPickLocalSubtitle = { subtitleFilePicker.launch(arrayOf("*/*")) },
            onImportCustomFont = { fontFilePicker.launch(arrayOf("*/*")) },
            onSelectAddonSubtitle = { track ->
                scope.launch {
                    val cues = viewModel.loadRemoteSubtitle(track)
                    activeCues = cues
                    activeSubtitleLabel = track.label
                    Toast.makeText(context, "Loaded ${cues.size} cues", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showSubtitleSheet = false }
        )
    }
}

@Composable
private fun TorrentPreparingOverlay(
    req: PlaybackRequest,
    state: TorrentStreamState,
    isArabic: Boolean,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val statusText = when (state.status) {
        TorrentStreamStatus.IDLE, TorrentStreamStatus.CONNECTING ->
            if (isArabic) "جاري الاتصال بشبكة P2P..." else "Connecting to P2P swarm..."
        TorrentStreamStatus.FETCHING_METADATA ->
            if (isArabic) "جاري جلب بيانات التورنت من الأقران..." else "Fetching torrent metadata from peers..."
        TorrentStreamStatus.BUFFERING ->
            if (isArabic) "جاري تجهيز البث المبدئي..." else "Buffering initial pieces..."
        TorrentStreamStatus.STREAMING ->
            if (isArabic) "جاري تشغيل المشغل..." else "Starting player..."
        TorrentStreamStatus.ERROR ->
            state.errorMessage ?: if (isArabic) "تعذّر تشغيل مصدر التورنت" else "Failed to start torrent stream"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090A0D))
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f))
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.75f)
                .clip(RoundedCornerShape(24.dp))
                .background(MonoColors.SurfaceElevated)
                .padding(horizontal = 28.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.status != TorrentStreamStatus.ERROR) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
            }

            Text(
                text = req.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Text(
                text = state.fileName ?: req.stream.filename ?: req.stream.addonName,
                color = MonoColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Text(
                text = statusText,
                color = if (state.status == TorrentStreamStatus.ERROR) MonoColors.Error else MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            if (state.status == TorrentStreamStatus.BUFFERING) {
                LinearProgressIndicator(
                    progress = { state.bufferProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.15f)
                )
            } else if (state.status != TorrentStreamStatus.ERROR) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.15f)
                )
            }

            if (state.status != TorrentStreamStatus.ERROR) {
                val statsLine = buildString {
                    append(formatSpeed(state.downloadRateBytesPerSec))
                    append(" • ")
                    append(if (isArabic) "${state.numPeers} أقران (${state.numSeeds} بذور)" else "${state.numPeers} peers (${state.numSeeds} seeds)")
                    if (state.fileSizeBytes > 0L) {
                        append(" • ")
                        append(formatSize(state.fileSizeBytes))
                    }
                }
                Text(
                    text = statsLine,
                    color = MonoColors.TextMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.status == TorrentStreamStatus.ERROR) {
                    TextButton(onClick = onRetry) {
                        Text(if (isArabic) "إعادة المحاولة" else "Retry", color = MaterialTheme.colorScheme.primary)
                    }
                }
                TextButton(onClick = onBack) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = MonoColors.TextSecondary)
                }
            }
        }
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    val safe = bytesPerSec.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L -> String.format("%.1f MB/s", safe / (1024.0 * 1024.0))
        safe >= 1024L -> String.format("%.0f KB/s", safe / 1024.0)
        else -> "$safe B/s"
    }
}

private fun formatSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L * 1024L -> String.format("%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        safe >= 1024L * 1024L -> String.format("%.1f MB", safe / (1024.0 * 1024.0))
        else -> String.format("%.0f KB", safe / 1024.0)
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}
