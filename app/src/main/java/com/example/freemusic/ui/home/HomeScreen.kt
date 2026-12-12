package com.example.freemusic.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.freemusic.R
import com.example.freemusic.domain.model.PlayerState
import com.example.freemusic.domain.model.Track
import com.example.freemusic.domain.model.toDurationText
import com.example.freemusic.ui.components.AlbumImage
import com.example.freemusic.ui.components.ArtworkCover
import com.example.freemusic.ui.components.BiliCollectionEntry
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.MusicIcons
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.TrackRow
import com.example.freemusic.ui.library.LibraryTab
import com.example.freemusic.ui.theme.LocalAppPalette
import com.example.freemusic.ui.toMessageRes
import com.example.freemusic.ui.util.isCompactWidth

@Composable
fun HomeScreen(
    state: HomeUiState,
    player: PlayerState,
    favorites: Set<String>,
    offline: List<Track>,
    onPlay: (Track, List<Track>) -> Unit,
    onToggle: () -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLocal: () -> Unit = onOpenSearch,
    onLibrary: (LibraryTab) -> Unit = {},
    onBiliCatalog: () -> Unit = {},
    positionMs: () -> Long = { player.positionMs },
) {
    val palette = LocalAppPalette.current
    val recommendations = state.featuredTracks
    val queue = recommendations.ifEmpty { offline.ifEmpty { state.localTracks } }
    val current = player.currentTrack
    val recent = state.recentTracks.filter { !it.isLocal || state.localPermissionGranted }
    ResponsiveLazyColumn(
        gradient = Brush.verticalGradient(listOf(palette.backgroundGlow, MaterialTheme.colorScheme.background)),
        modifier = modifier,
        listModifier = Modifier.testTag("home-list"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        item("heading") { DiscoveryHeader(onOpenSearch, onOpenSettings) }
        item("banner") {
            FeaturedCarousel(state, player, queue, offline, onToggle, onPlay, onOpenLocal, positionMs)
        }
        item("shortcuts") {
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceAround) {
                Shortcut(R.string.home_lists, MusicIcons.LibraryMusic) { onLibrary(LibraryTab.PLAYLISTS) }
                Shortcut(R.string.home_liked, Icons.Default.Favorite) { onLibrary(LibraryTab.FAVORITES) }
                Shortcut(R.string.home_local, MusicIcons.Headphones, onOpenLocal)
                Shortcut(R.string.home_saved, MusicIcons.Download) { onLibrary(LibraryTab.OFFLINE) }
            }
        }
        item("bili-catalog") { BiliCollectionEntry(onBiliCatalog) }
        if (recommendations.isEmpty()) {
            item("status") { RecommendationStatus(state, onRetry) }
        }
        if (recent.isNotEmpty()) {
            item("recent") {
                RecentRow(recent, current, onPlay, onToggle)
            }
        }
        val sections = listOf(
            R.string.home_section_featured to recommendations,
            R.string.home_section_local to state.localTracks.take(4),
        )
        sections.forEach { (title, tracks) ->
            if (tracks.isNotEmpty()) {
                item("section-$title") {
                    when (title) {
                        R.string.home_section_local -> TrackHeading(title, R.string.show_all, onOpenLocal)
                        else -> TrackHeading(title) { onPlay(tracks.first(), tracks) }
                    }
                }
                items(tracks, key = { "$title-${it.id}" }, contentType = { "song" }) { track ->
                    TrackRow(
                        track = track,
                        favorite = track.id in favorites,
                        showPlatform = track.isNetease,
                        isCurrent = track.id == current?.id,
                        isPlaying = player.isPlaying,
                        onPlay = { if (track.id == current?.id) onToggle() else onPlay(track, tracks) },
                        onFavorite = onFavorite,
                        onAddToPlaylist = onAddToPlaylist,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoveryHeader(onSearch: () -> Unit, onSettings: () -> Unit) {
    val palette = LocalAppPalette.current
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.home_discover), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.width(14.dp))
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.open_search),
                onClick = onSearch,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.fillMaxWidth().background(palette.surfaceMuted, CircleShape).padding(horizontal = 13.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, stringResource(R.string.open_search), Modifier.size(19.dp), tint = palette.textSecondary)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(if (isCompactWidth(360)) R.string.open_search else R.string.home_prompt),
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings_open)) }
    }
}

@Composable
private fun Banner(
    track: Track?,
    label: String,
    title: String,
    subtitle: String,
    button: String,
    buttonIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val small = isCompactWidth(360)
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = button, onClick = onClick)) {
        AlbumImage(track, Modifier.matchParentSize())
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0f to Color(0xCE160F20), 0.46f to Color(0x97160F20), 0.78f to Color.Transparent),
            ),
        )
        Column(Modifier.fillMaxWidth(if (track == null) 0.82f else 0.72f).padding(start = 18.dp, top = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(MusicIcons.Wave, null, Modifier.size(16.dp), tint = Color.White)
                Spacer(Modifier.width(5.dp))
                Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(7.dp))
            Text(
                title,
                color = Color.White,
                fontSize = if (small) 21.sp else 24.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 31.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(15.dp))
            Row(
                Modifier.background(Color.White, CircleShape).padding(start = 11.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(buttonIcon, null, Modifier.size(17.dp), tint = Color(0xFFD82736))
                Spacer(Modifier.width(4.dp))
                Text(button, color = Color(0xFF222228), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            }
        }
        overlay()
    }
}

