package com.mono.cinema.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false)
}

@Serializable
enum class AccentTheme(val labelEn: String, val labelAr: String, val primaryArgb: Long) {
    CINEMA_BLUE("Cinema Blue", "أزرق سينمائي", 0xFF2E7CF6L),
    CRIMSON("Crimson", "قرمزي", 0xFFE50914L),
    EMERALD("Emerald", "زمردي", 0xFF10B981L),
    AMBER("Amber Gold", "ذهبي", 0xFFF59E0BL),
    VIOLET("Violet", "بنفسجي", 0xFF8B5CF6L)
}

@Serializable
data class PlayerGestureSettings(
    val brightnessGestureEnabled: Boolean = true,
    val volumeGestureEnabled: Boolean = true,
    val singleTapToggleEnabled: Boolean = true,
    val doubleTapSeekEnabled: Boolean = true,
    val longPressFastForwardEnabled: Boolean = true,
    val doubleTapSeekSeconds: Int = 10
)

@Serializable
data class AppSettings(
    val language: AppLanguage = AppLanguage.ARABIC,
    val accentTheme: AccentTheme = AccentTheme.CINEMA_BLUE,
    val tmdbApiKey: String = "",
    val defaultExternalPlayerPackage: String? = null, // null = internal Mono player
    val alwaysAskPlayerBeforePlayback: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val preferredQuality: String = "1080p",
    val preferredAudioLanguage: String = "ar",
    val preferredSubtitleLanguage: String = "ar",
    val autoPlayNextEpisode: Boolean = true,
    val defaultBrightnessPercent: Float = -1f, // -1 = system
    val defaultVolumePercent: Float = -1f,     // -1 = system
    val gestures: PlayerGestureSettings = PlayerGestureSettings(),
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val customOverlay: CustomTextOverlay = CustomTextOverlay()
)
