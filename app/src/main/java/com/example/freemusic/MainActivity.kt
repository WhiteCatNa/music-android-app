package com.example.freemusic

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.example.freemusic.data.LocalMusicRepository
import com.example.freemusic.data.OfflineDownloadManager
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.SharedPrefsDownloadRegistry
import com.example.freemusic.data.SharedPrefsLibraryRepository
import com.example.freemusic.data.SharedPrefsLibraryStorage
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.SearchState
import com.example.freemusic.domain.Track
import com.example.freemusic.player.AppPlayerController
import com.example.freemusic.search.SearchController
import com.example.freemusic.search.SearchSource
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FreeMusicApp() }
    }
}

private data class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private object AppColors {
    val Background = Color(0xFF0D111A)
    val BackgroundGlow = Color(0xFF111827)
    val Surface = Color(0xFF1A1D2E)
    val SurfaceElevated = Color(0xFF22263A)
    val SurfaceMuted = Color(0xFF2B3046)
    val Chrome = Color(0xFF0D111A)
    val AccentMint = Color(0xFF5EEAD4)
    val AccentPink = Color(0xFFF472B6)
    val AccentSky = Color(0xFF7BDBFF)
    val AccentGold = Color(0xFFFFD36E)
    val TextSecondary = Color.LightGray
    val Outline = Color(0xFF343A55)
}

