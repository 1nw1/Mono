package com.mono.cinema.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SubtitleAlignment { START, CENTER, END }

@Serializable
enum class SubtitleFontFamily(val labelEn: String, val labelAr: String) {
    DEFAULT("System Default", "افتراضي النظام"),
    SANS_SERIF("Sans Serif", "بدون زوائد"),
    SERIF("Serif", "كلاسيكي"),
    MONOSPACE("Monospace", "أحادي العرض"),
    CUSTOM("Custom Font", "خط مخصص")
}

@Serializable
data class SubtitleStyle(
    val enabled: Boolean = true,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val fontSizeSp: Float = 20f,
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.SANS_SERIF,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val isBold: Boolean = true,
    val shadowEnabled: Boolean = true,
    val shadowColorArgb: Long = 0xFF000000L,
    val shadowOpacity: Float = 0.85f,
    val shadowRadius: Float = 6f,
    val backgroundEnabled: Boolean = false,
    val backgroundColorArgb: Long = 0xFF000000L,
    val backgroundOpacity: Float = 0.55f,
    val outlineEnabled: Boolean = true,
    val outlineColorArgb: Long = 0xFF000000L,
    val outlineWidth: Float = 2.5f,
    val verticalPositionPercent: Float = 8f,   // % from bottom
    val lineSpacingMultiplier: Float = 1.25f,
    val alignment: SubtitleAlignment = SubtitleAlignment.CENTER,
    val forceRtl: Boolean = true,
    val delayMs: Long = 0L,
    val preferredLanguage: String = "ar"
)

@Serializable
data class SubtitleProfile(
    val id: String,
    val name: String,
    val style: SubtitleStyle
)

@Serializable
data class CustomTextOverlay(
    val id: String = "default",
    val enabled: Boolean = false,
    val text: String = "",
    val textColorArgb: Long = 0xFFFFD54FL,
    val fontSizeSp: Float = 16f,
    val verticalPositionPercent: Float = 10f,  // % from top
    val horizontalPositionPercent: Float = 50f,
    val durationSeconds: Int = 0               // 0 = persistent while playing
)

@Serializable
data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String
)
