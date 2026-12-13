package com.example.freemusic.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.freemusic.R
import com.example.freemusic.domain.model.Alternate
import com.example.freemusic.domain.model.SearchSource
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.BiliCollectionSheet
import com.example.freemusic.ui.components.CatalogChecks
import com.example.freemusic.ui.home.HomeScreen
import com.example.freemusic.ui.home.HomeViewModel
import com.example.freemusic.ui.library.LibraryScreen
import com.example.freemusic.ui.library.LibraryTab
import com.example.freemusic.ui.library.LibraryViewModel
import com.example.freemusic.ui.library.PlaylistDialog
import com.example.freemusic.ui.navigation.Destination
import com.example.freemusic.ui.permission.AudioPermission
import com.example.freemusic.ui.player.LyricsViewModel
import com.example.freemusic.ui.player.MiniPlayer
import com.example.freemusic.ui.player.PlayerScreen
import com.example.freemusic.ui.player.PlayerViewModel
import com.example.freemusic.ui.player.VersionSheet
import com.example.freemusic.ui.player.playerBackground
import com.example.freemusic.ui.search.BookmarkActions
import com.example.freemusic.ui.search.FindOnlineVersions
import com.example.freemusic.ui.search.SearchScreen
import com.example.freemusic.ui.search.SearchViewModel
import com.example.freemusic.ui.settings.SettingsScreen
import com.example.freemusic.ui.settings.SettingsViewModel
import com.example.freemusic.ui.theme.LocalAppPalette

