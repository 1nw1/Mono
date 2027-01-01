package com.mono.cinema.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.ui.theme.MonoColors

val presetPaletteColors = listOf(
    0xFFFFFFFFL, 0xFFFFD54FL, 0xFF00E5FFL, 0xFF76FF03L,
    0xFFFF6E40L, 0xFFFF4081L, 0xFFE040FBL, 0xFF448AFFL,
    0xFF000000L, 0xFF212121L, 0xFF607D8BL, 0xFFF44336L,
    0xFF9C27B0L, 0xFF3F51B5L, 0xFF009688L, 0xFFFF9800L
)

@Composable
fun ColorPickerDialog(
    title: String,
    initialColorArgb: Long,
    onDismiss: () -> Unit,
    onColorSelected: (Long) -> Unit
) {
    val strings = LocalMonoStrings.current
    val initialColor = Color(initialColorArgb.toInt())
    var red by remember { mutableFloatStateOf(initialColor.red) }
    var green by remember { mutableFloatStateOf(initialColor.green) }
    var blue by remember { mutableFloatStateOf(initialColor.blue) }
    var hexInput by remember {
        mutableStateOf(String.format("#%06X", 0xFFFFFF and initialColor.toArgb()))
    }

    val currentColor = Color(red, green, blue, 1f)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MonoColors.SurfaceElevated,
        title = { Text(title, color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(currentColor)
                        .border(1.dp, Color.White.copy(0.25f), RoundedCornerShape(10.dp))
                )

                // Preset swatches
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier.height(72.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(presetPaletteColors) { argb ->
                        val c = Color(argb.toInt())
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (argb == (currentColor.toArgb().toLong() and 0xFFFFFFFFL)) 2.dp else 1.dp,
                                    color = Color.White.copy(0.6f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    red = c.red; green = c.green; blue = c.blue
                                    hexInput = String.format("#%06X", 0xFFFFFF and c.toArgb())
                                }
                        )
                    }
                }

                // RGB Sliders
                RgbSlider("R", red, Color(0xFFFF5252)) {
                    red = it
                    hexInput = String.format("#%06X", 0xFFFFFF and Color(red, green, blue).toArgb())
                }
                RgbSlider("G", green, Color(0xFF69F0AE)) {
                    green = it
                    hexInput = String.format("#%06X", 0xFFFFFF and Color(red, green, blue).toArgb())
                }
                RgbSlider("B", blue, Color(0xFF448AFF)) {
                    blue = it
                    hexInput = String.format("#%06X", 0xFFFFFF and Color(red, green, blue).toArgb())
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { input ->
                        hexInput = input
                        val cleaned = input.removePrefix("#")
                        if (cleaned.length == 6) {
                            cleaned.toLongOrNull(16)?.let { rgb ->
                                val parsed = Color((0xFF000000L or rgb).toInt())
                                red = parsed.red; green = parsed.green; blue = parsed.blue
                            }
                        }
                    },
                    label = { Text("HEX (#RRGGBB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val argb = (currentColor.toArgb().toLong() and 0xFFFFFFFFL)
                onColorSelected(argb)
                onDismiss()
            }) { Text(strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun RgbSlider(
    label: String,
    value: Float,
    tint: Color,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint)
        )
        Text("${(value * 255).toInt()}", color = MonoColors.TextSecondary, fontSize = 11.sp)
    }
}
