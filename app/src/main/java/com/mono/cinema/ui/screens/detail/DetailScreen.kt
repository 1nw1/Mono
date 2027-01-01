package com.mono.cinema.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.FavoriteEntry
import com.mono.cinema.core.model.MediaDetail
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.Season
import com.mono.cinema.core.model.WatchProgress
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.CatalogRepository
import com.mono.cinema.data.repository.LibraryRepository
import com.mono.cinema.ui.components.CinematicGradientOverlay
import com.mono.cinema.ui.components.EmptyStateView
import com.mono.cinema.ui.components.LoadingView
import com.mono.cinema.ui.components.MediaCarouselSection
import com.mono.cinema.ui.components.RatingBadgesRow
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailUiState(
    val isLoading: Boolean = true,
    val detail: MediaDetail? = null,
    val selectedSeasonNumber: Int = 1,
    val episodes: List<Episode> = emptyList(),
    val error: String? = null
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _favoriteEntry = MutableStateFlow<FavoriteEntry?>(null)
    val favoriteEntry: StateFlow<FavoriteEntry?> = _favoriteEntry.asStateFlow()

    private val _progressList = MutableStateFlow<List<WatchProgress>>(emptyList())
    val progressList: StateFlow<List<WatchProgress>> = _progressList.asStateFlow()

    fun load(mediaId: String, type: MediaType) {
        viewModelScope.launch {
            _uiState.value = DetailUiState(isLoading = true)
            launch {
                libraryRepository.observeFavoriteEntry(mediaId).collect { _favoriteEntry.value = it }
            }
            launch {
                libraryRepository.observeMediaProgress(mediaId).collect { _progressList.value = it }
            }
            catalogRepository.getDetail(mediaId, type)
                .onSuccess { detail ->
                    val defaultSeason = detail.seasons.firstOrNull { it.seasonNumber >= 1 }
                        ?: detail.seasons.firstOrNull()
                    _uiState.value = DetailUiState(
                        isLoading = false,
                        detail = detail,
                        selectedSeasonNumber = defaultSeason?.seasonNumber ?: 1,
                        episodes = defaultSeason?.episodes.orEmpty()
                    )
                }
                .onFailure { err ->
                    _uiState.value = DetailUiState(isLoading = false, error = err.message)
                }
        }
    }

    fun selectSeason(season: Season) {
        val detail = _uiState.value.detail ?: return
        _uiState.value = _uiState.value.copy(selectedSeasonNumber = season.seasonNumber, episodes = season.episodes)
        if (season.episodes.isEmpty()) {
            viewModelScope.launch {
                val loaded = catalogRepository.getSeasonEpisodes(detail, season.seasonNumber)
                _uiState.value = _uiState.value.copy(episodes = loaded)
            }
        }
    }

    fun toggleFavorite(isWatchlist: Boolean) {
        val item = _uiState.value.detail?.item ?: return
        val current = _favoriteEntry.value
        val alreadySavedSame = current != null && current.isWatchlist == isWatchlist
        viewModelScope.launch {
            libraryRepository.toggleFavorite(item, isWatchlist, alreadySavedSame)
        }
    }
}

