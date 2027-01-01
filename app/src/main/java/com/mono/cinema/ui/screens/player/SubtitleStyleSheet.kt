package com.mono.cinema.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.mono.cinema.core.model.CustomTextOverlay
import com.mono.cinema.core.model.SubtitleAlignment
import com.mono.cinema.core.model.SubtitleFontFamily
import com.mono.cinema.core.model.SubtitleProfile
import com.mono.cinema.core.model.SubtitleStyle
import com.mono.cinema.core.model.SubtitleTrack
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.ui.components.ColorPickerDialog
import com.mono.cinema.ui.theme.MonoColors

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtitleStyleSheet(
    style: SubtitleStyle,
    overlay: CustomTextOverlay,
    profiles: List<SubtitleProfile>,
    addonSubtitles: List<SubtitleTrack>,
    activeSubtitleLabel: String?,
    onUpdateStyle: ((SubtitleStyle) -> SubtitleStyle) -> Unit,
    onResetStyle: () -> Unit,
    onUpdateOverlay: ((CustomTextOverlay) -> CustomTextOverlay) -> Unit,
    onSaveProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onApplyProfile: (SubtitleProfile) -> Unit,
    onPickLocalSubtitle: () -> Unit,
    onImportCustomFont: () -> Unit,
    onSelectAddonSubtitle: (SubtitleTrack) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalMonoStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var colorPickerTarget by remember { mutableStateOf<String?>(null) }
    var newProfileName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MonoColors.SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.subtitles, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Switch(
                    checked = style.enabled,
                    onCheckedChange = { enabled -> onUpdateStyle { it.copy(enabled = enabled) } }
                )
            }

            // Subtitle Source Actions
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickLocalSubtitle) { Text(strings.importSubtitleFile, fontSize = 11.sp) }
                OutlinedButton(onClick = onImportCustomFont) { Text(strings.importFont, fontSize = 11.sp) }
            }

            // Add-on Subtitles Picker
            if (addonSubtitles.isNotEmpty()) {
                Text("Add-on Subtitles", color = MonoColors.TextSecondary, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    addonSubtitles.take(12).forEach { track ->
                        FilterChip(
                            selected = activeSubtitleLabel == track.label,
                            onClick = { onSelectAddonSubtitle(track) },
                            label = { Text(track.label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            HorizontalDivider(color = MonoColors.GlassBorder)

            // Timing Sync (Delay)
            Text(
                text = "Sync Delay: ${style.delayMs} ms",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-500L, -100L, 0L, 100L, 500L).forEach { delta ->
                    OutlinedButton(onClick = {
                        onUpdateStyle { it.copy(delayMs = if (delta == 0L) 0L else it.delayMs + delta) }
                    }) {
                        Text(if (delta == 0L) "0" else if (delta > 0) "+$delta" else "$delta", fontSize = 11.sp)
                    }
                }
            }

            HorizontalDivider(color = MonoColors.GlassBorder)

            // Text Appearance
            ColorSwatchRow("Text Color", style.textColorArgb) { colorPickerTarget = "text" }

            LabeledSlider("Font Size (${style.fontSizeSp.toInt()}sp)", style.fontSizeSp, 12f..42f) { v ->
                onUpdateStyle { it.copy(fontSizeSp = v) }
            }
            LabeledSlider("Vertical Position (${style.verticalPositionPercent.toInt()}%)", style.verticalPositionPercent, 2f..45f) { v ->
                onUpdateStyle { it.copy(verticalPositionPercent = v) }
            }
            LabeledSlider("Line Spacing (${String.format("%.2f", style.lineSpacingMultiplier)}x)", style.lineSpacingMultiplier, 1.0f..2.0f) { v ->
                onUpdateStyle { it.copy(lineSpacingMultiplier = v) }
            }

            Text("Font Family", color = MonoColors.TextSecondary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SubtitleFontFamily.entries.forEach { family ->
                    FilterChip(
                        selected = style.fontFamily == family,
                        onClick = { onUpdateStyle { it.copy(fontFamily = family) } },
                        label = { Text(if (strings.isArabic) family.labelAr else family.labelEn, fontSize = 11.sp) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = style.isBold,
                    onClick = { onUpdateStyle { it.copy(isBold = !it.isBold) } },
                    label = { Text("Bold") }
                )
                FilterChip(
                    selected = style.forceRtl,
                    onClick = { onUpdateStyle { it.copy(forceRtl = !it.forceRtl) } },
                    label = { Text("RTL") }
                )
                SubtitleAlignment.entries.forEach { align ->
                    FilterChip(
                        selected = style.alignment == align,
                        onClick = { onUpdateStyle { it.copy(alignment = align) } },
                        label = { Text(align.name, fontSize = 10.sp) }
                    )
                }
            }

            // Shadow
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Shadow", color = Color.White, fontSize = 13.sp)
                Switch(style.shadowEnabled, { v -> onUpdateStyle { it.copy(shadowEnabled = v) } })
            }
            if (style.shadowEnabled) {
                ColorSwatchRow("Shadow Color", style.shadowColorArgb) { colorPickerTarget = "shadow" }
                LabeledSlider("Shadow Opacity", style.shadowOpacity, 0f..1f) { v ->
                    onUpdateStyle { it.copy(shadowOpacity = v) }
                }
            }

            // Outline / Stroke
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Outline / Stroke", color = Color.White, fontSize = 13.sp)
                Switch(style.outlineEnabled, { v -> onUpdateStyle { it.copy(outlineEnabled = v) } })
            }
            if (style.outlineEnabled) {
                ColorSwatchRow("Outline Color", style.outlineColorArgb) { colorPickerTarget = "outline" }
                LabeledSlider("Outline Width", style.outlineWidth, 0.5f..6f) { v ->
                    onUpdateStyle { it.copy(outlineWidth = v) }
                }
            }

            // Background box
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Background Box", color = Color.White, fontSize = 13.sp)
                Switch(style.backgroundEnabled, { v -> onUpdateStyle { it.copy(backgroundEnabled = v) } })
            }
            if (style.backgroundEnabled) {
                ColorSwatchRow("Background Color", style.backgroundColorArgb) { colorPickerTarget = "bg" }
                LabeledSlider("Background Opacity", style.backgroundOpacity, 0f..1f) { v ->
                    onUpdateStyle { it.copy(backgroundOpacity = v) }
                }
            }

            HorizontalDivider(color = MonoColors.GlassBorder)

            // Custom User Text Overlay
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(strings.customOverlay, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Switch(overlay.enabled, { v -> onUpdateOverlay { it.copy(enabled = v) } })
            }
            if (overlay.enabled) {
                OutlinedTextField(
                    value = overlay.text,
                    onValueChange = { txt -> onUpdateOverlay { it.copy(text = txt) } },
                    label = { Text("Overlay Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ColorSwatchRow("Overlay Color", overlay.textColorArgb) { colorPickerTarget = "overlay" }
                LabeledSlider("Overlay Size (${overlay.fontSizeSp.toInt()}sp)", overlay.fontSizeSp, 10f..32f) { v ->
                    onUpdateOverlay { it.copy(fontSizeSp = v) }
                }
                LabeledSlider("Duration (${overlay.durationSeconds}s, 0=Always)", overlay.durationSeconds.toFloat(), 0f..120f) { v ->
                    onUpdateOverlay { it.copy(durationSeconds = v.toInt()) }
                }
            }

            HorizontalDivider(color = MonoColors.GlassBorder)

            // Profiles
            Text("Subtitle Profiles", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    placeholder = { Text("Profile name", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onSaveProfile(newProfileName)
                        newProfileName = ""
                    },
                    enabled = newProfileName.isNotBlank()
                ) { Text(strings.save) }
            }
            profiles.forEach { profile ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MonoColors.Surface)
                        .clickable { onApplyProfile(profile) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(profile.name, color = Color.White, fontSize = 13.sp)
                    IconButton(onClick = { onDeleteProfile(profile.id) }) {
                        Icon(Icons.Rounded.Delete, null, tint = MonoColors.Error, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onResetStyle) { Text(strings.resetDefaults, color = MonoColors.Warning) }
                Button(onClick = onDismiss) { Text(strings.close) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    colorPickerTarget?.let { target ->
        val initial = when (target) {
            "text" -> style.textColorArgb
            "shadow" -> style.shadowColorArgb
            "outline" -> style.outlineColorArgb
            "bg" -> style.backgroundColorArgb
            else -> overlay.textColorArgb
        }
        ColorPickerDialog(
            title = target.replaceFirstChar { it.uppercase() } + " Color",
            initialColorArgb = initial,
            onDismiss = { colorPickerTarget = null },
            onColorSelected = { argb ->
                when (target) {
                    "text" -> onUpdateStyle { it.copy(textColorArgb = argb) }
                    "shadow" -> onUpdateStyle { it.copy(shadowColorArgb = argb) }
                    "outline" -> onUpdateStyle { it.copy(outlineColorArgb = argb) }
                    "bg" -> onUpdateStyle { it.copy(backgroundColorArgb = argb) }
                    "overlay" -> onUpdateOverlay { it.copy(textColorArgb = argb) }
                }
            }
        )
    }
}

@Composable
private fun ColorSwatchRow(label: String, colorArgb: Long, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp)
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(colorArgb.toInt()))
                .border(1.5.dp, Color.White.copy(0.6f), CircleShape)
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Text(label, color = MonoColors.TextSecondary, fontSize = 12.sp)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
