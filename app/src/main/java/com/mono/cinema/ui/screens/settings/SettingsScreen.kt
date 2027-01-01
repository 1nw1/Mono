package com.mono.cinema.ui.screens.settings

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mono.cinema.core.datastore.SettingsDataStore
import com.mono.cinema.core.model.AccentTheme
import com.mono.cinema.core.model.AppLanguage
import com.mono.cinema.core.model.AppSettings
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {
    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsDataStore.updateSettings(transform) }
    }
}

@Composable
fun SettingsScreen(
    onOpenAddons: () -> Unit,
    onOpenDataTransfer: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val strings = LocalMonoStrings.current
    var apiKeyDraft by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background)
            .padding(top = 42.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
        }

        // Language & Theme
        item {
            SettingsCard(title = strings.language) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = settings.language == AppLanguage.ARABIC,
                        onClick = { viewModel.update { it.copy(language = AppLanguage.ARABIC) } },
                        label = { Text("العربية (RTL)") }
                    )
                    FilterChip(
                        selected = settings.language == AppLanguage.ENGLISH,
                        onClick = { viewModel.update { it.copy(language = AppLanguage.ENGLISH) } },
                        label = { Text("English (LTR)") }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(strings.themeAccent, color = MonoColors.TextSecondary, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(AccentTheme.entries) { theme ->
                        val selected = settings.accentTheme == theme
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(theme.primaryArgb.toInt()))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { viewModel.update { it.copy(accentTheme = theme) } }
                        )
                    }
                }
            }
        }

        // TMDB API Key
        item {
            SettingsCard(title = strings.tmdbApiKey) {
                Text(
                    text = if (strings.isArabic)
                        "أضف مفتاح TMDB v3 لجلب أوصاف عربية غنية، الممثلين، المواسم، والأعمال المشابهة."
                    else
                        "Add a TMDB v3 API key for rich descriptions, cast, seasons, and similar titles.",
                    color = MonoColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = {
                        apiKeyDraft = it
                        viewModel.update { s -> s.copy(tmdbApiKey = it.trim()) }
                    },
                    placeholder = { Text("TMDB API Key", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Player & Playback Settings
        item {
            SettingsCard(title = strings.playerSettings) {
                ToggleRow(
                    title = strings.autoPlayNext,
                    checked = settings.autoPlayNextEpisode,
                    onChange = { v -> viewModel.update { it.copy(autoPlayNextEpisode = v) } }
                )
                Text("${strings.preferredQuality}: ${settings.preferredQuality}", color = MonoColors.TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("4K", "1080p", "720p").forEach { q ->
                        FilterChip(
                            selected = settings.preferredQuality == q,
                            onClick = { viewModel.update { it.copy(preferredQuality = q) } },
                            label = { Text(q) }
                        )
                    }
                }
                Text("${strings.defaultSpeed}: ${settings.defaultPlaybackSpeed}x", color = MonoColors.TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                        FilterChip(
                            selected = settings.defaultPlaybackSpeed == sp,
                            onClick = { viewModel.update { it.copy(defaultPlaybackSpeed = sp) } },
                            label = { Text("${sp}x") }
                        )
                    }
                }
            }
        }

        // Touch Gesture Toggles
        item {
            SettingsCard(title = strings.gestureSettings) {
                ToggleRow(
                    title = if (strings.isArabic) "السحب يساراً للسطوع" else "Left swipe for brightness",
                    checked = settings.gestures.brightnessGestureEnabled,
                    onChange = { v -> viewModel.update { it.copy(gestures = it.gestures.copy(brightnessGestureEnabled = v)) } }
                )
                ToggleRow(
                    title = if (strings.isArabic) "السحب يميناً للصوت" else "Right swipe for volume",
                    checked = settings.gestures.volumeGestureEnabled,
                    onChange = { v -> viewModel.update { it.copy(gestures = it.gestures.copy(volumeGestureEnabled = v)) } }
                )
                ToggleRow(
                    title = if (strings.isArabic) "النقر لإظهار/إخفاء التحكم" else "Single tap toggle controls",
                    checked = settings.gestures.singleTapToggleEnabled,
                    onChange = { v -> viewModel.update { it.copy(gestures = it.gestures.copy(singleTapToggleEnabled = v)) } }
                )
                ToggleRow(
                    title = if (strings.isArabic) "النقر المزدوج للتقديم/التأخير" else "Double tap to seek",
                    checked = settings.gestures.doubleTapSeekEnabled,
                    onChange = { v -> viewModel.update { it.copy(gestures = it.gestures.copy(doubleTapSeekEnabled = v)) } }
                )
                ToggleRow(
                    title = if (strings.isArabic) "الضغط المطول لتسريع 2x" else "Long press 2x speed",
                    checked = settings.gestures.longPressFastForwardEnabled,
                    onChange = { v -> viewModel.update { it.copy(gestures = it.gestures.copy(longPressFastForwardEnabled = v)) } }
                )
            }
        }

        // Quick Links: Add-ons & Data Transfer
        item {
            SettingsLinkRow(
                icon = { Icon(Icons.Rounded.Extension, null, tint = MaterialTheme.colorScheme.primary) },
                title = strings.addonsTitle,
                onClick = onOpenAddons
            )
            Spacer(Modifier.height(10.dp))
            SettingsLinkRow(
                icon = { Icon(Icons.Rounded.ImportExport, null, tint = MaterialTheme.colorScheme.primary) },
                title = strings.dataTransferTitle,
                onClick = onOpenDataTransfer
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MonoColors.SurfaceElevated)
            .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        content()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsLinkRow(
    icon: @Composable () -> Unit,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MonoColors.SurfaceElevated)
            .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        icon()
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, null, tint = MonoColors.TextMuted, modifier = Modifier.size(16.dp))
    }
}