@Composable
fun FreeMusicApp() {
    val context = LocalContext.current
    val musicRepository = remember { SampleMusicRepository() }
    val localMusicRepository = remember { LocalMusicRepository(context) }
    val libraryRepository = remember { SharedPrefsLibraryRepository(SharedPrefsLibraryStorage(context)) }
    val downloadRegistry = remember { SharedPrefsDownloadRegistry(context) }
    val searchController = remember { SearchController(musicRepository, localMusicRepository) }
    val downloader = remember { OfflineDownloadManager(context, downloadRegistry) }
    val playerController = remember { AppPlayerController(context, downloadRegistry) }
    var featuredTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf(libraryRepository.getFavoriteIds()) }
    var playlists by remember { mutableStateOf(libraryRepository.getPlaylists()) }
    var localPermissionGranted by remember { mutableStateOf(hasLocalMusicPermission(context)) }
    val playerState by playerController.playerState.collectAsState()
    val navController = rememberNavController()
    val currentBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStack?.destination?.route
    val allTracks = remember(featuredTracks, localTracks) { featuredTracks + localTracks }
    val destinations = remember {
        listOf(
            AppDestination("home", "首页", Icons.Default.Home),
            AppDestination("search", "搜索", Icons.Default.Search),
            AppDestination("library", "资料库", Icons.Default.LibraryMusic),
            AppDestination("player", "播放", Icons.Default.MusicNote)
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        localPermissionGranted = result.values.all { it }
    }

    LaunchedEffect(Unit) {
        featuredTracks = musicRepository.getFeaturedTracks()
    }
    LaunchedEffect(localPermissionGranted) {
        localTracks = if (localPermissionGranted) {
            localMusicRepository.getRecentTracks()
        } else {
            emptyList()
        }
    }
    DisposableEffect(Unit) { onDispose { playerController.release() } }

    MaterialTheme(colorScheme = darkColors()) {
        Scaffold(
            containerColor = AppColors.Background,
            bottomBar = {
                Column {
                    playerState.currentTrack?.let {
                        MiniPlayer(it, playerState.isPlaying, playerController)
                    }
                    NavigationBar(
                        containerColor = AppColors.Chrome,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { destination ->
                            NavItem(
                                label = destination.label,
                                icon = destination.icon,
                                selected = currentRoute == destination.route,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        launchSingleTop = true
                                        restoreState = true
                                        popUpTo(navController.graph.startDestinationId) {
                                            saveState = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                color = AppColors.Background
            ) {
                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            featuredTracks = featuredTracks,
                            localTracks = localTracks,
                            localPermissionGranted = localPermissionGranted,
                            favoriteIds = favoriteIds,
                            currentTrackId = playerState.currentTrack?.id,
                            isPlaying = playerState.isPlaying,
                            onRequestLocalPermission = {
                                permissionLauncher.launch(requiredAudioPermissions())
                            },
                            onPlayOnline = { track -> playerController.play(track, featuredTracks) },
                            onPlayLocal = { track -> playerController.play(track, localTracks) },
                            onFavorite = {
                                libraryRepository.toggleFavorite(it)
                                favoriteIds = libraryRepository.getFavoriteIds()
                            },
                            onAddToPlaylist = {
                                val target = playlists.firstOrNull() ?: libraryRepository.createPlaylist("我的歌单")
                                libraryRepository.addToPlaylist(target.id, it)
                                playlists = libraryRepository.getPlaylists()
                            },
                            onDownload = { downloader.enqueue(it) }
                        )
                    }
                    composable("search") {
                        SearchScreen(
                            searchController = searchController,
                            featuredTracks = featuredTracks,
                            localTracks = localTracks,
                            localPermissionGranted = localPermissionGranted,
                            onRequestLocalPermission = {
                                permissionLauncher.launch(requiredAudioPermissions())
                            },
                            onPlay = { track, queue -> playerController.play(track, queue) }
                        )
                    }
                    composable("library") {
                        LibraryScreen(
                            tracks = allTracks.filter { favoriteIds.contains(it.id) },
                            playlists = playlists.map { playlist ->
                                playlist.name to allTracks.filter { track -> playlist.trackIds.contains(track.id) }
                            },
                            localTrackCount = localTracks.size,
                            onPlay = { playerController.play(it, allTracks) },
                            onCreatePlaylist = { name ->
                                libraryRepository.createPlaylist(name)
                                playlists = libraryRepository.getPlaylists()
                            }
                        )
                    }
                    composable("player") {
                        PlayerScreen(
                            track = playerState.currentTrack,
                            playing = playerState.isPlaying,
                            controller = playerController,
                            onDownload = { downloader.enqueue(it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val iconColor by animateColorAsState(
        targetValue = if (selected) Color.Black else AppColors.TextSecondary,
        animationSpec = tween(durationMillis = 260),
        label = "navIconColor"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) AppColors.AccentMint else AppColors.TextSecondary,
        animationSpec = tween(durationMillis = 260),
        label = "navLabelColor"
    )
    val selectedScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = tween(durationMillis = 260),
        label = "navScale"
    )

    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.scale(selectedScale)
            )
        },
        label = { Text(label, color = labelColor) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Color.Black,
            selectedTextColor = Color.White,
            unselectedIconColor = AppColors.TextSecondary,
            unselectedTextColor = AppColors.TextSecondary,
            indicatorColor = AppColors.AccentMint
        )
    )
}

@Composable
fun HomeScreen(
    featuredTracks: List<Track>,
    localTracks: List<Track>,
    localPermissionGranted: Boolean,
    favoriteIds: Set<String>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onRequestLocalPermission: () -> Unit,
    onPlayOnline: (Track) -> Unit,
    onPlayLocal: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: (Track) -> Unit
) {
    ResponsiveLazyColumn(
        gradient = Brush.verticalGradient(
            listOf(Color(0xFF171C34), AppColors.BackgroundGlow, AppColors.Background)
        ),
        listModifier = Modifier.testTag("home-list"),
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            HeroSection(
                featuredTrack = featuredTracks.firstOrNull(),
                localCount = localTracks.size,
                localPermissionGranted = localPermissionGranted
            )
        }
        item {
            StatsRow(
                firstLabel = "收藏歌曲",
                firstValue = favoriteIds.size.toString(),
                secondLabel = "本地曲库",
                secondValue = if (localPermissionGranted) localTracks.size.toString() else "--"
            )
        }
        if (!localPermissionGranted) {
            item {
                PermissionCard(
                    title = "解锁本地音乐搜索",
                    body = "授权后就能在搜索页直接查设备里的音频文件，也能加入播放队列。",
                    buttonText = "开启本地曲库",
                    onClick = onRequestLocalPermission
                )
            }
        }
        item { SectionTitle("高光推荐", "偏二次元夜色氛围的在线播放列表") }
        itemsIndexed(featuredTracks) { index, track ->
            TrackRow(
                track = track,
                index = index,
                favorite = favoriteIds.contains(track.id),
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                onPlay = { onPlayOnline(track) },
                onFavorite = onFavorite,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = onDownload
            )
        }
        if (localPermissionGranted && localTracks.isNotEmpty()) {
            item { SectionTitle("本地曲库", "设备里最近添加的音乐，会直接走本地播放") }
            itemsIndexed(localTracks.take(4)) { index, track ->
                TrackRow(
                    track = track,
                    index = index + featuredTracks.size,
                    favorite = favoriteIds.contains(track.id),
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onPlay = { onPlayLocal(track) },
                    onFavorite = onFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                    onDownload = {}
                )
            }
        }
    }
}

@Composable
fun SearchScreen(
    searchController: SearchController,
    featuredTracks: List<Track>,
    localTracks: List<Track>,
    localPermissionGranted: Boolean,
    onRequestLocalPermission: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var source by remember { mutableStateOf(SearchSource.ALL) }
    var searchState by remember { mutableStateOf<SearchState>(SearchState.Results(featuredTracks + localTracks)) }
    val defaultTracks = remember(featuredTracks, localTracks, source, localPermissionGranted) {
        when (source) {
            SearchSource.ALL -> featuredTracks + localTracks
            SearchSource.ONLINE -> featuredTracks
            SearchSource.LOCAL -> if (localPermissionGranted) localTracks else emptyList()
        }
    }

    LaunchedEffect(query, source, featuredTracks, localTracks, localPermissionGranted) {
        searchState = if (query.isBlank()) {
            SearchState.Results(defaultTracks)
        } else {
            searchController.search(query, source, localPermissionGranted)
        }
    }

    ResponsiveLazyColumn(
        gradient = Brush.verticalGradient(
            listOf(Color(0xFF12172D), AppColors.BackgroundGlow, AppColors.Background)
        ),
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { SectionTitle("搜索", "在线授权曲库和你的本地音乐都能一起找") }
        item { SearchField(query = query, onValueChange = { query = it }) }
        item {
            SourceSelector(selected = source, onSelect = { source = it })
        }
        if ((source == SearchSource.ALL || source == SearchSource.LOCAL) && !localPermissionGranted) {
            item {
                PermissionCard(
                    title = "本地音乐还没授权",
                    body = "打开后就能搜手机里的歌，搜索结果会和在线内容并列展示。",
                    buttonText = "允许读取音频",
                    onClick = onRequestLocalPermission
                )
            }
        }
        when (val state = searchState) {
            is SearchState.Empty -> item {
                EmptyStateCard("没有找到结果", "换个关键词试试，或者切换到其他来源。")
            }

            is SearchState.Results -> {
                val queue = state.tracks
                items(queue) { track ->
                    SearchResultRow(track = track, onPlay = { onPlay(track, queue) })
                }
            }

            SearchState.Idle, SearchState.Loading -> item {
                EmptyStateCard("正在搜索...", "曲库和本地文件都在整理结果。")
            }
        }
    }
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    playlists: List<Pair<String, List<Track>>>,
    localTrackCount: Int,
    onPlay: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit
) {
    var playlistName by remember { mutableStateOf("") }

    ResponsiveLazyColumn(
        gradient = Brush.verticalGradient(
            listOf(Color(0xFF10172D), AppColors.BackgroundGlow, AppColors.Background)
        ),
        modifier = Modifier.imePadding(),
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { SectionTitle("资料库", "收藏、歌单和本地曲库状态都在这里") }
        item {
            StatsRow(
                firstLabel = "已收藏",
                firstValue = tracks.size.toString(),
                secondLabel = "本地音频",
                secondValue = localTrackCount.toString()
            )
        }
        item {
            SearchField(
                query = playlistName,
                onValueChange = { playlistName = it },
                placeholder = "输入新歌单名称",
                leadingIcon = Icons.AutoMirrored.Filled.PlaylistAdd
            )
        }
        item {
            Button(
                onClick = {
                    onCreatePlaylist(playlistName.trim())
                    playlistName = ""
                },
                enabled = playlistName.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.AccentPink,
                    contentColor = Color.Black
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("新建歌单")
            }
        }
        item { SectionTitle("歌单", "你自己的收藏编排和夜间循环") }
        items(playlists) { (name, playlistTracks) ->
            PlaylistRow(name = name, trackCount = playlistTracks.size)
        }
        item { SectionTitle("已收藏歌曲", "在线和本地音乐都会一起保留") }
        if (tracks.isEmpty()) {
            item { EmptyStateCard("还没有收藏歌曲", "在首页或搜索页点一下心形，就会出现在这里。") }
        } else {
            items(tracks) { SearchResultRow(it, onPlay = { onPlay(it) }) }
        }
    }
}

@Composable
fun PlayerScreen(
    track: Track?,
    playing: Boolean,
    controller: AppPlayerController,
    onDownload: (Track) -> Unit
) {
    val coverSize = responsiveCoverSize()

    ResponsiveLazyColumn(
        gradient = Brush.verticalGradient(
            listOf(Color(0xFF181D3A), Color(0xFF12152A), AppColors.Background)
        ),
        contentPadding = PaddingValues(top = 32.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (track == null) {
            item { EmptyStateCard("还没有播放歌曲", "从首页或搜索选择一首音乐开始。") }
        } else {
            item { ArtworkCover(track = track, size = coverSize, cornerRadius = 30.dp) }
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(track.artist, color = AppColors.TextSecondary)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { MetaChip(if (isLocalTrack(track)) "本地音乐" else "在线授权", Icons.Default.Headphones) }
                    item { MetaChip(track.album, Icons.Default.LibraryMusic) }
                    item { MetaChip(track.durationText, Icons.Default.GraphicEq) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    IconButton(onClick = { controller.skipPrevious() }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "上一首", modifier = Modifier.size(38.dp))
                    }
                    IconButton(onClick = { if (playing) controller.pause() else controller.resume() }) {
                        PlayPauseButton(playing = playing, size = 82.dp)
                    }
                    IconButton(onClick = { controller.skipNext() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "下一首", modifier = Modifier.size(38.dp))
                    }
                }
            }
            item { ButtonLikeDownload(track, onDownload) }
        }
    }
}

@Composable
private fun HeroSection(featuredTrack: Track?, localCount: Int, localPermissionGranted: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("晚上好", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("霓虹二次元播放器 · 自适应布局", color = AppColors.TextSecondary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .neonBreathingBorder(cornerRadius = 28.dp)
                .padding(3.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0x4438D9FF), Color(0x44F472B6), Color(0x335EEAD4))
                            )
                        )
                        .padding(18.dp)
                ) {
                    BoxWithConstraints {
                        if (maxWidth < 300.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ArtworkCover(track = featuredTrack, size = 96.dp, cornerRadius = 22.dp)
                                HeroText(featuredTrack = featuredTrack, modifier = Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtworkCover(track = featuredTrack, size = 88.dp, cornerRadius = 22.dp)
                                Spacer(Modifier.width(16.dp))
                                HeroText(featuredTrack = featuredTrack, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { MetaChip("在线曲库", Icons.AutoMirrored.Filled.TrendingUp) }
                        item { MetaChip("本地 ${localCount.takeIf { it > 0 } ?: 24} 首", Icons.Default.FolderOpen) }
                        item { MetaChip("小屏自适应", Icons.Default.Equalizer) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsRow(
    firstLabel: String,
    firstValue: String,
    secondLabel: String,
    secondValue: String
) {
    val compact = LocalConfiguration.current.screenWidthDp < 360

    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                title = firstLabel,
                value = firstValue,
                modifier = Modifier.fillMaxWidth(),
                accent = listOf(AppColors.AccentMint, AppColors.AccentSky)
            )
            StatCard(
                title = secondLabel,
                value = secondValue,
                modifier = Modifier.fillMaxWidth(),
                accent = listOf(AppColors.AccentPink, AppColors.AccentGold)
            )
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                title = firstLabel,
                value = firstValue,
                modifier = Modifier.weight(1f),
                accent = listOf(AppColors.AccentMint, AppColors.AccentSky)
            )
            StatCard(
                title = secondLabel,
                value = secondValue,
                modifier = Modifier.weight(1f),
                accent = listOf(AppColors.AccentPink, AppColors.AccentGold)
            )
        }
    }
}

@Composable
private fun HeroText(featuredTrack: Track?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("夜间主推", color = AppColors.AccentGold, style = MaterialTheme.typography.labelLarge)
        Text(
            featuredTrack?.title ?: "正在整理推荐",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            featuredTrack?.artist ?: "自由授权精选",
            color = AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: List<Color>
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "statPressScale"
    )

    Card(
        modifier = modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {}
            ),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AppColors.Outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OverlapCircles(colors = accent)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(title, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun OverlapCircles(colors: List<Color>) {
    Canvas(modifier = Modifier.size(width = 42.dp, height = 28.dp)) {
        drawCircle(color = colors.first(), radius = 14.dp.toPx(), center = Offset(15.dp.toPx(), 14.dp.toPx()))
        drawCircle(color = colors.last(), radius = 14.dp.toPx(), center = Offset(27.dp.toPx(), 14.dp.toPx()))
    }
}

@Composable
private fun SectionTitle(text: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(subtitle, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SearchField(
    query: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "歌曲、艺人或专辑",
    leadingIcon: ImageVector = Icons.Default.Search
) {
    TextField(
        value = query,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(leadingIcon, contentDescription = null) },
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = AppColors.Surface,
            unfocusedContainerColor = AppColors.Surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedPlaceholderColor = AppColors.TextSecondary,
            unfocusedPlaceholderColor = AppColors.TextSecondary,
            focusedLeadingIconColor = AppColors.AccentMint,
            unfocusedLeadingIconColor = AppColors.TextSecondary
        )
    )
}

@Composable
private fun SourceSelector(selected: SearchSource, onSelect: (SearchSource) -> Unit) {
    val sources = SearchSource.entries.toTypedArray()
    val selectedIndex = sources.indexOf(selected).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.Outline, RoundedCornerShape(999.dp))
            .padding(4.dp)
            .testTag("source-tabs")
    ) {
        val tabWidth = maxWidth / sources.size
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = tween(durationMillis = 280),
            label = "sourceIndicator"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .size(width = tabWidth, height = 44.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Brush.horizontalGradient(listOf(AppColors.AccentMint, AppColors.AccentPink)))
        )
        Row(modifier = Modifier.fillMaxSize()) {
            sources.forEach { source ->
                val active = source == selected
                val textColor by animateColorAsState(
                    targetValue = if (active) Color.Black else Color.White,
                    animationSpec = tween(durationMillis = 220),
                    label = "sourceTextColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelect(source) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(sourceLabel(source), color = textColor, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, body: String, buttonText: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, AppColors.Outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(body, color = AppColors.TextSecondary)
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.AccentMint,
                    contentColor = Color.Black
                )
            ) {
                Text(buttonText)
            }
        }
    }
}

@Composable
private fun PlaylistRow(name: String, trackCount: Int) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AppColors.Outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(AppColors.AccentMint, AppColors.AccentPink, AppColors.AccentSky)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Color.Black)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold)
                Text("$trackCount 首歌曲", color = AppColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun EmptyStateCard(title: String, subtitle: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, AppColors.Outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun ButtonLikeDownload(track: Track, onDownload: (Track) -> Unit) {
    ActionChip(
        label = when {
            isLocalTrack(track) -> "本地音乐无需下载"
            DownloadPolicy.canDownload(track) -> "授权下载"
            else -> "该曲目不允许离线"
        },
        icon = Icons.Default.Download,
        enabled = DownloadPolicy.canDownload(track),
        onClick = { onDownload(track) }
    )
}

@Composable
private fun TrackRow(
    track: Track,
    index: Int,
    favorite: Boolean,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: (Track) -> Unit
) {
    val compact = LocalConfiguration.current.screenWidthDp < 420
    val artworkSize = if (compact) 58.dp else 66.dp
    val isCurrentTrack = currentTrackId == track.id
    var visible by remember(track.id) { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        delay((index * 70L).coerceAtMost(420L))
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 360)) +
            slideInVertically(animationSpec = tween(durationMillis = 360)) { it / 3 }
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, if (isLocalTrack(track)) AppColors.AccentSky.copy(alpha = 0.35f) else AppColors.Outline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("track-${track.id}")
        ) {
            Column(
                modifier = Modifier
                    .clickable { onPlay() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 0.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TrackGlyph(
                        track = track,
                        size = artworkSize,
                        isAnimating = isCurrentTrack && isPlaying
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = AppColors.TextSecondary)
                        Text(
                            if (isLocalTrack(track)) "本地音乐 · ${track.album}" else track.album,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = AppColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!compact) {
                        TrackActions(
                            track = track,
                            favorite = favorite,
                            onPlay = onPlay,
                            onFavorite = onFavorite,
                            onAddToPlaylist = onAddToPlaylist
                        )
                    }
                }
                if (compact) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TrackActions(
                            track = track,
                            favorite = favorite,
                            onPlay = onPlay,
                            onFavorite = onFavorite,
                            onAddToPlaylist = onAddToPlaylist
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackActions(
    track: Track,
    favorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LikeButton(track = track, favorite = favorite, onFavorite = onFavorite)
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "播放", tint = Color.White)
        }
        IconButton(onClick = { onAddToPlaylist(track) }) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "加入歌单")
        }
    }
}

