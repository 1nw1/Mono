# Mono — Cinematic Android Streaming App

**Mono** is a native Android streaming app built from scratch with **Kotlin**, **Jetpack Compose**, **Material 3**, **Hilt**, **Room**, **DataStore**, **Retrofit/OkHttp**, **Coil 3**, and **Media3 ExoPlayer**, inspired by the Nuvio cinematic browsing experience with full **Arabic (RTL)** and **English (LTR)** support.

---

## Key Features

1. **Cinematic UI & Navigation (RTL/LTR)**:
   - Dark obsidian theme with customizable accent colors.
   - Rotating hero banner carousel, Continue Watching row with progress bars, Movies/Series/Anime trending carousels.
   - Rich Detail page with atmospheric backdrop, genres, multi-source rating badges, cast/crew, glowing season selector, wide 16:9 episode cards with watched checkmarks, metadata details table, and similar works.
   - Ambient-tinted Streams Picker with add-on & quality filter chips, HDR/4K/1080p/size/seeders/language badges, and a pre-playback player chooser.

2. **Stremio Add-on Protocol Support**:
   - Install add-ons via Manifest URL (`https://.../manifest.json` or `stremio://...` deep links).
   - Automatic capability discovery (`Catalog`, `Meta`, `Search`, `Stream`, `Subtitles`).
   - Enable/disable, reorder priority, refresh/update, delete, and persistent Room storage.

3. **Real Stream Fetching (No Fake Data)**:
   - Concurrent fetching from enabled stream add-ons with per-add-on status and error reporting.
   - Automatic parsing of `4K`, `1080p`, `720p`, `HDR`/`HDR10+`/`Dolby Vision`, size, seeders, and audio/subtitle tags.
   - Clear empty/retry states when no streams or add-ons are available.

4. **Internal Media3 ExoPlayer & Touch Gestures**:
   - Custom HTTP header support via `OkHttpDataSource`.
   - Left vertical drag: **Brightness** with visual HUD.
   - Right vertical drag: **Volume** with visual HUD.
   - Single tap: toggle controls. Double tap left/right: seek. Long press: temporary 2x speed boost.
   - Individual toggles for every gesture in Settings.
   - Screen lock, speed selector, auto-save & resume watch progress.

5. **Pro Live Subtitle Engine**:
   - Supports add-on subtitles and local `.srt` / `.vtt` / `.ass` file import.
   - Live customization without restarting video: RGB/HEX **Color Picker**, font size, font family (including Arabic support + custom `.ttf`/`.otf` import), bold, shadow color/opacity, outline/stroke color/width, background box color/opacity, vertical position, line spacing, alignment, RTL toggle.
   - Live timing sync delay (`±100ms` / `±500ms`).
   - Optional custom user text overlay with color, size, position, and duration.
   - Save/apply/delete subtitle profiles and reset to defaults.

6. **External Player Support**:
   - Automatically discovers installed **VLC**, **MX Player (Free/Pro)**, **mpv**, **Just Player**, **Nova**, and any `video/*` player.
   - Pre-playback chooser dialog before every stream launch, forwarding HTTP headers where supported.

7. **Data Transfer & Import (`نقل البيانات والاستيراد`)**:
   - **Stremio → Mono**: Import manifest URLs or exported `addonCollection` JSON (never asks for passwords).
   - **Nuvio → Mono**: Import compatible JSON backup containing add-ons, favorites, watchlist, and watch progress.
   - **Mono Backup & Restore**: Full JSON export/import of add-ons, favorites, watch progress, subtitle profiles, and settings.

---

## How to Build

```bash
cd /home/antigravity/Mono
gradle testDebugUnitTest assembleDebug
```

The installable APK is generated at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## How to Install Add-ons

1. Open **Mono** → **Add-ons (الإضافات)** tab.
2. Paste a valid Stremio add-on Manifest URL (for example `https://.../manifest.json` or a `stremio://` link).
3. Tap **Install (تثبيت)**. Mono validates protocol compatibility, detects capabilities, and saves it locally.
4. For rich Arabic TMDB metadata (descriptions, cast, seasons, similar titles), open **Settings → TMDB API Key** and enter your own TMDB v3 API key.

---

## How to Import Data from Stremio / Nuvio

1. Open **Settings → Data Transfer & Import (نقل البيانات والاستيراد)**.
2. **From Stremio**: Paste your manifest URL list or choose an exported JSON file (`addonCollection`).
3. **From Nuvio**: Paste or select your Nuvio JSON export file.
4. **Backup & Restore**: Tap **Export Mono Data** to copy a full backup JSON, or **Import Backup** to restore from a saved file.
