package app.geluidsbibliotheek.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.geluidsbibliotheek.AppContainer
import app.geluidsbibliotheek.R
import app.geluidsbibliotheek.data.AppSettings
import app.geluidsbibliotheek.ui.importing.RecordScreen
import app.geluidsbibliotheek.ui.library.LibraryScreen
import app.geluidsbibliotheek.ui.onboarding.OnboardingScreen
import app.geluidsbibliotheek.ui.playlists.PlaylistDetailScreen
import app.geluidsbibliotheek.ui.playlists.PlaylistsScreen
import app.geluidsbibliotheek.ui.settings.PrivacyScreen
import app.geluidsbibliotheek.ui.settings.SettingsScreen
import app.geluidsbibliotheek.ui.sound.SoundDetailScreen
import app.geluidsbibliotheek.ui.theme.GeluidsTheme
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp

object Routes {
    const val ONBOARDING = "onboarding"
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val SETTINGS = "settings"
    const val RECORD = "record"
    const val PRIVACY = "privacy"
    const val SOUND = "sound/{id}"
    const val PLAYLIST = "playlist/{id}"

    fun sound(id: Long) = "sound/$id"
    fun playlist(id: Long) = "playlist/$id"

    val topLevel = setOf(LIBRARY, PLAYLISTS, SETTINGS)
}

/** Root of the app: theme, bottom navigation, mini player and all screens. */
@Composable
fun AppRoot(container: AppContainer) {
    val settings by produceState<AppSettings?>(null) {
        container.settings.settings.collect { value = it }
    }
    val current = settings
    // Nothing is drawn until the saved settings are read, so the first screen has the right theme and start page.
    if (current != null) {
        GeluidsTheme(themeMode = current.theme) {
            GlassBackground {
                AppScaffold(container, current)
            }
        }
    }
}

@Composable
private fun AppScaffold(container: AppContainer, settings: AppSettings) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val playback by container.player.state.collectAsState()
    val scope = rememberCoroutineScope()
    val startRoute = if (settings.onboardingDone) Routes.LIBRARY else Routes.ONBOARDING

    NotificationPermission(enabled = settings.onboardingDone)

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            Column {
                if (playback.hasItem && route != Routes.ONBOARDING) {
                    MiniPlayer(
                        playback = playback,
                        onOpen = { nav.navigate(Routes.sound(it)) { launchSingleTop = true } },
                        onToggle = { container.player.togglePlayPause() },
                    )
                }
                if (route in Routes.topLevel) {
                    NavigationBar(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        tonalElevation = 0.dp,
                        modifier = Modifier.glass(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
                    ) {
                        BottomItem(nav, route, Routes.LIBRARY, Icons.Filled.LibraryMusic, R.string.nav_library)
                        BottomItem(nav, route, Routes.PLAYLISTS, Icons.AutoMirrored.Filled.QueueMusic, R.string.nav_playlists)
                        BottomItem(nav, route, Routes.SETTINGS, Icons.Filled.Settings, R.string.nav_settings)
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = startRoute,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onFinished = {
                    scope.launch { container.settings.setOnboardingDone() }
                    nav.navigate(Routes.LIBRARY) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    container = container,
                    onOpenSound = { nav.navigate(Routes.sound(it)) },
                    onRecord = { nav.navigate(Routes.RECORD) },
                )
            }
            composable(
                Routes.SOUND,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                SoundDetailScreen(
                    container = container,
                    soundId = entry.arguments?.getLong("id") ?: 0L,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.PLAYLISTS) {
                PlaylistsScreen(container = container, onOpen = { nav.navigate(Routes.playlist(it)) })
            }
            composable(
                Routes.PLAYLIST,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                PlaylistDetailScreen(
                    container = container,
                    playlistId = entry.arguments?.getLong("id") ?: 0L,
                    onBack = { nav.popBackStack() },
                    onOpenSound = { nav.navigate(Routes.sound(it)) },
                )
            }
            composable(Routes.RECORD) {
                RecordScreen(container = container, onBack = { nav.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(container = container, onPrivacy = { nav.navigate(Routes.PRIVACY) })
            }
            composable(Routes.PRIVACY) {
                PrivacyScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}

@Composable
private fun RowScope.BottomItem(
    nav: androidx.navigation.NavHostController,
    currentRoute: String?,
    route: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    labelRes: Int,
) {
    val label = stringResource(labelRes)
    NavigationBarItem(
        selected = currentRoute == route,
        onClick = {
            nav.navigate(route) {
                popUpTo(Routes.LIBRARY) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}

/** Asks for notification permission once, so the playback controls can show. */
@Composable
private fun NotificationPermission(enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(enabled) {
        if (enabled && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