@Composable
private fun LikeButton(track: Track, favorite: Boolean, onFavorite: (Track) -> Unit) {
    var pop by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pop) 1.3f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "likePop"
    )
    val tint by animateColorAsState(
        targetValue = if (favorite) AppColors.AccentPink else AppColors.AccentMint,
        animationSpec = tween(durationMillis = 220),
        label = "likeColor"
    )

    LaunchedEffect(pop) {
        if (pop) {
            delay(160)
            pop = false
        }
    }

    IconButton(
        onClick = {
            pop = true
            onFavorite(track)
        }
    ) {
        Icon(
            imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = "收藏",
            tint = tint,
            modifier = Modifier.scale(scale)
        )
    }
}

@Composable
private fun TrackGlyph(track: Track, size: Dp, isAnimating: Boolean) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(AppColors.AccentMint, AppColors.AccentPink)))
            .padding(3.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(15.dp))
                .background(AppColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            EqualizerGlyph(isAnimating = isAnimating, local = isLocalTrack(track))
        }
    }
}

@Composable
private fun EqualizerGlyph(isAnimating: Boolean, local: Boolean) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "equalizerPhase"
    )
    val color = if (local) AppColors.AccentGold else AppColors.AccentMint

    Canvas(modifier = Modifier.size(36.dp)) {
        val barWidth = 5.dp.toPx()
        val gap = 5.dp.toPx()
        val maxHeight = size.height * 0.88f
        val minHeight = size.height * 0.28f
        val totalWidth = barWidth * 4 + gap * 3
        val startX = (size.width - totalWidth) / 2f

        repeat(4) { index ->
            val wave = if (isAnimating) {
                ((sin(phase + index * 1.15f) + 1f) / 2f)
            } else {
                listOf(0.35f, 0.65f, 0.45f, 0.8f)[index]
            }
            val height = minHeight + (maxHeight - minHeight) * wave
            val left = startX + index * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(left, (size.height - height) / 2f),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )
        }
    }
}

