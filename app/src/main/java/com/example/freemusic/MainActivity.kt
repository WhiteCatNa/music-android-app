package com.example.freemusic

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.freemusic.data.OfflineDownloadManager
import com.example.freemusic.data.SharedPrefsDownloadRegistry
import com.example.freemusic.data.SharedPrefsLibraryStorage
import com.example.freemusic.data.SampleMusicRepository
import com.example.freemusic.data.SharedPrefsLibraryRepository
import com.example.freemusic.domain.DownloadPolicy
import com.example.freemusic.domain.SearchState
import com.example.freemusic.domain.Track
import com.example.freemusic.player.AppPlayerController
import com.example.freemusic.search.SearchController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FreeMusicApp() }
    }
}

@Composable
fun FreeMusicApp() {
    val context = LocalContext.current
    val musicRepository = remember { SampleMusicRepository() }
    val libraryRepository = remember { SharedPrefsLibraryRepository(SharedPrefsLibraryStorage(context)) }
    val downloadRegistry = remember { SharedPrefsDownloadRegistry(context) }
    val searchController = remember { SearchController(musicRepository) }
    val downloader = remember { OfflineDownloadManager(context, downloadRegistry) }
    val playerController = remember { AppPlayerController(context, downloadRegistry) }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf(libraryRepository.getFavoriteIds()) }
    var playlists by remember { mutableStateOf(libraryRepository.getPlaylists()) }
    val playerState by playerController.playerState.collectAsState()
    val navController = rememberNavController()

    LaunchedEffect(Unit) { tracks = musicRepository.getFeaturedTracks() }
    DisposableEffect(Unit) { onDispose { playerController.release() } }

    MaterialTheme(colorScheme = darkColors()) {
        Scaffold(
            bottomBar = {
                Column {
                    playerState.currentTrack?.let {
                        MiniPlayer(it, playerState.isPlaying, playerController)
                    }
                    BottomAppBar(containerColor = Color(0xFF121212)) {
                        NavItem("首页", Icons.Default.Home) { navController.navigate("home") }
                        NavItem("搜索", Icons.Default.Search) { navController.navigate("search") }
                        NavItem("资料库", Icons.Default.LibraryMusic) { navController.navigate("library") }
                        NavItem("播放", Icons.Default.MusicNote) { navController.navigate("player") }
                    }
                }
            }
        ) { padding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                color = Color(0xFF0B0B0B)
            ) {
                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            tracks = tracks,
                            favoriteIds = favoriteIds,
                            onPlay = { playerController.play(it, tracks) },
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
                            allTracks = tracks,
                            onPlay = { result -> playerController.play(result, tracks) }
                        )
                    }
                    composable("library") {
                        LibraryScreen(
                            tracks = tracks.filter { favoriteIds.contains(it.id) },
                            playlists = playlists.map { playlist ->
                                playlist.name to tracks.filter { track -> playlist.trackIds.contains(track.id) }
                            },
                            onPlay = { playerController.play(it, tracks) },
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
private fun RowScope.NavItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun HomeScreen(
    tracks: List<Track>,
    favoriteIds: Set<String>,
    onPlay: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: (Track) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1D3B2A), Color(0xFF0B0B0B)))
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("晚上好", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("来自免费授权曲库的今日推荐", color = Color(0xFFB3B3B3))
        }
        item { SectionTitle("热门歌曲") }
        items(tracks) { track ->
            TrackRow(
                track = track,
                favorite = favoriteIds.contains(track.id),
                onPlay = onPlay,
                onFavorite = onFavorite,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = onDownload
            )
        }
    }
}

