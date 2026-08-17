package com.example.freemusic.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.R
import com.example.freemusic.domain.model.Track
import com.example.freemusic.ui.components.ArtworkCover
import com.example.freemusic.ui.components.EmptyStateCard
import com.example.freemusic.ui.components.MetaChip
import com.example.freemusic.ui.components.PermissionCard
import com.example.freemusic.ui.components.ResponsiveLazyColumn
import com.example.freemusic.ui.components.SectionTitle
import com.example.freemusic.ui.components.StatsRow
import com.example.freemusic.ui.components.TrackRow
import com.example.freemusic.ui.components.neonBreathingBorder
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.util.isCompactWidth
import java.util.Calendar

@Composable
fun HomeScreen(
    state: HomeUiState,
    currentTrackId: String?,
    isPlaying: Boolean,
    onRequestLocalPermission: () -> Unit,
    onPlayOnline: (Track) -> Unit,
    onPlayLocal: (Track) -> Unit,
    onPlayRecent: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalNeonPalette.current

    ResponsiveLazyColumn(
        gradient =
        Brush.verticalGradient(
            listOf(Color(0xFF171C34), palette.backgroundGlow, MaterialTheme.colorScheme.background),
        ),
        modifier = modifier,
        listModifier = Modifier.testTag("home-list"),
        contentPadding = PaddingValues(top = 24.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            HeroSection(
                featuredTrack = state.featuredTracks.firstOrNull(),
                localCount = state.localTracks.size,
                localPermissionGranted = state.localPermissionGranted,
                onOpenSettings = onOpenSettings,
            )
        }
        item {
            StatsRow(
                firstLabel = stringResource(R.string.home_stat_favorites),
                firstValue = state.favoriteCount.toString(),
                secondLabel = stringResource(R.string.home_stat_local),
                secondValue =
                if (state.localPermissionGranted) {
                    state.localTracks.size.toString()
                } else {
                    stringResource(R.string.home_stat_unavailable)
                },
                compact = isCompactWidth(threshold = 360),
            )
        }
        if (!state.localPermissionGranted) {
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_local_title),
                    body = stringResource(R.string.permission_local_body),
                    buttonText = stringResource(R.string.permission_local_action),
                    onClick = onRequestLocalPermission,
                )
            }
        }

        if (state.recentTracks.isNotEmpty()) {
            item {
                SectionTitle(
                    stringResource(R.string.home_section_recent),
                    stringResource(R.string.home_section_recent_subtitle),
                )
            }
            items(state.recentTracks, key = { "recent-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    favorite = state.favoriteIds.contains(track.id),
                    isCurrent = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onPlay = { onPlayRecent(track) },
                    onFavorite = onFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                )
            }
        }

        item {
            SectionTitle(
                stringResource(R.string.home_section_featured),
                stringResource(R.string.home_section_featured_subtitle),
            )
        }
        if (state.isLoadingFeatured && state.featuredTracks.isEmpty()) {
            items(SKELETON_COUNT) { TrackSkeleton() }
        } else if (state.featuredTracks.isEmpty()) {
            item {
                EmptyStateCard(
                    title = stringResource(R.string.error_generic),
                    subtitle = stringResource(R.string.error_network),
                )
            }
        } else {
            items(state.featuredTracks, key = { "featured-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    favorite = state.favoriteIds.contains(track.id),
                    isCurrent = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onPlay = { onPlayOnline(track) },
                    onFavorite = onFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                )
            }
        }

        if (state.localPermissionGranted && state.localTracks.isNotEmpty()) {
            item {
                SectionTitle(
                    stringResource(R.string.home_section_local),
                    stringResource(R.string.home_section_local_subtitle),
                )
            }
            items(state.localTracks.take(LOCAL_PREVIEW_COUNT), key = { "local-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    favorite = state.favoriteIds.contains(track.id),
                    isCurrent = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onPlay = { onPlayLocal(track) },
                    onFavorite = onFavorite,
                    onAddToPlaylist = onAddToPlaylist,
                )
            }
        }
    }
}

@Composable
private fun HeroSection(featuredTrack: Track?, localCount: Int, localPermissionGranted: Boolean, onOpenSettings: () -> Unit) {
    val palette = LocalNeonPalette.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(greetingRes()),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = stringResource(R.string.settings_open),
                    tint = palette.textSecondary,
                )
            }
        }
        Text(stringResource(R.string.home_subtitle), color = palette.textSecondary)

        Box(
            modifier =
            Modifier
                .fillMaxWidth()
                .neonBreathingBorder(cornerRadius = 28.dp)
                .padding(3.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0x4438D9FF), Color(0x44F472B6), Color(0x335EEAD4)),
                            ),
                        ).padding(18.dp),
                ) {
                    BoxWithConstraints {
                        if (maxWidth < 300.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ArtworkCover(track = featuredTrack, size = 96.dp, cornerRadius = 22.dp)
                                HeroText(featuredTrack, Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtworkCover(track = featuredTrack, size = 88.dp, cornerRadius = 22.dp)
                                Spacer(Modifier.width(16.dp))
                                HeroText(featuredTrack, Modifier.weight(1f))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            MetaChip(stringResource(R.string.home_chip_online), Icons.AutoMirrored.Filled.TrendingUp)
                        }
                        item {
                            // 未授权或确实没有本地音乐时如实说明，不再显示占位的假数量。
                            val label =
                                if (localPermissionGranted && localCount > 0) {
                                    stringResource(R.string.home_chip_local_count, localCount)
                                } else {
                                    stringResource(R.string.home_chip_local_locked)
                                }
                            MetaChip(label, Icons.Default.FolderOpen)
                        }
                        item { MetaChip(stringResource(R.string.home_chip_responsive), Icons.Default.Equalizer) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroText(featuredTrack: Track?, modifier: Modifier = Modifier) {
    val palette = LocalNeonPalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.home_hero_badge),
            color = palette.accentGold,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            featuredTrack?.title ?: stringResource(R.string.home_hero_loading),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            featuredTrack?.artist ?: stringResource(R.string.home_hero_loading_artist),
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TrackSkeleton() {
    val palette = LocalNeonPalette.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier =
        Modifier
            .fillMaxWidth()
            .height(94.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(66.dp)
                    .height(66.dp)
                    .background(palette.surfaceElevated, RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .width(160.dp)
                        .height(14.dp)
                        .background(palette.surfaceElevated, RoundedCornerShape(7.dp)),
                )
                Box(
                    Modifier
                        .width(110.dp)
                        .height(12.dp)
                        .background(palette.surfaceMuted, RoundedCornerShape(6.dp)),
                )
            }
        }
    }
}

private fun greetingRes(): Int = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> R.string.home_greeting_morning
    in 12..17 -> R.string.home_greeting_afternoon
    else -> R.string.home_greeting_evening
}

private const val LOCAL_PREVIEW_COUNT = 4
private const val SKELETON_COUNT = 3
