package com.erhu.erhu.feature.library

import com.erhu.erhu.core.designsystem.component.metadataMarquee
import com.erhu.erhu.core.model.MetadataTextField

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.LocalCustomColors
import com.erhu.erhu.core.designsystem.theme.LocalIsDominantColorTheme
import com.erhu.erhu.core.model.Song

/**
 * The lyrics panel of Now Playing: a large rounded surface in the artwork's own colours with
 * several lines in view. Timed lyrics follow playback (the current line near the top, the next
 * ones below it; drag to read ahead, then "back to current"), tapping a line seeks there, plain
 * lyrics read as they are. The expand button opens the full lyrics; without lyrics the panel shows
 * the lookup state, and tapping it opens the full view where lyrics can be searched.
 */
@Composable
@Suppress("LongParameterList")
fun LyricsPanel(
    songId: Long,
    lyrics: SongLyrics?,
    position: State<Long>,
    isPlaying: Boolean,
    actions: LyricsActions?,
    colors: LyricsColors,
    onSeek: (Long) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    lookupEnabled: Boolean = true,
    shape: Shape = Radius.largeShape,
    expanded: Boolean = false,
    showControls: Boolean = false,
    song: Song? = null,
    onPlayPause: (() -> Unit)? = null,
    headerModifier: Modifier = Modifier,
    expansionProgress: (() -> Float)? = null,
) {
    // The panel is where lyrics show now: asking for them works as the lyrics page always did
    // (once per song, file lyrics first, then the cached / LRCLIB lookup).
    if (actions != null && lookupEnabled) LaunchedEffect(songId) { actions.onShown(songId) }
    val current = lyrics?.takeIf { it.songId == songId }
    val plain = remember(current?.text) { LyricsParser.parse(current?.text) is Lyrics.Plain }
    LyricsSurfaceTheme(colors) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .nowPlayingSurface(colors, shape, isLyricsCard = true)
                    .clip(shape),
        ) {
            val headerTopPad = if (expansionProgress != null) 2.dp else Spacing.xs
            Row(
                modifier = headerModifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs, top = headerTopPad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(if (plain) R.string.lyrics_not_synced else R.string.queue_tab_lyrics),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (expansionProgress != null) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
                        PressIconButton(onClick = onExpand, modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                val expandLabel = stringResource(R.string.lyrics_cd_expand)
                                Icon(
                                    imageVector = Icons.Default.OpenInFull,
                                    contentDescription = expandLabel,
                                    modifier =
                                        Modifier.size(IconSize.small).graphicsLayer {
                                            alpha = (1f - expansionProgress() * 2f).coerceIn(0f, 1f)
                                        },
                                )
                                Icon(
                                    imageVector = Icons.Default.CloseFullscreen,
                                    contentDescription = null,
                                    modifier =
                                        Modifier.size(IconSize.small).graphicsLayer {
                                            alpha = ((expansionProgress() - 0.5f) * 2f).coerceIn(0f, 1f)
                                        },
                                )
                            }
                        }
                    }
                } else {
                    PressIconButton(onClick = onExpand) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                            contentDescription = stringResource(R.string.lyrics_cd_expand),
                            modifier = Modifier.size(IconSize.small),
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                key(songId) {
                    val continuousExpanded = expansionProgress != null && (current?.text != null || expanded)
                    if (song != null && (expanded || continuousExpanded || showControls)) {
                        val reveal: (() -> Float)? =
                            expansionProgress?.let { progress ->
                                { ((progress() - 0.35f) / 0.45f).coerceIn(0f, 1f) }
                            }
                        val look =
                            when {
                                expansionProgress != null ->
                                    LyricsLook(alignStart = true, anchorProgress = { smoothstep(expansionProgress()) })
                                showControls && !expanded ->
                                    LyricsLook(compact = true, alignStart = true)
                                else ->
                                    LyricsLook(alignStart = true)
                            }
                        CompositionLocalProvider(LocalLyricsLook provides look) {
                            SongLyricsView(
                                songId = songId,
                                lyrics = lyrics,
                                position = position,
                                isPlaying = isPlaying,
                                onSeek = onSeek,
                                modifier = Modifier.fillMaxSize(),
                                actions = actions,
                                searchQuery = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" "),
                                song = song,
                                onPlayPause = onPlayPause,
                                lookupEnabled = lookupEnabled,
                                controlsReveal = reveal,
                            )
                        }
                    } else if (current?.text != null) {
                        CompositionLocalProvider(LocalLyricsLook provides LyricsLook(compact = true, alignStart = true)) {
                            LyricsContent(current, position, isPlaying, onSeek)
                        }
                    } else {
                        LookupLine(current, onClick = onExpand)
                    }
                }
            }
        }
    }
}