@Composable
private fun BoxScope.PagerDots(page: Int, count: Int) {
    Row(
        Modifier.align(Alignment.BottomEnd).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(count) { i ->
            Box(Modifier.size(if (page == i) 13.dp else 5.dp, 5.dp).background(Color.White.copy(if (page == i) 1f else 0.55f), CircleShape))
        }
    }
}

@Composable
private fun BoxScope.ElapsedTime(position: () -> Long, duration: Long) {
    Text(
        "${position().toDurationText()} / ${duration.toDurationText()}",
        Modifier.align(Alignment.TopEnd).padding(12.dp).background(Color(0x80000000), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun Shortcut(label: Int, icon: ImageVector, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(44.dp).background(colors.primary.copy(alpha = 0.095f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = colors.primary)
        }
        Text(stringResource(label), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun TrackHeading(title: Int, action: Int = R.string.home_featured_play, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = onClick) {
            if (action == R.string.home_featured_play) Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
            Text(stringResource(action), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun RecommendationStatus(state: HomeUiState, onRetry: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (state.isLoadingFeatured) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        val message = if (state.isLoadingFeatured) R.string.home_hero_loading else state.error?.toMessageRes() ?: R.string.home_empty
        Text(
            stringResource(message),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalAppPalette.current.textSecondary,
        )
        if (!state.isLoadingFeatured) TextButton(onClick = onRetry) { Text(stringResource(R.string.error_retry)) }
    }
}

@Composable
private fun RecentRow(recent: List<Track>, current: Track?, onPlay: (Track, List<Track>) -> Unit, onToggle: () -> Unit) {
    TrackHeading(R.string.home_section_recent) { onPlay(recent.first(), recent) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(recent, key = { it.id }) { track ->
            Column(
                Modifier.width(96.dp).clip(RoundedCornerShape(10.dp)).clickable {
                    if (track.id == current?.id) onToggle() else onPlay(track, recent)
                },
            ) {
                ArtworkCover(track, 96.dp, 10.dp)
                Text(
                    track.title,
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FeaturedCarousel(
    state: HomeUiState,
    player: PlayerState,
    queue: List<Track>,
    offline: List<Track>,
    onToggle: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onOpenLocal: () -> Unit,
    positionMs: () -> Long,
) {
    val current = player.currentTrack
    val banners = remember(current, queue) {
        (listOfNotNull(current) + queue.take(3)).distinctBy { it.id }.take(3)
    }
    if (banners.isNotEmpty()) {
        key(banners.first().id) {
            val pager = rememberPagerState { banners.size }
            HorizontalPager(pager, pageSpacing = 12.dp, modifier = Modifier.testTag("featured-pager")) { page ->
                val track = banners[page]
                val resume = track.id == current?.id
                val action = when {
                    resume && player.isPlaying -> R.string.player_pause
                    resume -> R.string.home_resume
                    else -> R.string.home_listen
                }
                Banner(
                    track = track,
                    label = stringResource(bannerLabel(track, resume, player, offline)),
                    title = track.title,
                    subtitle = track.artist,
                    button = stringResource(action),
                    buttonIcon = if (resume && player.isPlaying) MusicIcons.Pause else Icons.Default.PlayArrow,
                    onClick = { if (resume) onToggle() else onPlay(track, queue) },
                    modifier = if (page == pager.currentPage) Modifier.testTag("home-play") else Modifier,
                ) {
                    if (banners.size > 1) PagerDots(page, banners.size)
                    if (resume) ElapsedTime(positionMs, player.durationMs.takeIf { it > 0L } ?: track.durationMs)
                }
            }
        }
    } else if (!state.localPermissionGranted) {
        Banner(
            track = null,
            label = stringResource(R.string.home_section_local),
            title = stringResource(R.string.home_local_title),
            subtitle = stringResource(R.string.home_local_subtitle),
            button = stringResource(R.string.permission_local_action),
            buttonIcon = MusicIcons.Headphones,
            onClick = onOpenLocal,
        )
    } else if (state.localTrackCount == 0 && !state.isLoadingFeatured) {
        EmptyStateCard(stringResource(R.string.home_local_empty), stringResource(R.string.home_local_empty_hint))
    }
}

private fun bannerLabel(track: Track, resume: Boolean, player: PlayerState, offline: List<Track>): Int = when {
    resume && player.isPlaying -> R.string.home_playing
    resume -> R.string.home_last
    track.isLocal -> R.string.home_section_local
    track.isNetease -> R.string.home_cloud_chart
    track in offline -> R.string.player_source_downloaded
    else -> R.string.home_hero_badge
}