@Composable
fun DetailScreen(
    mediaId: String,
    mediaType: MediaType,
    onBack: () -> Unit,
    onOpenStreams: (MediaDetail, Episode?, List<Episode>) -> Unit,
    onOpenSimilar: (MediaItem) -> Unit,
    viewModel: DetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favorite by viewModel.favoriteEntry.collectAsStateWithLifecycle()
    val progressList by viewModel.progressList.collectAsStateWithLifecycle()
    val strings = LocalMonoStrings.current
    var showMoreMenu by remember { mutableStateOf(false) }

    LaunchedEffect(mediaId, mediaType) {
        viewModel.load(mediaId, mediaType)
    }

    if (state.isLoading) {
        LoadingView(modifier = Modifier.background(MonoColors.Background))
        return
    }

    val detail = state.detail
    if (detail == null) {
        EmptyStateView(
            title = if (strings.isArabic) "تعذر تحميل التفاصيل" else "Failed to load details",
            subtitle = state.error,
            actionLabel = strings.retry,
            onAction = { viewModel.load(mediaId, mediaType) },
            modifier = Modifier.fillMaxSize().background(MonoColors.Background)
        )
        return
    }

    val item = detail.item
    val lastProgress = progressList.firstOrNull()
    val primaryEpisode = if (detail.seasons.isNotEmpty()) {
        state.episodes.firstOrNull { it.episodeNumber == lastProgress?.episodeNumber && it.seasonNumber == lastProgress?.seasonNumber }
            ?: state.episodes.firstOrNull()
    } else null

    val isBookmarked = favorite?.isWatchlist == true
    val isFavorited = favorite != null && !favorite!!.isWatchlist

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // 1. Full-bleed atmospheric Hero (Reference Screenshot 1)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(520.dp)
                ) {
                    AsyncImage(
                        model = item.backdropUrl ?: item.posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    CinematicGradientOverlay(modifier = Modifier.fillMaxSize())

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (!item.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.logoUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(74.dp)
                                    .fillMaxWidth(0.75f)
                            )
                        } else {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }

                        if (item.genres.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = item.genres.joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MonoColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        // Crisp white pill CTA + circular more button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box {
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(1.dp, MonoColors.GlassBorder, CircleShape)
                                ) {
                                    Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    modifier = Modifier.background(MonoColors.SurfaceElevated)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isFavorited) strings.removeFromFavorites else strings.addToFavorites,
                                                color = Color.White
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (isFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = null,
                                                tint = if (isFavorited) MonoColors.Error else Color.White
                                            )
                                        },
                                        onClick = {
                                            viewModel.toggleFavorite(isWatchlist = false)
                                            showMoreMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isBookmarked) strings.removeFromWatchlist else strings.addToWatchlist,
                                                color = Color.White
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                contentDescription = null,
                                                tint = Color.White
                                            )
                                        },
                                        onClick = {
                                            viewModel.toggleFavorite(isWatchlist = true)
                                            showMoreMenu = false
                                        }
                                    )
                                }
                            }

                            Button(
                                onClick = { onOpenStreams(detail, primaryEpisode, state.episodes) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                )
                            ) {
                                val ctaLabel = if (primaryEpisode != null) {
                                    val prefix = if (lastProgress != null) strings.resumeWatching else strings.watchNow
                                    "$prefix S${primaryEpisode.seasonNumber} E${primaryEpisode.episodeNumber}"
                                } else {
                                    if (lastProgress != null) strings.resumeWatching else strings.watchNow
                                }
                                Text(ctaLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            }
                        }
                    }
                }
            }

            // 2. Meta badges + ratings + writer + synopsis
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!item.year.isNullOrBlank()) {
                            Text(item.year, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        detail.runtimeMinutes?.let { rt ->
                            Text("$rt ${strings.minutesShort}", color = MonoColors.TextSecondary, fontSize = 14.sp)
                        }
                        detail.contentRating?.let { rating ->
                            Box(
                                modifier = Modifier
                                    .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(rating, color = MonoColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }

                    RatingBadgesRow(ratings = detail.ratings)

                    if (detail.writers.isNotEmpty()) {
                        Text(
                            text = "${strings.writer}: ${detail.writers.take(4).joinToString(", ")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MonoColors.TextSecondary
                        )
                    }
                    if (detail.directors.isNotEmpty()) {
                        Text(
                            text = "${strings.director}: ${detail.directors.take(3).joinToString(", ")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MonoColors.TextSecondary
                        )
                    }
                    if (item.overview.isNotBlank()) {
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MonoColors.TextPrimary.copy(alpha = 0.92f)
                        )
                    }
                }
            }

            // 3. Seasons & Episodes (Reference Screenshot 2)
            if (detail.seasons.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = strings.seasons,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(detail.seasons, key = { it.seasonNumber }) { season ->
                            val isSelected = season.seasonNumber == state.selectedSeasonNumber
                            Column(
                                modifier = Modifier
                                    .width(106.dp)
                                    .clickable { viewModel.selectSeason(season) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MonoColors.SurfaceElevated)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MonoColors.GlassBorder,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                ) {
                                    AsyncImage(
                                        model = season.posterUrl ?: item.posterUrl,
                                        contentDescription = season.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = season.name,
                                    color = if (isSelected) Color.White else MonoColors.TextSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (state.episodes.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(16.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.episodes, key = { it.id }) { ep ->
                                val epProgress = progressList.firstOrNull { it.episodeId == ep.id }
                                EpisodeWideCard(
                                    episode = ep,
                                    fallbackBackdrop = item.backdropUrl ?: item.posterUrl,
                                    isWatched = epProgress?.isCompleted == true,
                                    onClick = { onOpenStreams(detail, ep, state.episodes) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. Cast carousel
            if (detail.cast.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = strings.cast,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(detail.cast, key = { "${it.name}_${it.character}" }) { member ->
                            Column(
                                modifier = Modifier.width(86.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AsyncImage(
                                    model = member.profileUrl,
                                    contentDescription = member.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(MonoColors.SurfaceElevated)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = member.name,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // 5. Key-value details table (Reference Screenshots 2 & 3)
            item {
                Spacer(Modifier.height(24.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = strings.details,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    detail.status?.let { DetailInfoRow(strings.status, it) }
                    detail.releaseDate?.let { DetailInfoRow(strings.releaseInfo, it) }
                    detail.runtimeMinutes?.let { DetailInfoRow(strings.runtime, "$it ${strings.minutesShort}") }
                    detail.contentRating?.let { DetailInfoRow(strings.ageRating, it) }
                    detail.country?.let { DetailInfoRow(strings.country, it) }
                    detail.originalLanguage?.let { DetailInfoRow(strings.originalLanguage, it) }
                }
            }

            // 6. Similar titles carousel (Reference Screenshot 3)
            if (detail.similar.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(24.dp))
                    MediaCarouselSection(
                        title = strings.similar,
                        items = detail.similar,
                        onItemClick = onOpenSimilar
                    )
                }
            }
        }

        // Sticky transparent top bar with back & bookmark
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 38.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
            }
            IconButton(
                onClick = { viewModel.toggleFavorite(isWatchlist = true) },
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
            ) {
                Icon(
                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = null,
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun EpisodeWideCard(
    episode: Episode,
    fallbackBackdrop: String?,
    isWatched: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalMonoStrings.current
    Box(
        modifier = Modifier
            .width(292.dp)
            .height(168.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MonoColors.SurfaceElevated)
            .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = episode.stillUrl ?: fallbackBackdrop,
            contentDescription = episode.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(0.45f),
                        1f to Color.Black.copy(0.92f)
                    )
                )
        )

        if (isWatched) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(22.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(0.65f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "S${episode.seasonNumber} E${episode.episodeNumber}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = episode.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    color = MonoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                episode.runtimeMinutes?.let {
                    Text("$it ${strings.minutesShort}", color = MonoColors.TextMuted, fontSize = 11.sp)
                }
                episode.rating?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = MonoColors.ImdbGold, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(String.format("%.1f", it), color = MonoColors.ImdbGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                episode.airDate?.let {
                    Text(it, color = MonoColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = MonoColors.TextSecondary, fontSize = 14.sp)
            Text(value, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        HorizontalDivider(color = MonoColors.GlassBorder)
    }
}