/**
 * Lyrics drawn in the artwork's colours: the lyrics views read their colours from the theme
 * (current line = onSurface, other lines = onSurfaceVariant, timed word = primary), so they are
 * given the palette's contrast-checked colours here.
 */
@Composable
internal fun LyricsSurfaceTheme(
    colors: LyricsColors,
    content: @Composable () -> Unit,
) {
    val custom = LocalCustomColors.current
    val isDominantTheme = LocalIsDominantColorTheme.current
    val primaryFont =
        custom.takeIf { it.enabled }?.primaryFontColor
            ?: if (isDominantTheme) MaterialTheme.colorScheme.onSurface else colors.content
    val secondaryFont =
        custom.takeIf { it.enabled }?.secondaryFontColor
            ?: if (isDominantTheme) MaterialTheme.colorScheme.onSurfaceVariant else colors.secondary
    val accentColor =
        custom.takeIf { it.enabled }?.iconColor
            ?: if (isDominantTheme) MaterialTheme.colorScheme.primary else colors.accent
    val scheme =
        MaterialTheme.colorScheme.copy(
            surface = colors.surface,
            onSurface = primaryFont,
            onSurfaceVariant = secondaryFont,
            primary = accentColor,
        )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalContentColor provides primaryFont, content = content)
    }
}

/** No lyrics text (yet): what the lookup is doing, never invented lyrics. */
@Composable
private fun LookupLine(
    lyrics: SongLyrics?,
    onClick: () -> Unit,
) {
    val text =
        stringResource(
            when (lyrics?.lookup) {
                null, LyricsLookup.Idle -> R.string.lyrics_status_unavailable
                LyricsLookup.Searching -> R.string.lyrics_status_searching
                LyricsLookup.NotFound -> R.string.lyrics_status_not_found
                LyricsLookup.Instrumental -> R.string.lyrics_status_instrumental
                LyricsLookup.Offline -> R.string.lyrics_status_offline
                is LyricsLookup.RateLimited -> R.string.lyrics_status_rate_limited
                is LyricsLookup.Failed -> R.string.lyrics_status_failed
                is LyricsLookup.NeedsChoice -> R.string.lyrics_status_needs_choice
            },
        )
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .fillMaxSize()
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.lyrics_cd_open), onClick = onClick)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    )
}

/**
 * The full lyrics over Now Playing, on the same artwork-coloured surface: the existing lyrics view
 * (timed lines follow playback, tap a line to seek, drag to read ahead and resume following,
 * choose or search online lyrics) under a header naming the song, with the transport underneath
 * so playback stays at hand. Back or the arrow collapses it again.
 */
@Composable
@Suppress("LongParameterList")
internal fun ExpandedLyrics(
    song: Song,
    lyrics: SongLyrics?,
    position: State<Long>,
    isPlaying: Boolean,
    actions: LyricsActions?,
    colors: LyricsColors,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCollapse)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 120.dp.toPx() } }
    val fastFlickDownPx = remember(density) { with(density) { 1100.dp.toPx() } }
    val edgeFlickPx = remember(density) { with(density) { 450.dp.toPx() } }
    val dragOffsetY = remember { Animatable(0f) }
    val settleDrag: (Float) -> Unit = { velocityY ->
        if (abs(dragOffsetY.value) >= dismissThresholdPx || abs(velocityY) > 1200f) {
            onCollapse()
        } else if (dragOffsetY.value != 0f) {
            scope.launch { dragOffsetY.animateTo(0f) }
        }
    }
    val nestedScroll =
        remember(dismissThresholdPx, fastFlickDownPx, edgeFlickPx, onCollapse) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (dragOffsetY.value > 0f && available.y < 0f) {
                        val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                        val consumedY = next - dragOffsetY.value
                        scope.launch { dragOffsetY.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y > 0f) {
                        val next = dragOffsetY.value + available.y
                        scope.launch { dragOffsetY.snapTo(next) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragOffsetY.value > 0f) {
                        settleDrag(available.y)
                        return available
                    }
                    // Fast downward flick anywhere on expanded lyrics collapses immediately.
                    if (available.y >= fastFlickDownPx) {
                        onCollapse()
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity {
                    if (abs(available.y) >= edgeFlickPx || dragOffsetY.value > 0f) {
                        settleDrag(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }
    LyricsSurfaceTheme(colors) {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                    .nestedScroll(nestedScroll),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(onCollapse, dismissThresholdPx) {
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking() },
                                onDragCancel = { scope.launch { dragOffsetY.animateTo(0f) } },
                                onDragEnd = { settleDrag(tracker.calculateVelocity().y) },
                                onVerticalDrag = { change, dragAmount ->
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    val next = dragOffsetY.value + dragAmount
                                    change.consume()
                                    scope.launch { dragOffsetY.snapTo(next) }
                                },
                            )
                        }.padding(start = Spacing.sm, end = Spacing.lg, top = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PressIconButton(onClick = onCollapse) {
                    Icon(imageVector = Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.lyrics_cd_close))
                }
                Spacer(modifier = Modifier.width(Spacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        modifier = Modifier.metadataMarquee(MetadataTextField.SONG_TITLE),
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        modifier = Modifier.metadataMarquee(MetadataTextField.ARTIST),
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            CompositionLocalProvider(LocalLyricsLook provides LyricsLook(alignStart = true)) {
                SongLyricsView(
                    songId = song.id,
                    lyrics = lyrics,
                    position = position,
                    isPlaying = isPlaying,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f),
                    actions = actions,
                    searchQuery = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" "),
                    song = song,
                    onPlayPause = onPlayPause,
                )
            }
            LyricsTransport(isPlaying, onPlayPause, onPrevious, onNext)
        }
    }
}

/**
 * Compact collapsed lyrics pill for clamshell cover screens: shows only the "Lyrics" label
 * and the expand icon, reusing Now Playing's artwork-tinted glass surface.
 */
@Composable
fun CoverLyricsPill(
    colors: LyricsColors,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = Radius.largeShape,
    height: Dp = 36.dp,
    horizontalPadding: Dp = Spacing.md,
    compactTypography: Boolean = false,
) {
    val expandDescription = stringResource(R.string.lyrics_cd_expand)
    LyricsSurfaceTheme(colors) {
        Row(
            modifier =
                modifier
                    .fillMaxWidth()
                    .height(height)
                    .nowPlayingSurface(colors, shape, isLyricsCard = true)
                    .clip(shape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = expandDescription,
                        onClick = onExpand,
                    ).padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.queue_tab_lyrics),
                style =
                    if (compactTypography) {
                        MaterialTheme.typography.labelLarge
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Default.OpenInFull,
                contentDescription = expandDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(IconSize.small),
            )
        }
    }
}

