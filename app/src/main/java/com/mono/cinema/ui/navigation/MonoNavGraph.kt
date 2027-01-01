package com.mono.cinema.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.MediaDetail
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.ui.screens.addons.AddonsScreen
import com.mono.cinema.ui.screens.detail.DetailScreen
import com.mono.cinema.ui.screens.discover.DiscoverScreen
import com.mono.cinema.ui.screens.home.HomeScreen
import com.mono.cinema.ui.screens.library.LibraryScreen
import com.mono.cinema.ui.screens.player.PlayerScreen
import com.mono.cinema.ui.screens.settings.SettingsScreen
import com.mono.cinema.ui.screens.streams.StreamsScreen
import com.mono.cinema.ui.screens.transfer.DataTransferScreen
import com.mono.cinema.ui.theme.MonoColors

private object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val LIBRARY = "library"
    const val ADDONS = "addons"
    const val SETTINGS = "settings"
    const val DETAIL = "detail"
    const val STREAMS = "streams"
    const val PLAYER = "player"
    const val TRANSFER = "transfer"
}

private data class NavTab(val route: String, val icon: ImageVector, val label: String)

private data class StreamsNavArgs(
    val detail: MediaDetail,
    val episode: Episode?,
    val episodesList: List<Episode>
)

@Composable
fun MonoNavGraph() {
    val navController = rememberNavController()
    val strings = LocalMonoStrings.current
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME

    var detailArgs by remember { mutableStateOf<Pair<String, MediaType>?>(null) }
    var streamsArgs by remember { mutableStateOf<StreamsNavArgs?>(null) }

    val tabs = listOf(
        NavTab(Routes.HOME, Icons.Rounded.Home, strings.navHome),
        NavTab(Routes.DISCOVER, Icons.Rounded.Explore, strings.navDiscover),
        NavTab(Routes.LIBRARY, Icons.Rounded.Bookmark, strings.navLibrary),
        NavTab(Routes.ADDONS, Icons.Rounded.Extension, strings.navAddons),
        NavTab(Routes.SETTINGS, Icons.Rounded.Settings, strings.navSettings)
    )
    val showBottomBar = tabs.any { it.route == currentRoute }

    Box(modifier = Modifier.fillMaxSize().background(MonoColors.Background)) {
        NavHost(navController = navController, startDestination = Routes.HOME) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenDetail = { item ->
                        detailArgs = item.id to item.type
                        navController.navigate(Routes.DETAIL)
                    },
                    onOpenContinue = { progress ->
                        detailArgs = progress.mediaId to progress.mediaType
                        navController.navigate(Routes.DETAIL)
                    },
                    onOpenAddons = {
                        navController.navigate(Routes.ADDONS) { launchSingleTop = true }
                    }
                )
            }
            composable(Routes.DISCOVER) {
                DiscoverScreen(
                    onOpenDetail = { item ->
                        detailArgs = item.id to item.type
                        navController.navigate(Routes.DETAIL)
                    }
                )
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onOpenDetail = { item ->
                        detailArgs = item.id to item.type
                        navController.navigate(Routes.DETAIL)
                    },
                    onOpenContinue = { progress ->
                        detailArgs = progress.mediaId to progress.mediaType
                        navController.navigate(Routes.DETAIL)
                    }
                )
            }
            composable(Routes.ADDONS) {
                AddonsScreen()
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenAddons = { navController.navigate(Routes.ADDONS) { launchSingleTop = true } },
                    onOpenDataTransfer = { navController.navigate(Routes.TRANSFER) }
                )
            }
            composable(Routes.TRANSFER) {
                DataTransferScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.DETAIL) {
                val args = detailArgs ?: return@composable
                DetailScreen(
                    mediaId = args.first,
                    mediaType = args.second,
                    onBack = { navController.popBackStack() },
                    onOpenStreams = { detail, ep, epsList ->
                        streamsArgs = StreamsNavArgs(detail, ep, epsList)
                        navController.navigate(Routes.STREAMS)
                    },
                    onOpenSimilar = { sim ->
                        detailArgs = sim.id to sim.type
                        navController.navigate(Routes.DETAIL)
                    }
                )
            }
            composable(Routes.STREAMS) {
                val args = streamsArgs ?: return@composable
                StreamsScreen(
                    detail = args.detail,
                    episode = args.episode,
                    episodesList = args.episodesList,
                    onBack = { navController.popBackStack() },
                    onPlayInternal = { navController.navigate(Routes.PLAYER) },
                    onOpenAddons = { navController.navigate(Routes.ADDONS) }
                )
            }
            composable(Routes.PLAYER) {
                PlayerScreen(onBack = { navController.popBackStack() })
            }
        }

        // Floating glass bottom navigation bar
        if (showBottomBar) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MonoColors.Surface.copy(alpha = 0.94f))
                    .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(28.dp))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val active = currentRoute == tab.route
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                if (currentRoute != tab.route) {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (active) MaterialTheme.colorScheme.primary else MonoColors.TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = tab.label,
                            color = if (active) Color.White else MonoColors.TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}
