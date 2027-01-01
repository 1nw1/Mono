package com.mono.cinema.ui.screens.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.CatalogRepository
import com.mono.cinema.ui.components.EmptyStateView
import com.mono.cinema.ui.components.LoadingView
import com.mono.cinema.ui.components.PosterCard
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiscoverUiState(
    val query: String = "",
    val selectedType: MediaType? = null,
    val isLoading: Boolean = false,
    val items: List<MediaItem> = emptyList(),
    val error: String? = null
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    init {
        loadCategory(null)
    }

    fun updateQuery(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
    }

    fun selectType(type: MediaType?) {
        _uiState.value = _uiState.value.copy(selectedType = type)
        if (_uiState.value.query.isBlank()) {
            loadCategory(type)
        } else {
            executeSearch()
        }
    }

    fun executeSearch() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) {
            loadCategory(_uiState.value.selectedType)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            catalogRepository.search(q, _uiState.value.selectedType)
                .onSuccess { list ->
                    _uiState.value = _uiState.value.copy(isLoading = false, items = list)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = err.message)
                }
        }
    }

    private fun loadCategory(type: MediaType?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val target = type ?: MediaType.MOVIE
            catalogRepository.getTrending(target)
                .onSuccess { list ->
                    _uiState.value = _uiState.value.copy(isLoading = false, items = list)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = err.message)
                }
        }
    }
}

@Composable
fun DiscoverScreen(
    onOpenDetail: (MediaItem) -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalMonoStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background)
            .padding(top = 42.dp)
    ) {
        Text(
            text = strings.navDiscover,
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = state.query,
            onValueChange = { viewModel.updateQuery(it) },
            placeholder = { Text(strings.searchHint, color = MonoColors.TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MonoColors.TextSecondary) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = {
                        viewModel.updateQuery("")
                        viewModel.executeSearch()
                    }) {
                        Icon(Icons.Rounded.Clear, contentDescription = null, tint = MonoColors.TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.executeSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MonoColors.SurfaceElevated,
                unfocusedContainerColor = MonoColors.SurfaceElevated,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MonoColors.GlassBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                null to strings.all,
                MediaType.MOVIE to strings.movies,
                MediaType.SERIES to strings.series,
                MediaType.ANIME to strings.anime
            )
            filters.forEach { (type, label) ->
                FilterChip(
                    selected = state.selectedType == type,
                    onClick = { viewModel.selectType(type) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                        containerColor = MonoColors.SurfaceElevated,
                        labelColor = MonoColors.TextSecondary
                    )
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            state.isLoading -> LoadingView()
            state.items.isEmpty() -> EmptyStateView(
                title = strings.noResults,
                subtitle = state.error,
                actionLabel = strings.retry,
                onAction = { viewModel.executeSearch() }
            )
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(state.items, key = { "${it.type}_${it.id}" }) { item ->
                        PosterCard(
                            item = item,
                            onClick = { onOpenDetail(item) },
                            widthDp = 120
                        )
                    }
                }
            }
        }
    }
}