@Composable
fun FreeMusicApp(
    onImport: () -> Unit,
    onAudioAccess: () -> Unit,
    modifier: Modifier = Modifier,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    shared: String? = null,
    onSharedHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val playback = playerViewModel.playerState.collectAsStateWithLifecycle()
    // 进度变化只触发读时间或画进度的组件更新，避免整个播放队列和首页每半秒重组。
    val playerState by remember(playback) {
        derivedStateOf(structuralEqualityPolicy()) { playback.value.copy(positionMs = 0L, bufferedPositionMs = 0L) }
    }
    val downloadStates by playerViewModel.downloadStates.collectAsStateWithLifecycle()
    val favoriteIds by playerViewModel.favoriteIds.collectAsStateWithLifecycle()
    val playerMessage by playerViewModel.message.collectAsStateWithLifecycle()

    val homeViewModel: HomeViewModel = hiltViewModel()
    val searchViewModel: SearchViewModel = hiltViewModel()
    val libraryViewModel: LibraryViewModel = hiltViewModel()

    val openLocal: () -> Unit = {
        searchViewModel.clearQuery()
        searchViewModel.onSourceChange(SearchSource.LOCAL)
        navController.navigateToTab(Destination.SEARCH)
    }

    val libraryMessage by libraryViewModel.message.collectAsStateWithLifecycle()
    val home by homeViewModel.uiState.collectAsStateWithLifecycle()
    var libraryTab by rememberSaveable { mutableStateOf(LibraryTab.PLAYLISTS) }
    var focusSearch by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<Track?>(null) }
    var notificationAsked by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            val granted = AudioPermission.isGranted(context)
            if (granted) onAudioAccess()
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
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = AudioPermission.isGranted(context)
        if (granted && !home.localPermissionGranted) onAudioAccess()
        homeViewModel.onLocalPermissionChanged(granted)
        searchViewModel.onLocalPermissionChanged(granted)
    }

    val findVersion = versionPicker(playerState, searchViewModel, playerViewModel) {
        focusSearch = false
        navController.navigateToTab(Destination.SEARCH)
    }
    SnackbarMessages(playerMessage, snackbarHostState, findVersion, playerViewModel::consumeMessage)

    SnackbarMessages(libraryMessage, snackbarHostState) { libraryViewModel.message.value = null }
    adding?.let { track ->
        val playlists by libraryViewModel.playlists.collectAsStateWithLifecycle()
        PlaylistDialog(
            playlists = playlists,
            dismiss = { adding = null },
            create = { libraryViewModel.createPlaylist(it, track) },
            appendToQueue = { playerViewModel.appendToQueue(track) },
            choose = { libraryViewModel.addToPlaylist(it, track) },
        )
    }

    var collection by remember { mutableStateOf<Pair<String, List<Track>>?>(null) }
    val onlineVersions: FindOnlineVersions = { song, blocked ->
        searchViewModel.versions.find(song, blocked, localAllowed = false)
    }
    var catalogQuery by rememberSaveable { mutableStateOf<String?>(null) }
    SharedSearch(shared) { query ->
        adding = null
        collection = null
        catalogQuery = null
        focusSearch = false
        searchViewModel.onSourceChange(SearchSource.ALL)
        searchViewModel.onQueryChange(query)
        navController.navigateToTab(Destination.SEARCH)
        onSharedHandled()
    }
    catalogQuery?.let { initial ->
        BiliCollectionSheet(
            initialQuery = initial,
            checks = CatalogChecks(searchViewModel.audioInspector::inspect, onlineVersions) { name, tracks ->
                collection = name to tracks
            },
            onSearch = { query ->
                catalogQuery = null
                searchViewModel.onSourceChange(SearchSource.BILIBILI)
                searchViewModel.onQueryChange(query)
                focusSearch = query.isBlank()
                navController.navigateToTab(Destination.SEARCH)
            },
            currentId = playerState.currentTrack?.id,
            playing = playerState.isPlaying,
            favorites = favoriteIds,
            onFavorite = playerViewModel::toggleFavorite,
            onAdd = { adding = it },
            onPlay = playerViewModel::play,
            dismiss = { catalogQuery = null },
        )
    }

    collection?.let { (name, tracks) ->
        val playlists by libraryViewModel.playlists.collectAsStateWithLifecycle()
        PlaylistDialog(
            playlists = playlists,
            dismiss = { collection = null },
            initialName = name,
            collectionSize = tracks.size,
            create = { libraryViewModel.saveCollection(it, tracks) },
            choose = { libraryViewModel.saveCollection(it.name, tracks, it.id) },
        )
    }

    val currentBackStack by navController.currentBackStackEntryAsState()
    val currentDestination = Destination.fromRoute(currentBackStack?.destination?.route)

    val fullPlayer = currentDestination == Destination.PLAYER && playerState.currentTrack != null
    val edge = Modifier.windowBackground(fullPlayer, playerState.currentTrack)
    Scaffold(
        modifier = edge.then(modifier),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!fullPlayer) {
                Column {
                    if (currentDestination != Destination.PLAYER) {
                        MiniPlayer(
                            playerState = playerState,
                            progress = { playback.value.progressFraction },
                            onPlayPause = playerViewModel::togglePlayPause,
                            onNext = playerViewModel::skipNext,
                            onPrevious = playerViewModel::skipPrevious,
                            onExpand = { navController.showPlayer() },
                            onQueueItemSelected = playerViewModel::playQueueItem,
                            onRemove = playerViewModel::removeQueueItem,
                        )
                    }
                    AppNavigationBar(currentDestination) {
                        if (it == Destination.PLAYER) navController.showPlayer() else navController.navigateToTab(it)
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
                    val offline by libraryViewModel.downloads.collectAsStateWithLifecycle()
                    HomeScreen(
                        state = home,
                        player = playerState,
                        positionMs = { playback.value.positionMs },
                        onOpenLocal = {
                            openLocal()
                            if (!AudioPermission.isGranted(context)) permissionLauncher.launch(AudioPermission.required())
                        },
                        favorites = favoriteIds,
                        offline = offline,
                        onPlay = playerViewModel::play,
                        onToggle = playerViewModel::togglePlayPause,
                        onFavorite = playerViewModel::toggleFavorite,
                        onAddToPlaylist = { adding = it },
                        onOpenSearch = {
                            searchViewModel.onSourceChange(SearchSource.ALL)
                            focusSearch = true
                            navController.navigateToTab(Destination.SEARCH)
                        },
                        onBiliCatalog = { catalogQuery = "" },
                        onLibrary = { tab ->
                            libraryTab = tab
                            libraryViewModel.select(null)
                            navController.navigateToTab(Destination.LIBRARY)
                        },
                        onOpenSettings = { navController.navigate(Destination.SETTINGS.route) },
                        onRetry = homeViewModel::refreshFeatured,
                    )
                }

                composable(Destination.SEARCH.route) {
                    val state by searchViewModel.uiState.collectAsStateWithLifecycle()
                    val searchState by searchViewModel.searchState.collectAsStateWithLifecycle()
                    val bili by searchViewModel.biliState.collectAsStateWithLifecycle()

                    SearchScreen(
                        bookmarkActions = BookmarkActions(searchViewModel::openBookmark, searchViewModel::updateBookmark),
                        findVersions = onlineVersions,
                        inspect = searchViewModel.audioInspector::inspect,
                        state = state,
                        searchState = searchState,
                        bili = bili,
                        onBiliPage = searchViewModel::loadMoreBili,
                        resolveShort = searchViewModel::resolveShortLink,
                        onSaveCollection = { name, tracks -> collection = name to tracks },
                        onPlayChecked = { track, queue ->
                            searchViewModel.onResultPlayed()
                            playerViewModel.play(track, queue)
                        },
                        downloadStates = downloadStates,
                        favorites = favoriteIds,
                        recommendations = home.featuredTracks,
                        requestFocus = focusSearch,
                        onFocusHandled = { focusSearch = false },
                        currentId = playerState.currentTrack?.id,
                        playing = playerState.isPlaying,
                        onFavorite = playerViewModel::toggleFavorite,
                        onAdd = { adding = it },
                        onQueryChange = searchViewModel::onQueryChange,
                        onClearQuery = searchViewModel::clearQuery,
                        onSourceChange = searchViewModel::onSourceChange,
                        onRequestLocalPermission = { permissionLauncher.launch(AudioPermission.required()) },
                        onPlay = { track, queue ->
                            searchViewModel.onResultPlayed()
                            if (track.id ==
                                playerState.currentTrack?.id
                            ) {
                                playerViewModel.togglePlayPause()
                            } else {
                                playerViewModel.play(track, queue)
                            }
                        },
                        onBiliCatalog = { catalogQuery = state.query },
                        onHistorySelected = searchViewModel::onQueryChange,
                        onClearHistory = searchViewModel::clearHistory,
                        onLoadMore = searchViewModel::loadMore,
                        onRetry = searchViewModel::retry,
                    )
                }

                composable(Destination.LIBRARY.route) {
                    val state by libraryViewModel.uiState.collectAsStateWithLifecycle()

                    LibraryScreen(
                        state = state,
                        inspect = searchViewModel.audioInspector::inspect,
                        findVersions = onlineVersions,
                        onSaveCollection = { name, tracks -> collection = name to tracks },
                        tab = libraryTab,
                        onTabChange = { libraryTab = it },
                        onClearFinished = libraryViewModel::clearFinished,
                        currentId = playerState.currentTrack?.id,
                        playing = playerState.isPlaying,
                        onToggle = playerViewModel::togglePlayPause,
                        onPlay = { track, queue -> playerViewModel.play(track, queue) },
                        localCount = home.localTrackCount,
                        onLocal = openLocal,
                        onSelect = libraryViewModel::select,
                        onCreatePlaylist = { libraryViewModel.createPlaylist(it) },
                        onDeletePlaylist = libraryViewModel::deletePlaylist,
                        onDeleteDownload = playerViewModel::deleteDownload,
                        onAdd = { adding = it },
                        onMove = libraryViewModel::move,
                        onRemove = libraryViewModel::remove,
                    )
                }

                composable(Destination.PLAYER.route) {
                    val lyricsModel: LyricsViewModel = hiltViewModel()
                    val lyrics by lyricsModel.lyrics.collectAsStateWithLifecycle()
                    PlayerScreen(
                        onAlternate = findVersion,
                        traffic = playerViewModel.traffic,
                        timer = playerViewModel.timer,
                        lyrics = lyrics,
                        onLyrics = lyricsModel::show,
                        onSeekLine = playerViewModel::seekToLine,
                        onPickLyrics = rememberLyricsPicker(playerState.currentTrack, lyricsModel),
                        playerState = playerState,
                        onCollapse = { navController.popBackStack() },
                        onDiscover = { navController.navigateToTab(Destination.HOME) },
                        positionMs = { playback.value.positionMs },
                        downloadState = playerState.currentTrack?.let { downloadStates[it.id] },
                        isFavorite = playerState.currentTrack?.let { favoriteIds.contains(it.id) } == true,
                        onPlayPause = playerViewModel::togglePlayPause,
                        onNext = playerViewModel::skipNext,
                        onPrevious = playerViewModel::skipPrevious,
                        onSeekToFraction = playerViewModel::seekToFraction,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeatMode,
                        onToggleFavorite = playerViewModel::toggleFavorite,
                        onDownload = { track ->
                            if (Build.VERSION.SDK_INT >= 33 &&
                                !notificationAsked &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationAsked = true
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            playerViewModel.download(track)
                        },
                        onAdd = { adding = it },
                        onCancel = playerViewModel::cancelDownload,
                        onRemove = playerViewModel::removeQueueItem,
                        onDeleteDownload = playerViewModel::deleteDownload,
                        onQueueItemSelected = playerViewModel::playQueueItem,
                    )
                }

                composable(Destination.SETTINGS.route) {
                    val settingsViewModel: SettingsViewModel = hiltViewModel()
                    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

                    val checks by settingsViewModel.checks.collectAsStateWithLifecycle()
                    SettingsScreen(
                        settings = settings,
                        checks = checks,
                        traffic = playerViewModel.traffic,
                        onInspect = settingsViewModel::inspect,
                        onPlaySample = { track -> playerViewModel.play(track, listOf(track)) },
                        onImport = onImport,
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
private fun SharedSearch(shared: String?, search: (String) -> Unit) {
    LaunchedEffect(shared) { shared?.let(search) }
}

@Composable
private fun rememberLyricsPicker(track: Track?, model: LyricsViewModel): (Track) -> Unit {
    var importing by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && track != null && track.id == importing) model.importFile(track, uri)
        importing = null
    }
    return { current ->
        importing = current.id
        picker.launch(arrayOf("text/*", "application/octet-stream", "application/x-subrip", "application/x-lrc"))
    }
}

@Composable
private fun versionPicker(
    playerState: com.example.freemusic.domain.model.PlayerState,
    searchViewModel: SearchViewModel,
    playerViewModel: PlayerViewModel,
    openSearch: () -> Unit,
): (Alternate) -> Unit {
    val context = LocalContext.current
    var replacing by remember(playerState.currentTrack?.id) { mutableStateOf<Alternate?>(null) }
    val findVersion: (Alternate) -> Unit = { request ->
        if (request.originalId == playerState.currentTrack?.id) replacing = request
    }
    val current = playerState.currentTrack
    val request = replacing
    if (request != null && current != null && request.originalId == current.id) {
        VersionSheet(
            track = current,
            excluded = playerState.queue.mapTo(mutableSetOf()) { it.id },
            find = { queued -> searchViewModel.versions.find(current, queued, AudioPermission.isGranted(context)) },
            choose = { playerViewModel.replaceCurrent(current.id, it) },
            search = {
                searchViewModel.onSourceChange(request.source)
                searchViewModel.onQueryChange(request.query)
                openSearch()
            },
            dismiss = { replacing = null },
        )
    }
    return findVersion
}

@Composable
private fun SnackbarMessages(
    message: UiMessage?,
    hostState: SnackbarHostState,
    findVersion: (Alternate) -> Unit = {},
    onConsumed: () -> Unit,
) {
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
        if (result == SnackbarResult.ActionPerformed) {
            current.action?.invoke()
            current.alternate?.let(findVersion)
        }
        onConsumed()
    }
}

private fun NavHostController.showPlayer() {
    navigate(Destination.PLAYER.route) { launchSingleTop = true }
}

private fun NavHostController.navigateToTab(destination: Destination) {
    navigate(destination.route) {
        launchSingleTop = true
        restoreState = true
        popUpTo(graph.startDestinationId) { saveState = true }
    }
}

@Composable
internal fun AppNavigationBar(currentDestination: Destination?, onSelect: (Destination) -> Unit) {
    val palette = LocalAppPalette.current
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider(color = palette.outline, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Destination.bottomBarItems.forEach { destination ->
                val selected = currentDestination == destination
                val color by animateColorAsState(
                    if (selected) palette.accent else palette.textSecondary,
                    animationSpec = tween(180),
                    label = "tab",
                )
                Column(
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(destination) })
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                ) {
                    Icon(destination.icon, null, Modifier.size(24.dp), tint = color)
                    Text(stringResource(destination.labelRes), color = color, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun Modifier.windowBackground(fullPlayer: Boolean, track: Track?): Modifier {
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.background
    val view = LocalView.current
    SideEffect {
        (context as? Activity)?.let { activity ->
            val light = !fullPlayer && background.luminance() > 0.5f
            WindowCompat.getInsetsController(activity.window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }
    return if (fullPlayer) background(playerBackground(track)) else background(background)
}
