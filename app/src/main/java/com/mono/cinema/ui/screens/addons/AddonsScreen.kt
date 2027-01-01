package com.mono.cinema.ui.screens.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.mono.cinema.core.model.InstalledAddon
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.AddonRepository
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AddonsViewModel @Inject constructor(
    private val addonRepository: AddonRepository
) : ViewModel() {

    val addons: StateFlow<List<InstalledAddon>> = addonRepository.addonsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<Pair<String, Boolean>?>(null)
    val statusMessage: StateFlow<Pair<String, Boolean>?> = _statusMessage.asStateFlow()

    fun install(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            addonRepository.installAddon(url)
                .onSuccess { addon ->
                    _statusMessage.value = ("Installed ${addon.name} v${addon.version}" to false)
                }
                .onFailure { err ->
                    _statusMessage.value = ((err.message ?: "Failed to install add-on") to true)
                }
            _isBusy.value = false
        }
    }

    fun update(id: String) {
        viewModelScope.launch {
            _isBusy.value = true
            addonRepository.updateAddon(id)
                .onSuccess { _statusMessage.value = ("Updated ${it.name} v${it.version}" to false) }
                .onFailure { _statusMessage.value = ((it.message ?: "Update failed") to true) }
            _isBusy.value = false
        }
    }

    fun toggleEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { addonRepository.setEnabled(id, enabled) }
    }

    fun move(id: String, up: Boolean) {
        viewModelScope.launch { addonRepository.movePriority(id, up) }
    }

    fun delete(id: String) {
        viewModelScope.launch { addonRepository.deleteAddon(id) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddonsScreen(
    viewModel: AddonsViewModel = hiltViewModel()
) {
    val strings = LocalMonoStrings.current
    val addons by viewModel.addons.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val status by viewModel.statusMessage.collectAsStateWithLifecycle()
    var manifestInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background)
            .padding(top = 42.dp)
    ) {
        Text(
            text = strings.addonsTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(12.dp))

        // Install by Manifest URL card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MonoColors.SurfaceElevated)
                .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(strings.installAddon, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            OutlinedTextField(
                value = manifestInput,
                onValueChange = { manifestInput = it },
                placeholder = { Text(strings.manifestUrlHint, color = MonoColors.TextMuted, fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MonoColors.GlassBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                status?.let { (msg, isError) ->
                    Text(
                        text = msg,
                        color = if (isError) MonoColors.Error else MonoColors.Success,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                } ?: Spacer(Modifier.weight(1f))

                Button(
                    onClick = {
                        viewModel.install(manifestInput)
                        manifestInput = ""
                    },
                    enabled = !isBusy && manifestInput.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    )
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.install, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(addons, key = { _, item -> item.id }) { idx, addon ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MonoColors.SurfaceElevated)
                        .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MonoColors.Surface),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!addon.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = addon.logoUrl,
                                    contentDescription = addon.name,
                                    modifier = Modifier.size(32.dp).clip(CircleShape)
                                )
                            } else {
                                Text(
                                    addon.name.take(2).uppercase(),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(addon.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("v${addon.version} • #${idx + 1}", color = MonoColors.TextMuted, fontSize = 11.sp)
                        }

                        Switch(
                            checked = addon.isEnabled,
                            onCheckedChange = { viewModel.toggleEnabled(addon.id, it) }
                        )
                    }

                    if (addon.description.isNotBlank()) {
                        Text(
                            addon.description,
                            color = MonoColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (addon.supportsCatalog) CapabilityChip("Catalog")
                        if (addon.supportsMeta) CapabilityChip("Meta")
                        if (addon.supportsSearch) CapabilityChip("Search")
                        if (addon.supportsStream) CapabilityChip("Stream")
                        if (addon.supportsSubtitles) CapabilityChip("Subtitles")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.move(addon.id, up = true) }, enabled = idx > 0) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = strings.moveUp, tint = if (idx > 0) Color.White else MonoColors.TextMuted)
                        }
                        IconButton(onClick = { viewModel.move(addon.id, up = false) }, enabled = idx < addons.lastIndex) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = strings.moveDown, tint = if (idx < addons.lastIndex) Color.White else MonoColors.TextMuted)
                        }
                        IconButton(onClick = { viewModel.update(addon.id) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = strings.update, tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { viewModel.delete(addon.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MonoColors.Error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityChip(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primary.copy(0.2f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
