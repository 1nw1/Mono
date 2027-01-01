package com.mono.cinema.ui.screens.home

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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.WatchProgress
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.AddonRepository
import com.mono.cinema.data.repository.CatalogRepository
import com.mono.cinema.data.repository.LibraryRepository
import com.mono.cinema.ui.components.CinematicGradientOverlay
import com.mono.cinema.ui.components.EmptyStateView
import com.mono.cinema.ui.components.LoadingView
import com.mono.cinema.ui.components.MediaCarouselSection
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val movies: List<MediaItem> = emptyList(),
    val series: List<MediaItem> = emptyList(),
    val anime: List<MediaItem> = emptyList()
) {
    val heroItems: List<MediaItem>
        get() = (movies.take(3) + series.take(2) + anime.take(2)).filter {
            !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank()
        }.take(6)
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val addonRepository: AddonRepository,
    private val catalogRepository: CatalogRepository,
    libraryRepository: LibraryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val continueWatching: StateFlow<List<WatchProgress>> = libraryRepository.continueWatchingFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadHome()
    }

    fun loadHome() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            addonRepository.ensureDefaultCatalogAddon()

            val moviesDef = async { catalogRepository.getTrending(MediaType.MOVIE) }
            val seriesDef = async { catalogRepository.getTrending(MediaType.SERIES) }
            val animeDef = async { catalogRepository.getTrending(MediaType.ANIME) }

            val moviesRes = moviesDef.await()
            val seriesRes = seriesDef.await()
            val animeRes = animeDef.await()

            val movies = moviesRes.getOrDefault(emptyList())
            val series = seriesRes.getOrDefault(emptyList())
            val anime = animeRes.getOrDefault(emptyList())

            val err = if (movies.isEmpty() && series.isEmpty() && anime.isEmpty()) {
                moviesRes.exceptionOrNull()?.message ?: seriesRes.exceptionOrNull()?.message
            } else null

            _uiState.value = HomeUiState(
                isLoading = false,
                error = err,
                movies = movies,
                series = series,
                anime = anime
            )
        }
    }
}

@Composable
fun HomeScreen(
    onOpenDetail: (MediaItem) -> Unit,
    onOpenContinue: (WatchProgress) -> Unit,
    onOpenAddons: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val continueList by viewModel.continueWatching.collectAsStateWithLifecycle()
    val strings = LocalMonoStrings.current

    if (state.isLoading) {
        LoadingView()
        return
    }

    if (state.heroItems.isEmpty() && state.movies.isEmpty() && state.series.isEmpty()) {
        EmptyStateView(
            title = if (strings.isArabic) "تعذر تحميل المحتوى" else "Could not load catalog",
            subtitle = state.error ?: if (strings.isArabic) {
                "تأكد من الاتصال بالإنترنت أو فعّل إضافة كتالوج من صفحة الإضافات."
            } else {
                "Check your internet connection or enable a catalog add-on."
            },
            actionLabel = strings.retry,
            onAction = { viewModel.loadHome() },
            modifier = Modifier.fillMaxSize().background(MonoColors.Background)
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        // Rotating Cinematic Hero Banner
        if (state.heroItems.isNotEmpty()) {
            item {
                HeroBannerPager(
                    items = state.heroItems,
                    onWatchClick = onOpenDetail,
                    onAddonsClick = onOpenAddons
                )
            }
        }

        // Continue Watching Carousel
        if (continueList.isNotEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = strings.continueWatching,
                    style = MaterialTheme.typography.titleLarge,
                    color = MonoColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(continueList, key = { "${it.mediaId}_${it.episodeId.orEmpty()}" }) { progress ->
                        ContinueWatchingCard(
                            progress = progress,
                            onClick = { onOpenContinue(progress) }
                        )
                    }
                }
            }
        }

        // Trending Movies
        item {
            Spacer(Modifier.height(20.dp))
            MediaCarouselSection(
                title = strings.trendingMovies,
                items = state.movies,
                onItemClick = onOpenDetail
            )
        }

        // Trending Series
        item {
            Spacer(Modifier.height(20.dp))
            MediaCarouselSection(
                title = strings.trendingSeries,
                items = state.series,
                onItemClick = onOpenDetail
            )
        }

        // Trending Anime
        item {
            Spacer(Modifier.height(20.dp))
            MediaCarouselSection(
                title = strings.trendingAnime,
                items = state.anime,
                onItemClick = onOpenDetail
            )
        }
    }
}

@Composable
private fun HeroBannerPager(
    items: List<MediaItem>,
    onWatchClick: (MediaItem) -> Unit,
    onAddonsClick: () -> Unit
) {
    val strings = LocalMonoStrings.current
    val pagerState = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(6500L)
            val next = (pagerState.currentPage + 1) % items.size
            pagerState.animateScrollToPage(next)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(500.dp)
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val item = items[page]
            Box(modifier = Modifier.fillMaxSize()) {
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
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!item.logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.logoUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(72.dp)
                                .fillMaxWidth(0.75f)
                        )
                    } else {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.genres.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = item.genres.take(3).joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MonoColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { onWatchClick(item) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = strings.watchNow,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        }

                        IconButton(
                            onClick = onAddonsClick,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MonoColors.GlassCard)
                                .border(1.dp, MonoColors.GlassBorder, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = strings.addonsTitle,
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Top Brand Mark
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 20.dp, vertical = 42.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "MONO",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
                letterSpacing = 3.sp
            )
        }

        // Pager indicator dots
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(items.size) { idx ->
                val active = pagerState.currentPage == idx
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width(if (active) 20.dp else 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) Color.White else Color.White.copy(0.35f))
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    progress: WatchProgress,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(MonoColors.SurfaceElevated)
                .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(14.dp))
        ) {
            AsyncImage(
                model = progress.backdropUrl ?: progress.posterUrl,
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.75f))))
            )
            if (progress.seasonNumber != null && progress.episodeNumber != null) {
                Text(
                    text = "S${progress.seasonNumber} E${progress.episodeNumber}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(0.25f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = progress.title,
            style = MaterialTheme.typography.labelLarge,
            color = MonoColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!progress.episodeTitle.isNullOrBlank()) {
            Text(
                text = progress.episodeTitle,
                style = MaterialTheme.typography.labelSmall,
                color = MonoColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