@Composable
private fun ActionChip(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val contentColor = if (enabled) Color.Black else Color.White

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) AppColors.AccentMint else AppColors.SurfaceMuted
        ),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = contentColor)
            Spacer(Modifier.width(8.dp))
            Text(label, color = contentColor)
        }
    }
}

@Composable
private fun PlayPauseButton(playing: Boolean, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(AppColors.AccentMint, AppColors.AccentPink))),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(
            targetState = playing,
            animationSpec = tween(durationMillis = 220),
            label = "playPauseCrossfade"
        ) { isPlaying ->
            Icon(
                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "播放暂停",
                modifier = Modifier.size(size * 0.52f),
                tint = Color.Black
            )
        }
    }
}

@Composable
private fun PlaybackControls(
    playing: Boolean,
    compact: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (!compact) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "上一首")
            }
        }
        IconButton(onClick = onPlayPause) {
            PlayPauseButton(playing = playing, size = 46.dp)
        }
        if (!compact) {
            IconButton(onClick = onNext) {
                Icon(Icons.Default.SkipNext, contentDescription = "下一首")
            }
        }
    }
}

@Composable
private fun SearchResultRow(track: Track, onPlay: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (isLocalTrack(track)) AppColors.AccentSky.copy(alpha = 0.35f) else AppColors.Outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPlay() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkCover(track = track, size = 54.dp, cornerRadius = 16.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(track.artist, color = AppColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (isLocalTrack(track)) "本地音乐" else "在线授权",
                    color = if (isLocalTrack(track)) AppColors.AccentSky else AppColors.AccentPink,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Text(track.durationText, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun MiniPlayer(track: Track, playing: Boolean, controller: AppPlayerController) {
    val compact = LocalConfiguration.current.screenWidthDp < 380

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF18223E)),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkCover(track = track, size = 48.dp, cornerRadius = 14.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (isLocalTrack(track)) "${track.artist} · 本地音乐" else track.artist,
                    color = AppColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PlaybackControls(
                playing = playing,
                compact = compact,
                onPrevious = { controller.skipPrevious() },
                onPlayPause = { if (playing) controller.pause() else controller.resume() },
                onNext = { controller.skipNext() }
            )
        }
    }
}

@Composable
private fun MetaChip(text: String, icon: ImageVector) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x26FFFFFF))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = AppColors.TextSecondary)
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ArtworkCover(track: Track?, size: Dp, cornerRadius: Dp) {
    val fallbackIcon = if (track != null && isLocalTrack(track)) Icons.Default.FolderOpen else Icons.Default.MusicNote
    val fallbackTint = if (track != null && isLocalTrack(track)) AppColors.AccentGold else AppColors.AccentMint

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(AppColors.AccentMint, AppColors.AccentPink, AppColors.AccentSky)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.7f)
                .clip(CircleShape)
                .background(Color(0x660D111A)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                fallbackIcon,
                contentDescription = null,
                modifier = Modifier.size(size * 0.42f),
                tint = fallbackTint
            )
        }
        if (track?.artworkUrl?.isNotBlank() == true) {
            AsyncImage(
                model = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun ResponsiveLazyColumn(
    gradient: Brush,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    verticalArrangement: Arrangement.Vertical,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: LazyListScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradient),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = listModifier
                .widthIn(max = screenContentMaxWidth())
                .fillMaxSize()
                .padding(horizontal = screenHorizontalPadding()),
            contentPadding = contentPadding,
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}

private fun darkColors() = androidx.compose.material3.darkColorScheme(
    primary = AppColors.AccentMint,
    background = AppColors.Background,
    surface = AppColors.Surface,
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    secondary = AppColors.AccentPink,
    tertiary = AppColors.AccentSky,
    surfaceVariant = AppColors.SurfaceElevated,
    outline = AppColors.Outline
)

private fun requiredAudioPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun hasLocalMusicPermission(context: android.content.Context): Boolean =
    requiredAudioPermissions().all { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

private fun sourceLabel(source: SearchSource): String = when (source) {
    SearchSource.ALL -> "全部"
    SearchSource.ONLINE -> "在线"
    SearchSource.LOCAL -> "本地"
}

private fun isLocalTrack(track: Track): Boolean = track.id.startsWith("local-")

@Composable
private fun Modifier.neonBreathingBorder(cornerRadius: Dp): Modifier {
    val transition = rememberInfiniteTransition(label = "neonBorder")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "neonAlpha"
    )
    val strokeWidth by transition.animateFloat(
        initialValue = 1.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "neonStroke"
    )

    return drawBehind {
        val radius = cornerRadius.toPx()
        val outerStroke = strokeWidth.dp.toPx()
        val innerStroke = 1.dp.toPx()
        val outerBrush = Brush.linearGradient(
            colors = listOf(
                AppColors.AccentMint.copy(alpha = alpha),
                AppColors.AccentPink.copy(alpha = alpha),
                AppColors.AccentMint.copy(alpha = alpha * 0.7f)
            )
        )
        drawRoundRect(
            brush = outerBrush,
            topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
            size = Size(size.width - outerStroke, size.height - outerStroke),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = outerStroke)
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(AppColors.AccentPink, AppColors.AccentMint)),
            topLeft = Offset(8.dp.toPx(), 8.dp.toPx()),
            size = Size(size.width - 16.dp.toPx(), size.height - 16.dp.toPx()),
            cornerRadius = CornerRadius(radius * 0.82f, radius * 0.82f),
            style = Stroke(width = innerStroke)
        )
    }
}

@Composable
private fun screenHorizontalPadding(): Dp {
    val width = LocalConfiguration.current.screenWidthDp
    return when {
        width < 360 -> 14.dp
        width < 600 -> 20.dp
        width < 840 -> 28.dp
        else -> 32.dp
    }
}

@Composable
private fun screenContentMaxWidth(): Dp {
    val width = LocalConfiguration.current.screenWidthDp
    return when {
        width < 600 -> width.dp
        width < 900 -> 760.dp
        else -> 880.dp
    }
}

@Composable
private fun responsiveCoverSize(): Dp {
    val configuration = LocalConfiguration.current
    val width = configuration.screenWidthDp
    val widthTarget = when {
        width < 360 -> 220.dp
        width < 420 -> 260.dp
        width < 600 -> 300.dp
        else -> 360.dp
    }
    val heightLimit = (configuration.screenHeightDp * 0.44f).dp.coerceAtLeast(180.dp)
    return minOf(widthTarget, heightLimit)
}
