package com.mono.cinema.ui.screens.streams

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.mono.cinema.core.datastore.SettingsDataStore
import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.ExternalPlayerInfo
import com.mono.cinema.core.model.MediaDetail
import com.mono.cinema.core.model.StreamSource
import com.mono.cinema.core.model.SubtitleTrack
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.LibraryRepository
import com.mono.cinema.data.repository.StreamFetchResult
import com.mono.cinema.data.repository.StreamRepository
import com.mono.cinema.player.ExternalPlayerManager
import com.mono.cinema.player.PlaybackRequest
import com.mono.cinema.player.PlayerSessionHolder
import com.mono.cinema.ui.components.EmptyStateView
import com.mono.cinema.ui.components.LoadingView
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StreamsUiState(
    val isLoading: Boolean = true,
    val result: StreamFetchResult? = null,
    val selectedAddon: String? = null,
    val selectedQuality: String? = null,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val externalPlayers: List<ExternalPlayerInfo> = emptyList()
)

@HiltViewModel
class StreamsViewModel @Inject constructor(
    private val streamRepository: StreamRepository,
    private val libraryRepository: LibraryRepository,
    private val externalPlayerManager: ExternalPlayerManager,
    private val playerSessionHolder: PlayerSessionHolder,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(StreamsUiState())
    val uiState: StateFlow<StreamsUiState> = _uiState.asStateFlow()

    fun loadStreams(detail: MediaDetail, episode: Episode?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                externalPlayers = externalPlayerManager.discoverInstalledPlayers()
            )
            val queryId = episode?.id ?: detail.item.imdbId ?: detail.item.id
            val fetchRes = streamRepository.fetchStreams(detail.item.type, queryId)
            val subs = streamRepository.fetchSubtitles(detail.item.type, queryId)
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                result = fetchRes,
                subtitles = subs
            )
        }
    }

    fun selectAddonFilter(addonName: String?) {
        _uiState.value = _uiState.value.copy(selectedAddon = addonName)
    }

    fun selectQualityFilter(quality: String?) {
        _uiState.value = _uiState.value.copy(selectedQuality = quality)
    }

    suspend fun preparePlayback(
        detail: MediaDetail,
        episode: Episode?,
        nextEpisode: Episode?,
        stream: StreamSource
    ): PlaybackRequest {
        val saved = libraryRepository.getProgress(detail.item.id, episode?.id)
        val req = PlaybackRequest(
            mediaId = detail.item.id,
            mediaType = detail.item.type,
            title = detail.item.title,
            posterUrl = detail.item.posterUrl,
            backdropUrl = episode?.stillUrl ?: detail.item.backdropUrl,
            episode = episode,
            nextEpisode = nextEpisode,
            stream = stream,
            resumePositionMs = saved?.positionMs ?: 0L,
            addonSubtitles = _uiState.value.subtitles
        )
        playerSessionHolder.setRequest(req)
        return req
    }

    fun launchExternal(player: ExternalPlayerInfo, req: PlaybackRequest): Result<Unit> {
        val url = req.stream.url ?: return Result.failure(IllegalArgumentException("Stream has no direct HTTP URL"))
        val title = if (req.episode != null) {
            "${req.title} - S${req.episode.seasonNumber}E${req.episode.episodeNumber}"
        } else req.title
        return externalPlayerManager.launch(
            packageName = player.packageName,
            streamUrl = url,
            title = title,
            headers = req.stream.headers,
            resumePositionMs = req.resumePositionMs
        )
    }
}

