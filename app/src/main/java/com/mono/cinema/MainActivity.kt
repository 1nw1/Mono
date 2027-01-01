package com.mono.cinema

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.mono.cinema.core.datastore.SettingsDataStore
import com.mono.cinema.core.model.AppSettings
import com.mono.cinema.data.repository.AddonRepository
import com.mono.cinema.ui.navigation.MonoNavGraph
import com.mono.cinema.ui.theme.MonoTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var addonRepository: AddonRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLink(intent?.dataString)

        setContent {
            val settings by settingsDataStore.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            MonoTheme(
                language = settings.language,
                accentTheme = settings.accentTheme
            ) {
                MonoNavGraph()
            }
        }
    }

    private fun handleDeepLink(url: String?) {
        if (url != null && url.startsWith("stremio://", ignoreCase = true)) {
            lifecycleScope.launch {
                addonRepository.installAddon(url)
                    .onSuccess { addon ->
                        Toast.makeText(this@MainActivity, "Installed ${addon.name}", Toast.LENGTH_LONG).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(this@MainActivity, "Failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }
}
