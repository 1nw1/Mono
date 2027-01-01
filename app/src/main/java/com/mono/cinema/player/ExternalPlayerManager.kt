package com.mono.cinema.player

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.mono.cinema.core.model.ExternalPlayerInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExternalPlayerManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val knownPlayers = mapOf(
        "org.videolan.vlc" to ("VLC" to true),
        "com.mxtech.videoplayer.pro" to ("MX Player Pro" to true),
        "com.mxtech.videoplayer.ad" to ("MX Player" to true),
        "is.xyz.mpv" to ("mpv" to true),
        "com.brouken.player" to ("Just Player" to true),
        "org.courville.nova" to ("Nova Video Player" to true)
    )

    fun discoverInstalledPlayers(): List<ExternalPlayerInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("https://example.com/video.mp4"), "video/*")
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val discovered = resolveInfos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val known = knownPlayers[pkg]
            val label = known?.first ?: info.loadLabel(pm).toString()
            ExternalPlayerInfo(
                packageName = pkg,
                appName = label,
                supportsHeaders = known?.second ?: false
            )
        }.distinctBy { it.packageName }

        return discovered.sortedBy { if (knownPlayers.containsKey(it.packageName)) 0 else 1 }
    }

    fun launch(
        packageName: String,
        streamUrl: String,
        title: String,
        headers: Map<String, String> = emptyMap(),
        resumePositionMs: Long = 0L
    ): Result<Unit> = runCatching {
        val uri = Uri.parse(streamUrl)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            setPackage(packageName)
            putExtra("title", title)
            putExtra("name", title)
            if (resumePositionMs > 0L) {
                putExtra("position", resumePositionMs.toInt())
                putExtra("from_start", false)
            }
            if (headers.isNotEmpty()) {
                val flatHeaders = headers.flatMap { listOf(it.key, it.value) }.toTypedArray()
                // MX Player / Just Player / Nova convention
                putExtra("headers", flatHeaders)
                // VLC / MPV fallback user-agent
                headers["User-Agent"]?.let { putExtra("user_agent", it) }
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
