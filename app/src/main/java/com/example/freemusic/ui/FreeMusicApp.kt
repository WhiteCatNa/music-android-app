package com.example.freemusic.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.freemusic.R
import com.example.freemusic.ui.home.HomeScreen
import com.example.freemusic.ui.home.HomeViewModel
import com.example.freemusic.ui.library.LibraryScreen
import com.example.freemusic.ui.library.LibraryViewModel
import com.example.freemusic.ui.navigation.Destination
import com.example.freemusic.ui.permission.AudioPermission
import com.example.freemusic.ui.player.MiniPlayer
import com.example.freemusic.ui.player.PlayerScreen
import com.example.freemusic.ui.player.PlayerViewModel
import com.example.freemusic.ui.search.SearchScreen
import com.example.freemusic.ui.search.SearchViewModel
import com.example.freemusic.ui.settings.SettingsScreen
import com.example.freemusic.ui.settings.SettingsViewModel
import com.example.freemusic.ui.theme.LocalNeonPalette

@Composable
fun FreeMusicApp(modifier: Modifier = Modifier, playerViewModel: PlayerViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val playerState by playerViewModel.playerState.collectAsStateWithLifecycle()
    val downloadStates by playerViewModel.downloadStates.collectAsStateWithLifecycle()
    val favoriteIds by playerViewModel.favoriteIds.collectAsStateWithLifecycle()
    val playerMessage by playerViewModel.message.collectAsStateWithLifecycle()

    val homeViewModel: HomeViewModel = hiltViewModel()
    val searchViewModel: SearchViewModel = hiltViewModel()
    val libraryViewModel: LibraryViewModel = hiltViewModel()

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { result ->
            val granted = result.values.all { it }
            homeViewModel.onLocalPermissionChanged(granted)
            searchViewModel.onLocalPermissionChanged(granted)
            if (!granted) {
                playerViewModel.postMessage(
                    UiMessage.of(
                        textRes = R.string.permission_denied_permanently_body,
                        actionRes = R.string.permission_open_settings,
                        action = { AudioPermission.openAppSettings(context) },
                    ),
                )
            }
        }

    // 用户可能在系统设置里改过权限，每次回到前台都重新读一次真实状态。
    LaunchedEffect(Unit) {
        val granted = AudioPermission.isGranted(context)
        homeViewModel.onLocalPermissionChanged(granted)
        searchViewModel.onLocalPermissionChanged(granted)
    }

    SnackbarMessages(playerMessage, snackbarHostState, playerViewModel::consumeMessage)

    val currentBackStack by navController.currentBackStackEntryAsState()
    val currentDestination = Destination.fromRoute(currentBackStack?.destination?.route)

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                MiniPlayer(
                    playerState = playerState,
                    onPlayPause = playerViewModel::togglePlayPause,
                    onNext = playerViewModel::skipNext,
                    onPrevious = playerViewModel::skipPrevious,
                    onExpand = { navController.navigateToTab(Destination.PLAYER) },
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                ) {
                    Destination.bottomBarItems.forEach { destination ->
                        NavItem(
                            label = stringResource(destination.labelRes),
                            icon = destination.icon,
                            selected = currentDestination == destination,
                            onClick = { navController.navigateToTab(destination) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Surface(
            modifier =
            Modifier
                .fillMaxSize()
                .padding(padding),
            color = MaterialTheme.colorScheme.background,
        ) {
            NavHost(navController = navController, startDestination = Destination.HOME.route) {
                composable(Destination.HOME.route) {
                    val state by homeViewModel.uiState.collectAsStateWithLifecycle()
                    SnackbarMessages(state.message, snackbarHostState, homeViewModel::consumeMessage)

                    LaunchedEffect(state.localTracks.size) {
                        libraryViewModel.setLocalTrackCount(state.localTracks.size)
                    }

                    HomeScreen(
                        state = state,
                        currentTrackId = playerState.currentTrack?.id,
                        isPlaying = playerState.isPlaying,
                        onRequestLocalPermission = { permissionLauncher.launch(AudioPermission.required()) },
                        onPlayOnline = { playerViewModel.play(it, state.featuredTracks) },
                        onPlayLocal = { playerViewModel.play(it, state.localTracks) },
                        onPlayRecent = { playerViewModel.play(it, state.recentTracks) },
                        onFavorite = homeViewModel::toggleFavorite,
                        onAddToPlaylist = { track -> libraryViewModel.addToDefaultPlaylist(track) },
                        onOpenSettings = { navController.navigate(Destination.SETTINGS.route) },
                    )
                }

                composable(Destination.SEARCH.route) {
                    val state by searchViewModel.uiState.collectAsStateWithLifecycle()
                    val searchState by searchViewModel.searchState.collectAsStateWithLifecycle()

                    SearchScreen(
                        state = state,
                        searchState = searchState,
                        downloadStates = downloadStates,
                        onQueryChange = searchViewModel::onQueryChange,
                        onClearQuery = searchViewModel::clearQuery,
                        onSourceChange = searchViewModel::onSourceChange,
                        onRequestLocalPermission = { permissionLauncher.launch(AudioPermission.required()) },
                        onPlay = { track, queue ->
                            searchViewModel.onResultPlayed()
                            playerViewModel.play(track, queue)
                        },
                        onHistorySelected = searchViewModel::onQueryChange,
                        onClearHistory = searchViewModel::clearHistory,
                    )
                }

                composable(Destination.LIBRARY.route) {
                    val state by libraryViewModel.uiState.collectAsStateWithLifecycle()
                    SnackbarMessages(state.message, snackbarHostState, libraryViewModel::consumeMessage)

                    LibraryScreen(
                        state = state,
                        onPlay = { track, queue -> playerViewModel.play(track, queue) },
                        onCreatePlaylist = libraryViewModel::createPlaylist,
                        onDeletePlaylist = libraryViewModel::deletePlaylist,
                        onDeleteDownload = libraryViewModel::deleteDownload,
                    )
                }

                composable(Destination.PLAYER.route) {
                    PlayerScreen(
                        playerState = playerState,
                        downloadState = playerState.currentTrack?.let { downloadStates[it.id] },
                        isFavorite = playerState.currentTrack?.let { favoriteIds.contains(it.id) } == true,
                        onPlayPause = playerViewModel::togglePlayPause,
                        onNext = playerViewModel::skipNext,
                        onPrevious = playerViewModel::skipPrevious,
                        onSeekToFraction = playerViewModel::seekToFraction,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeatMode,
                        onToggleFavorite = playerViewModel::toggleFavorite,
                        onDownload = playerViewModel::download,
                        onDeleteDownload = playerViewModel::deleteDownload,
                        onQueueItemSelected = playerViewModel::playQueueItem,
                        onMessage = playerViewModel::postMessage,
                    )
                }

                composable(Destination.SETTINGS.route) {
                    val settingsViewModel: SettingsViewModel = hiltViewModel()
                    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

                    SettingsScreen(
                        settings = settings,
                        dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onThemeModeChange = { settingsViewModel.setThemeMode(it) },
                        onDynamicColorChange = { settingsViewModel.setDynamicColor(it) },
                        onDownloadOnWifiOnlyChange = { settingsViewModel.setDownloadOnWifiOnly(it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SnackbarMessages(message: UiMessage?, hostState: SnackbarHostState, onConsumed: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(message?.id) {
        val current = message ?: return@LaunchedEffect
        val text =
            if (current.formatArgs.isEmpty()) {
                context.getString(current.textRes)
            } else {
                // getString 的可变参数签名只能靠展开调用，提示文案参数量极少，复制开销可忽略
                @Suppress("SpreadOperator")
                context.getString(current.textRes, *current.formatArgs.toTypedArray())
            }
        val result =
            hostState.showSnackbar(
                message = text,
                actionLabel = current.actionRes?.let { context.getString(it) },
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed) current.action?.invoke()
        onConsumed()
    }
}

private fun NavHostController.navigateToTab(destination: Destination) {
    navigate(destination.route) {
        launchSingleTop = true
        restoreState = true
        popUpTo(graph.startDestinationId) { saveState = true }
    }
}

@Composable
private fun RowScope.NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalNeonPalette.current
    val iconColor by animateColorAsState(
        targetValue = if (selected) Color.Black else palette.textSecondary,
        animationSpec = tween(durationMillis = 260),
        label = "navIconColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) palette.accentMint else palette.textSecondary,
        animationSpec = tween(durationMillis = 260),
        label = "navLabelColor",
    )
    val selectedScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = tween(durationMillis = 260),
        label = "navScale",
    )

    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.scale(selectedScale),
            )
        },
        label = { Text(label, color = labelColor) },
        colors =
        NavigationBarItemDefaults.colors(
            selectedIconColor = Color.Black,
            selectedTextColor = palette.accentMint,
            unselectedIconColor = palette.textSecondary,
            unselectedTextColor = palette.textSecondary,
            indicatorColor = palette.accentMint,
        ),
    )
}