/**
 * Expanded lyrics view that covers the entire clamshell cover Now Playing pill,
 * keeping synced scrolling, tap-to-seek, online lookup, and compact transport controls.
 */
@Composable
@Suppress("LongParameterList")
fun CoverLyricsOverlay(
    song: Song,
    lyrics: SongLyrics?,
    position: State<Long>,
    isPlaying: Boolean,
    actions: LyricsActions?,
    colors: LyricsColors,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    shape: Shape = Radius.largeShape,
    lookupEnabled: Boolean = true,
) {
    BackHandler(onBack = onCollapse)
    if (actions != null && lookupEnabled) {
        LaunchedEffect(song.id) { actions.onShown(song.id) }
    }
    val current = lyrics?.takeIf { it.songId == song.id }
    val plain = remember(current?.text) { LyricsParser.parse(current?.text) is Lyrics.Plain }
    val collapseDescription = stringResource(R.string.lyrics_cd_close)
    LyricsSurfaceTheme(colors) {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .nowPlayingSurface(colors, shape, isLyricsCard = true)
                    .clip(shape),
        ) {
            Row(
                modifier =
                    headerModifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = collapseDescription,
                            onClick = onCollapse,
                        ).padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(if (plain) R.string.lyrics_not_synced else R.string.queue_tab_lyrics),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                    PressIconButton(onClick = onCollapse, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.CloseFullscreen,
                            contentDescription = collapseDescription,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                key(song.id) {
                    CompositionLocalProvider(LocalLyricsLook provides LyricsLook(alignStart = true, coverDisplay = true)) {
                        SongLyricsView(
                            songId = song.id,
                            lyrics = lyrics,
                            position = position,
                            isPlaying = isPlaying,
                            onSeek = onSeek,
                            modifier = Modifier.fillMaxSize(),
                            actions = actions,
                            searchQuery = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" "),
                            song = song,
                            onPlayPause = onPlayPause,
                            lookupEnabled = lookupEnabled,
                        )
                    }
                }
            }
            LyricsTransport(isPlaying, onPlayPause, onPrevious, onNext)
        }
    }
}

/** Previous, play / pause and next under the full lyrics. */
@Composable
private fun LyricsTransport(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val playPauseDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressIconButton(onClick = onPrevious, nudge = -1) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous_track),
                    modifier = Modifier.size(IconSize.large),
                )
            }
            PressIconButton(
                onClick = onPlayPause,
                modifier = Modifier.semantics { contentDescription = playPauseDescription },
            ) {
                SwapIcon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow) { icon ->
                    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(IconSize.large))
                }
            }
            PressIconButton(onClick = onNext, nudge = 1) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = stringResource(R.string.cd_next_track),
                    modifier = Modifier.size(IconSize.large),
                )
            }
        }
    }
}