@Composable
fun StreamsScreen(
    detail: MediaDetail,
    episode: Episode?,
    episodesList: List<Episode>,
    onBack: () -> Unit,
    onPlayInternal: () -> Unit,
    onOpenAddons: () -> Unit,
    viewModel: StreamsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalMonoStrings.current
    val context = LocalContext.current

    var pendingStream by remember { mutableStateOf<StreamSource?>(null) }
    val nextEpisode = remember(episode, episodesList) {
        if (episode == null) null
        else episodesList.firstOrNull {
            it.seasonNumber == episode.seasonNumber && it.episodeNumber == episode.episodeNumber + 1
        }
    }

    LaunchedEffect(detail.item.id, episode?.id) {
        viewModel.loadStreams(detail, episode)
    }

    val allStreams = state.result?.streams.orEmpty()
    val addonNames = remember(allStreams) { allStreams.map { it.addonName }.distinct() }
    val filteredStreams = remember(allStreams, state.selectedAddon, state.selectedQuality) {
        allStreams.filter { s ->
            (state.selectedAddon == null || s.addonName == state.selectedAddon) &&
                (state.selectedQuality == null || s.quality.equals(state.selectedQuality, true))
        }
    }
    val grouped = remember(filteredStreams) { filteredStreams.groupBy { it.addonName } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background)
    ) {
        // Atmospheric backdrop with subtle emerald/dark ambient fade (Reference Screenshot 4)
        AsyncImage(
            model = episode?.stillUrl ?: detail.item.backdropUrl ?: detail.item.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.28f to Color(0xFF1A2B22).copy(alpha = 0.85f),
                        0.55f to MonoColors.Background.copy(alpha = 0.96f),
                        1f to MonoColors.Background
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 38.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(0.55f))
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (episode != null) {
                        Text(
                            text = "S${episode.seasonNumber} E${episode.episodeNumber}",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = episode.title,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = detail.item.title,
                        color = MonoColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Filter Chips Row (Reference Screenshot 4)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    IconButton(
                        onClick = { viewModel.loadStreams(detail, episode) },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(0.14f))
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = strings.refresh, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                item {
                    FilterChip(
                        selected = state.selectedAddon == null && state.selectedQuality == null,
                        onClick = {
                            viewModel.selectAddonFilter(null)
                            viewModel.selectQualityFilter(null)
                        },
                        label = { Text(strings.all) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(0.12f),
                            labelColor = Color.White
                        )
                    )
                }
                items(addonNames) { name ->
                    FilterChip(
                        selected = state.selectedAddon == name,
                        onClick = {
                            viewModel.selectAddonFilter(if (state.selectedAddon == name) null else name)
                        },
                        label = { Text(name) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(0.12f),
                            labelColor = Color.White
                        )
                    )
                }
                items(listOf("4K", "1080p", "720p")) { q ->
                    FilterChip(
                        selected = state.selectedQuality == q,
                        onClick = {
                            viewModel.selectQualityFilter(if (state.selectedQuality == q) null else q)
                        },
                        label = { Text(q) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(0.12f),
                            labelColor = Color.White
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            when {
                state.isLoading -> LoadingView()
                filteredStreams.isEmpty() -> {
                    EmptyStateView(
                        title = strings.noStreams,
                        subtitle = buildString {
                            append(strings.noStreamsHint)
                            state.result?.errorMessages?.takeIf { it.isNotEmpty() }?.let { errs ->
                                append("\n\n")
                                append(errs.joinToString("\n"))
                            }
                        },
                        actionLabel = if (state.result?.queriedAddonCount == 0) strings.addonsTitle else strings.retry,
                        onAction = {
                            if (state.result?.queriedAddonCount == 0) onOpenAddons()
                            else viewModel.loadStreams(detail, episode)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        grouped.forEach { (addonName, streams) ->
                            item(key = "hdr_$addonName") {
                                Text(
                                    text = addonName,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }
                            items(streams, key = { it.id }) { stream ->
                                StreamCard(
                                    stream = stream,
                                    onClick = { pendingStream = stream }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Pre-playback Player Chooser Dialog (Internal vs External VLC/MX/etc.)
    pendingStream?.let { stream ->
        var playbackReq by remember(stream.id) { mutableStateOf<PlaybackRequest?>(null) }
        LaunchedEffect(stream.id) {
            playbackReq = viewModel.preparePlayback(detail, episode, nextEpisode, stream)
        }

        AlertDialog(
            onDismissRequest = { pendingStream = null },
            containerColor = MonoColors.SurfaceElevated,
            title = { Text(strings.choosePlayer, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stream.filename ?: stream.title,
                        color = MonoColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!stream.canPlayInternally) {
                        val infoText = if (strings.isArabic) "هذا المصدر يفتح عبر رابط خارجي." else "This stream opens via an external URL."
                        Text(infoText, color = MonoColors.Warning, fontSize = 12.sp)
                    } else if (stream.isTorrent) {
                        val p2pInfo = if (strings.isArabic) {
                            "بث P2P مدمج داخل Mono (libtorrent4j) — يدعم التقديم/الترجيع والترجمة والإيماءات دون تطبيق خارجي أو Debrid."
                        } else {
                            "Embedded P2P streaming via libtorrent4j — supports seeking, subtitles & gestures without Debrid or external apps."
                        }
                        Text(p2pInfo, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                    }

                    // Internal Player option (enabled for both Direct HTTP and P2P Magnet/InfoHash)
                    if (stream.canPlayInternally) {
                        val internalSubtitle = if (stream.isTorrent) {
                            "P2P Engine • Media3 ExoPlayer • Seeking • Subtitles"
                        } else {
                            "Media3 ExoPlayer • Gestures • Pro Subtitles"
                        }
                        PlayerOptionRow(
                            title = strings.internalPlayer,
                            subtitle = internalSubtitle,
                            icon = { Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                pendingStream = null
                                onPlayInternal()
                            }
                        )
                    }

                    // External Players discovered on device (direct HTTP streams)
                    if (stream.isPlayableDirect && state.externalPlayers.isNotEmpty()) {
                        Text(strings.externalPlayers, color = MonoColors.TextMuted, fontSize = 12.sp)
                        state.externalPlayers.forEach { ext ->
                            PlayerOptionRow(
                                title = ext.appName,
                                subtitle = if (ext.supportsHeaders) "Supports HTTP Headers" else ext.packageName,
                                icon = { Icon(Icons.Rounded.OpenInNew, null, tint = Color.White) },
                                onClick = {
                                    val req = playbackReq ?: return@PlayerOptionRow
                                    val res = viewModel.launchExternal(ext, req)
                                    if (res.isFailure) {
                                        Toast.makeText(
                                            context,
                                            res.exceptionOrNull()?.message ?: "Failed to open ${ext.appName}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        pendingStream = null
                                    }
                                }
                            )
                        }
                    } else if (stream.isPlayableDirect) {
                        Text(strings.noExternalPlayers, color = MonoColors.TextMuted, fontSize = 12.sp)
                    }

                    // Secondary external URL or magnet option for torrent / external streams
                    if (!stream.isPlayableDirect) {
                        val extTarget = stream.externalUrl ?: stream.infoHash?.let { "magnet:?xt=urn:btih:$it" }
                            ?: stream.url?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
                        if (!extTarget.isNullOrBlank()) {
                            PlayerOptionRow(
                                title = if (strings.isArabic) "فتح في تطبيق خارجي" else "Open externally",
                                subtitle = extTarget.take(48),
                                icon = { Icon(Icons.Rounded.OpenInNew, null, tint = Color.White) },
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(extTarget)))
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "Cannot open link", Toast.LENGTH_SHORT).show()
                                    }
                                    pendingStream = null
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingStream = null }) {
                    Text(strings.cancel, color = MonoColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StreamCard(
    stream: StreamSource,
    onClick: () -> Unit
) {
    val strings = LocalMonoStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Add-on circular emblem
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(MonoColors.SurfaceElevated)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!stream.addonLogo.isNullOrBlank()) {
                AsyncImage(
                    model = stream.addonLogo,
                    contentDescription = stream.addonName,
                    modifier = Modifier.size(28.dp).clip(CircleShape)
                )
            } else {
                Text(
                    text = stream.addonName.take(2).uppercase(),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stream.addonName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    stream.hdrTag?.let { hdr ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MonoColors.ImdbGold.copy(0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(hdr, color = MonoColors.ImdbGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    stream.quality?.let { q ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(q, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (stream.description.isNotBlank()) {
                Text(
                    text = stream.description,
                    color = MonoColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stream.sizeText?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SdStorage, null, tint = MonoColors.TextMuted, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(it, color = MonoColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                stream.seeders?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Group, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("$it", color = MonoColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                if (stream.isTorrent) {
                    Text(
                        text = if (strings.isArabic) "P2P مدمج" else "P2P Built-in",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (!stream.isPlayableDirect) {
                    Text(
                        text = "External",
                        color = MonoColors.Warning,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (stream.languageTags.isNotEmpty()) {
                Text(
                    text = stream.languageTags.joinToString(" / "),
                    color = MonoColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PlayerOptionRow(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(0.08f))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        icon()
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = MonoColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