@Composable
fun SearchScreen(searchController: SearchController, allTracks: List<Track>, onPlay: (Track) -> Unit) {
    var query by remember { mutableStateOf("") }
    var searchState by remember { mutableStateOf<SearchState>(SearchState.Results(allTracks)) }
    LaunchedEffect(query, allTracks) {
        searchState = if (query.isBlank()) {
            SearchState.Results(allTracks)
        } else {
            searchController.search(query)
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("搜索", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("歌曲、艺人或专辑") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "搜索") }
            )
        }
        when (val state = searchState) {
            is SearchState.Empty -> item { Text("没有找到结果", color = Color(0xFFB3B3B3)) }
            is SearchState.Results -> items(state.tracks) { SearchResultRow(it, onPlay) }
            SearchState.Idle, SearchState.Loading -> item { Text("正在搜索...", color = Color(0xFFB3B3B3)) }
        }
    }
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    playlists: List<Pair<String, List<Track>>>,
    onPlay: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit
) {
    var playlistName by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("资料库", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("收藏和本地歌单会保存在设备上", color = Color(0xFFB3B3B3))
        }
        item {
            TextField(
                value = playlistName,
                onValueChange = { playlistName = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("输入新歌单名称") }
            )
        }
        item {
            ActionChip(
                label = "新建歌单",
                icon = Icons.Default.PlaylistAdd,
                enabled = playlistName.isNotBlank(),
                onClick = {
                    onCreatePlaylist(playlistName.trim())
                    playlistName = ""
                }
            )
        }
        item { SectionTitle("歌单") }
        items(playlists) { (name, playlistTracks) ->
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold)
                Text("${playlistTracks.size} 首歌曲", color = Color(0xFFB3B3B3))
            }
        }
        item { SectionTitle("已收藏歌曲") }
        if (tracks.isEmpty()) {
            item { Text("还没有收藏歌曲", color = Color(0xFFB3B3B3)) }
        } else {
            items(tracks) { SearchResultRow(it, onPlay) }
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1D3B2A), Color(0xFF0B0B0B))))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (track == null) {
            Text("还没有播放歌曲", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("从首页或搜索选择一首免费授权歌曲", color = Color(0xFFB3B3B3))
            return@Column
        }
        Box(
            modifier = Modifier
                .size(260.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1DB954), Color(0xFF3A7BD5)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(96.dp), tint = Color.White)
        }
        Spacer(Modifier.height(24.dp))
        Text(track.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(track.artist, color = Color(0xFFB3B3B3))
        Spacer(Modifier.height(8.dp))
        Text(track.licenseName, color = Color(0xFFB3B3B3), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { controller.skipPrevious() }) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "上一首", modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = { if (playing) controller.pause() else controller.resume() }) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "播放暂停", modifier = Modifier.size(48.dp))
            }
            IconButton(onClick = { controller.skipNext() }) {
                Icon(Icons.Default.SkipNext, contentDescription = "下一首", modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        ButtonLikeDownload(track, onDownload)
    }
}

@Composable
private fun ButtonLikeDownload(track: Track, onDownload: (Track) -> Unit) {
    ActionChip(
        label = if (DownloadPolicy.canDownload(track)) "授权下载" else "该曲目不允许离线",
        icon = Icons.Default.Download,
        enabled = DownloadPolicy.canDownload(track),
        onClick = { onDownload(track) }
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

@Composable
private fun TrackRow(
    track: Track,
    favorite: Boolean,
    onPlay: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: (Track) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .clickable { onPlay(track) }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumDot()
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text("${track.artist} · ${track.licenseName}", maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFFB3B3B3))
            }
            IconButton(onClick = { onFavorite(track) }) {
                Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "收藏")
            }
            IconButton(onClick = { onAddToPlaylist(track) }) {
                Icon(Icons.Default.PlaylistAdd, contentDescription = "加入歌单")
            }
            IconButton(enabled = DownloadPolicy.canDownload(track), onClick = { onDownload(track) }) {
                Icon(Icons.Default.Download, contentDescription = "授权下载")
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) Color(0xFF1DB954) else Color(0xFF333333)
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(label, color = Color.White)
        }
    }
}

@Composable
private fun SearchResultRow(track: Track, onPlay: (Track) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay(track) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumDot()
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Color(0xFFB3B3B3), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(track.durationText, color = Color(0xFFB3B3B3))
    }
}

@Composable
private fun MiniPlayer(track: Track, playing: Boolean, controller: AppPlayerController) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF23442F))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumDot()
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Color(0xFFB3B3B3), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { controller.skipPrevious() }) {
            Icon(Icons.Default.SkipPrevious, contentDescription = "上一首")
        }
        IconButton(onClick = { if (playing) controller.pause() else controller.resume() }) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "播放暂停")
        }
        IconButton(onClick = { controller.skipNext() }) {
            Icon(Icons.Default.SkipNext, contentDescription = "下一首")
        }
    }
}

@Composable
private fun AlbumDot() {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1DB954), Color(0xFF3A7BD5)))),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(Color(0xFF0B0B0B))
        )
    }
}

private fun darkColors() = androidx.compose.material3.darkColorScheme(
    primary = Color(0xFF1DB954),
    background = Color(0xFF0B0B0B),
    surface = Color(0xFF121212),
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White
)
