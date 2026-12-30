package com.erhu.erhu.ui.components

import com.erhu.erhu.core.designsystem.component.metadataMarquee
import com.erhu.erhu.core.model.MetadataTextField

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import com.erhu.erhu.feature.library.LyricsActions
import com.erhu.erhu.feature.library.LyricsPanel
import com.erhu.erhu.feature.library.SongLyrics
import com.erhu.erhu.feature.library.rememberLyricsColors
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.util.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.database.repository.AnimatedArtworkRepository
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.BottomChrome
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.component.collapseHorizontally
import com.erhu.erhu.core.designsystem.foundation.ArtworkSize
import com.erhu.erhu.core.designsystem.foundation.ComponentSize
import com.erhu.erhu.core.designsystem.foundation.Motion
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.designsystem.theme.glassIndication
import com.erhu.erhu.core.designsystem.theme.glassPressEffect
import com.erhu.erhu.core.designsystem.theme.liquidGlass
import com.erhu.erhu.core.model.PlaybackStatus
import com.erhu.erhu.core.playback.repository.PlaybackRepository
import com.erhu.erhu.feature.library.AnimatedTrack
import com.erhu.erhu.feature.library.LocalPlayerTransition
import com.erhu.erhu.feature.library.SwapIcon
import com.erhu.erhu.feature.library.collectPlaybackDuration
import com.erhu.erhu.feature.library.collectPlaybackPosition
import com.erhu.erhu.feature.library.collectStablePlaybackState
import com.erhu.erhu.feature.library.components.AnimatedAlbumCoverPlayer
import com.erhu.erhu.feature.library.components.rememberAnimatedArtworkPath
import com.erhu.erhu.feature.library.components.rememberCoverVideoHost
import com.erhu.erhu.feature.library.playerDrag

@Composable
@Suppress("LongMethod")
fun MiniPlayer(
    playbackRepository: PlaybackRepository,
    onMiniPlayerClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: () -> Float = { 0f },
    customArtworkPath: String? = null,
    isCustomAnimated: Boolean = false,
) {
    // Stable state drives composition; the position is only read inside the
    // progress lambda (draw phase), so position ticks redraw the bar without
    // recomposing the mini player.
    val playbackState by playbackRepository.collectStablePlaybackState()
    val position = playbackRepository.collectPlaybackPosition()
    val duration by playbackRepository.collectPlaybackDuration()
    val song = playbackState.currentSong ?: return
    val durationMs = if (duration > 0L) duration else song.durationMs

    val isPlaying =
        playbackState.status == PlaybackStatus.PLAYING ||
            playbackState.status == PlaybackStatus.BUFFERING
    val glass = ErhuGlass.isActive
    val shape = BottomChrome.shape()
    val interactionSource = remember { MutableInteractionSource() }
    // The collapsed representation of the player: it reports where it is (the
    // expanding surface and the travelling artwork start here), fades as the
    // surface grows over it, and can be dragged up to expand.
    val transition = LocalPlayerTransition.current
    val fullyExpanded by remember(transition) { derivedStateOf { transition?.isSettledOpen == true } }

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                // Floating card; shares margins and shape with the rest of the bottom chrome.
                .padding(horizontal = BottomChrome.horizontalMargin, vertical = BottomChrome.gap)
                // Share navigation glass and strength, sampling the screen content underneath.
                .onGloballyPositioned { coordinates ->
                    if (transition != null) {
                        val bounds = coordinates.boundsInRoot()
                        if (transition.miniBounds != bounds) {
                            transition.miniBounds = bounds
                        }
                    }
                }.graphicsLayer {
                    val p = transition?.fraction ?: 0f
                    alpha = (1f - p / MINI_FADE_SPAN).coerceIn(0f, 1f)
                }.then(if (transition != null) Modifier.playerDrag(transition, expandsUpward = true) else Modifier)
                .glassPressEffect(interactionSource, shape)
                .liquidGlass(shape)
                .clickable(interactionSource = interactionSource, indication = glassIndication(), onClick = onMiniPlayerClick),
        shape = shape,
        colors =
            CardDefaults.cardColors(
                containerColor = ErhuGlass.containerColor(MaterialTheme.colorScheme.surfaceVariant),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (glass) 0.dp else BottomChrome.elevation),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm + ComponentSize.miniProgress / 2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Artwork and title move together when the track changes.
                AnimatedTrack(
                    song = song,
                    index = playbackState.currentIndex,
                    shuffle = playbackState.shuffleModeEnabled,
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                    // The expanded surface fully covers this representation. Keep its
                    // content current without running a second, invisible page transition.
                    animate = !fullyExpanded,
                ) { track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SongArtwork(
                            song = track,
                            contentDescription =
                                androidx.compose.ui.res.stringResource(
                                    com.erhu.erhu.core.common.R.string.cd_album_artwork,
                                ),
                            customArtworkPath = customArtworkPath,
                            isAnimated = isCustomAnimated,
                            deferUpdateWhile = { transition?.isSettledOpen == true },
                            modifier =
                                Modifier
                                    .onGloballyPositioned { coordinates ->
                                        if (transition != null) {
                                            val bounds = coordinates.boundsInRoot()
                                            if (transition.miniArtworkBounds != bounds) {
                                                transition.miniArtworkBounds = bounds
                                            }
                                        }
                                    }
                                    // The player's artwork is ONE object: once it starts travelling, the
                                    // travelling copy (same bitmap, same place) is the only one drawn.
                                    .graphicsLayer { alpha = if ((transition?.fraction ?: 0f) > 0f) 0f else 1f }
                                    .size(ArtworkSize.miniPlayer)
                                    .clip(Radius.smallShape),
                        )

                        Spacer(modifier = Modifier.width(Spacing.md))

                        Column {
                            Text(
                                text = track.title,
                                modifier = Modifier.metadataMarquee(MetadataTextField.SONG_TITLE),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.artist,
                                modifier = Modifier.metadataMarquee(MetadataTextField.ARTIST),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // In the compact library chrome the skip buttons fold away; play/pause stays.
                // Media control buttons keep their standard LTR sequence (Previous -> Play -> Next)
                // in all languages, matching system media player conventions.
                val miniIconInk =
                    com.erhu.erhu.core.designsystem.theme.LocalCustomColors.current
                        .takeIf { it.enabled }?.iconColor ?: MaterialTheme.colorScheme.onSurface
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                    androidx.compose.material3.LocalContentColor provides miniIconInk,
                ) {
                    PressIconButton(
                        onClick = { playbackRepository.skipPrevious() },
                        modifier = Modifier.collapseHorizontally(compact),
                        nudge = -1,
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.erhu.erhu.core.common.R.string.cd_previous_track),
                        )
                    }

                    PressIconButton(
                        onClick = {
                            if (isPlaying) {
                                playbackRepository.pause()
                            } else {
                                playbackRepository.play()
                            }
                        },
                    ) {
                        SwapIcon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription =
                                    androidx.compose.ui.res.stringResource(
                                        if (isPlaying) {
                                            com.erhu.erhu.core.common.R.string.cd_pause
                                        } else {
                                            com.erhu.erhu.core.common.R.string.cd_play
                                        },
                                    ),
                            )
                        }
                    }

                    PressIconButton(
                        onClick = { playbackRepository.skipNext() },
                        modifier = Modifier.collapseHorizontally(compact),
                        nudge = 1,
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.erhu.erhu.core.common.R.string.cd_next_track),
                        )
                    }
                }
            }

            // Keep the progress line out of the row's layout so the content centers in the capsule.
            LinearProgressIndicator(
                progress = {
                    if (durationMs > 0) (position.value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                },
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(ComponentSize.miniProgress),
                color = MaterialTheme.colorScheme.primary,
                trackColor = ErhuGlass.containerColor(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

/** The mini player fades out over this part of the expansion (the surface covers it). */
private const val MINI_FADE_SPAN = 0.2f

/**
 * Persistent left-third Now Playing card for landscape mode:
 * square artwork, title/artist, live progress bar, and Shuffle / Prev / Play-Pause / Next / + (Add to playlist).
 */
@Composable
@Suppress("LongMethod")
fun LandscapeNowPlayingCard(
    playbackRepository: PlaybackRepository,
    onCardClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
    libraryRepository: LibraryRepository? = null,
    animatedArtworkRepository: AnimatedArtworkRepository? = null,
    customArtworkPath: String? = null,
    isCustomAnimated: Boolean = false,
    lyrics: androidx.compose.runtime.State<SongLyrics?>? = null,
    lyricsActions: LyricsActions? = null,
) {
    val playbackState by playbackRepository.collectStablePlaybackState()
    val position = playbackRepository.collectPlaybackPosition()
    val duration by playbackRepository.collectPlaybackDuration()
    val song = playbackState.currentSong
    val hasSong = song != null
    val durationMs = if (duration > 0L) duration else song?.durationMs ?: 0L
    val isPlaying =
        playbackState.status == PlaybackStatus.PLAYING ||
            playbackState.status == PlaybackStatus.BUFFERING
    val custom = com.erhu.erhu.core.designsystem.theme.LocalCustomColors.current
    val usePlainCard = custom.plainCards
    val cardGlass = !usePlainCard && com.erhu.erhu.core.designsystem.theme.LocalThemeGlassTokens.current != null
    val plainCardColor =
        custom.takeIf { it.enabled }?.nowPlayingCardColor
            ?: custom.takeIf { it.enabled }?.pillColor
            ?: MaterialTheme.colorScheme.surfaceVariant
    val shape = Radius.largeShape
    val interactionSource = remember { MutableInteractionSource() }
    val transition = LocalPlayerTransition.current
    val fullyExpanded by remember(transition) { derivedStateOf { transition?.isSettledOpen == true } }
    val contentReveal by animateFloatAsState(
        targetValue = if (hasSong) 1f else 0f,
        animationSpec = tween(durationMillis = Motion.NAVIGATION, easing = Motion.Decelerate),
        label = "landscapeCardDefrost",
    )

    Card(
        modifier =
            modifier
                .fillMaxSize()
                .onGloballyPositioned { coordinates ->
                    if (transition != null) {
                        val bounds = coordinates.boundsInRoot()
                        if (transition.miniBounds != bounds) {
                            transition.miniBounds = bounds
                        }
                    }
                }.graphicsLayer {
                    val p = transition?.fraction ?: 0f
                    alpha = (1f - p / MINI_FADE_SPAN).coerceIn(0f, 1f)
                }.then(
                    if (transition != null && hasSong) {
                        Modifier.playerDrag(transition, expandsUpward = true, allowLeftAndDownExpand = true)
                    } else {
                        Modifier
                    },
                ).glassPressEffect(interactionSource, shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = glassIndication(),
                    enabled = hasSong,
                    onClick = onCardClick,
                ),
        shape = shape,
        colors =
            CardDefaults.cardColors(
                containerColor = if (cardGlass) androidx.compose.ui.graphics.Color.Transparent else if (usePlainCard) plainCardColor else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (cardGlass) 0.dp else BottomChrome.elevation),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (cardGlass) {
                val dark = MaterialTheme.colorScheme.onSurface.luminance() > MaterialTheme.colorScheme.surface.luminance()
                val customTint =
                    custom.takeIf { it.enabled }?.nowPlayingCardColor
                        ?: if (custom.glassTintEnabled) {
                            custom.takeIf { it.enabled }?.pillColor ?: MaterialTheme.colorScheme.primary
                        } else {
                            null
                        }
                val cardTint = customTint ?: if (dark) androidx.compose.ui.graphics.Color.Black else null
                val cardTintAlpha = if (customTint != null) 0.22f else 0.18f
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .liquidGlass(
                                shape = shape,
                                ignoreGlobalToggle = true,
                                tintOverride = cardTint,
                                tintAlpha = cardTintAlpha,
                                edgeBoost = 1.25f,
                                materialTint = true,
                            ),
                )
            }
            if (contentReveal < 1f) {
                LandscapeCardSkeleton(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - contentReveal },
                )
            }
            if (song != null) {
                val isFoldableLandscape =
                    LocalConfiguration.current.smallestScreenWidthDp >= 600 &&
                        lyrics != null
                val lyricsColors = if (isFoldableLandscape) rememberLyricsColors(song) else null
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = contentReveal
                                val scale = lerp(DEFROST_START_SCALE, 1f, contentReveal)
                                scaleX = scale
                                scaleY = scale
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && contentReveal < 0.995f) {
                                    val blurPx = ((1f - contentReveal) * DEFROST_BLUR_DP.dp.toPx()).coerceAtLeast(0.5f)
                                    renderEffect =
                                        AndroidRenderEffect
                                            .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                                            .asComposeRenderEffect()
                                } else {
                                    renderEffect = null
                                }
                            }.padding(Spacing.md),
                ) {
                val totalCardH = maxHeight
                val isPassportWide = isPassportWideWindow(isFoldableLandscape)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (isFoldableLandscape) Arrangement.Top else Arrangement.SpaceBetween,
                ) {
            BoxWithConstraints(
                modifier =
                    if (isFoldableLandscape && !isPassportWide) {
                        val artH = (totalCardH * 0.30f).coerceAtLeast(120.dp)
                        Modifier.fillMaxWidth().height(artH)
                    } else {
                        Modifier.fillMaxWidth().weight(1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                val artSide = minOf(maxWidth, maxHeight).coerceAtLeast(72.dp)
                val coverVideo = rememberCoverVideoHost()
                val coveredByPlayer = (transition?.fraction ?: 0f) > 0f
                val overrideLivePath = com.erhu.erhu.feature.library.LocalOverrideLiveCoverPath.current
                var settledAlbumKey by remember { mutableStateOf<String?>(null) }
                val albumId by produceState<Long?>(initialValue = null, libraryRepository, song.id) {
                    if (libraryRepository == null) {
                        value = null
                        return@produceState
                    }
                    val albumKey = "${song.album}|${song.artist}"
                    if (settledAlbumKey != null && settledAlbumKey != albumKey) {
                        value = null
                        kotlinx.coroutines.delay(300L)
                    }
                    settledAlbumKey = albumKey
                    libraryRepository.getAlbumIdForSong(song.id).collect { value = it }
                }
                val liveCoverPath =
                    when {
                        coveredByPlayer -> null
                        !overrideLivePath.isNullOrBlank() -> overrideLivePath
                        animatedArtworkRepository != null && customArtworkPath.isNullOrBlank() ->
                            rememberAnimatedArtworkPath(albumId, animatedArtworkRepository)
                        else -> null
                    }
                Box(
                    modifier =
                        Modifier
                            .onGloballyPositioned { coordinates ->
                                if (transition != null) {
                                    val bounds = coordinates.boundsInRoot()
                                    if (transition.miniArtworkBounds != bounds) {
                                        transition.miniArtworkBounds = bounds
                                    }
                                }
                            }.graphicsLayer { alpha = if (coveredByPlayer) 0f else 1f }
                            .size(artSide)
                            .clip(Radius.mediumShape),
                ) {
                    AnimatedTrack(
                        song = song,
                        index = playbackState.currentIndex,
                        shuffle = playbackState.shuffleModeEnabled,
                        animate = !fullyExpanded,
                        modifier = Modifier.fillMaxSize(),
                    ) { track ->
                        SongArtwork(
                            song = track,
                            contentDescription =
                                androidx.compose.ui.res.stringResource(
                                    com.erhu.erhu.core.common.R.string.cd_album_artwork,
                                ),
                            customArtworkPath = customArtworkPath,
                            isAnimated = isCustomAnimated,
                            deferUpdateWhile = { transition?.isSettledOpen == true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (liveCoverPath != null) {
                        AnimatedAlbumCoverPlayer(
                            filePath = liveCoverPath,
                            isPlaying = true,
                            host = coverVideo,
                            modifier = Modifier.fillMaxSize(),
                        ) {}
                    }
                }
            }

            Spacer(modifier = Modifier.height(Spacing.sm))

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = song.title,
                    modifier = Modifier.metadataMarquee(MetadataTextField.SONG_TITLE),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    modifier = Modifier.metadataMarquee(MetadataTextField.ARTIST),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(Spacing.xs))

            LinearProgressIndicator(
                progress = {
                    if (durationMs > 0) (position.value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(ComponentSize.miniProgress)
                        .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
            )

            Spacer(modifier = Modifier.height(Spacing.xs))

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PressIconButton(onClick = { playbackRepository.setShuffleModeEnabled(!playbackState.shuffleModeEnabled) }) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null,
                            tint =
                                if (playbackState.shuffleModeEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                    PressIconButton(onClick = { playbackRepository.skipPrevious() }, nudge = -1) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription =
                                androidx.compose.ui.res.stringResource(com.erhu.erhu.core.common.R.string.cd_previous_track),
                        )
                    }
                    FilledIconButton(
                        onClick = { if (isPlaying) playbackRepository.pause() else playbackRepository.play() },
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp),
                        colors =
                            IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.onSurface,
                                contentColor = MaterialTheme.colorScheme.surface,
                            ),
                    ) {
                        SwapIcon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription =
                                    androidx.compose.ui.res.stringResource(
                                        if (isPlaying) {
                                            com.erhu.erhu.core.common.R.string.cd_pause
                                        } else {
                                            com.erhu.erhu.core.common.R.string.cd_play
                                        },
                                    ),
                            )
                        }
                    }
                    PressIconButton(onClick = { playbackRepository.skipNext() }, nudge = 1) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription =
                                androidx.compose.ui.res.stringResource(com.erhu.erhu.core.common.R.string.cd_next_track),
                        )
                    }
                    PressIconButton(onClick = onAddToPlaylist) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                        )
                    }
                }
            }
            if (isFoldableLandscape && lyricsColors != null) {
                Spacer(modifier = Modifier.height(Spacing.sm))
                LyricsPanel(
                    songId = song.id,
                    lyrics = lyrics.value,
                    position = position,
                    isPlaying = isPlaying,
                    actions = lyricsActions,
                    colors = lyricsColors,
                    onSeek = { playbackRepository.seekTo(it) },
                    onExpand = onCardClick,
                    expanded = false,
                    showControls = true,
                    song = song,
                    onPlayPause = { if (isPlaying) playbackRepository.pause() else playbackRepository.play() },
                    modifier =
                        if (isPassportWide) {
                            Modifier.fillMaxWidth().height(PASSPORT_WIDE_LYRICS_HEIGHT)
                        } else {
                            Modifier.fillMaxWidth().weight(1f)
                        },
                )
            }
                }
                }
            }
        }
    }
}

@Composable
private fun LandscapeCardSkeleton(modifier: Modifier = Modifier) {
    val isFoldableLandscape = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val pulse = rememberInfiniteTransition(label = "landscapeSkeletonPulse")
    val shimmerAlpha by pulse.animateFloat(
        initialValue = 0.07f,
        targetValue = 0.14f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "landscapeSkeletonAlpha",
    )
    val placeholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = shimmerAlpha)
    BoxWithConstraints(modifier = modifier.padding(Spacing.md)) {
        val totalCardH = maxHeight
        val isPassportWide = isPassportWideWindow(isFoldableLandscape)
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isFoldableLandscape) Arrangement.Top else Arrangement.SpaceBetween,
        ) {
            BoxWithConstraints(
                modifier =
                    if (isFoldableLandscape && !isPassportWide) {
                        val artH = (totalCardH * 0.30f).coerceAtLeast(120.dp)
                        Modifier.fillMaxWidth().height(artH)
                    } else {
                        Modifier.fillMaxWidth().weight(1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                val artSide = minOf(maxWidth, maxHeight).coerceAtLeast(72.dp)
                Box(
                    modifier =
                        Modifier
                            .size(artSide)
                            .clip(Radius.mediumShape)
                            .background(placeholderColor),
                )
            }
            Spacer(modifier = Modifier.height(Spacing.sm))
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(0.72f)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(placeholderColor),
                )
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(0.45f)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(placeholderColor),
                )
            }
            Spacer(modifier = Modifier.height(Spacing.xs))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(ComponentSize.miniProgress)
                        .clip(CircleShape)
                        .background(placeholderColor),
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(2) {
                    Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(placeholderColor))
                }
                Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(placeholderColor))
                repeat(2) {
                    Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(placeholderColor))
                }
            }
            if (isFoldableLandscape) {
                Spacer(modifier = Modifier.height(Spacing.sm))
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (isPassportWide) {
                                    Modifier.height(PASSPORT_WIDE_LYRICS_HEIGHT)
                                } else {
                                    Modifier.weight(1f)
                                },
                            )
                            .clip(Radius.largeShape)
                            .background(placeholderColor),
                )
            }
        }
    }
}

@Composable
private fun isPassportWideWindow(isFoldableLandscape: Boolean): Boolean {
    if (!isFoldableLandscape) return false
    val container = LocalWindowInfo.current.containerSize
    val maxAspect =
        if (container.width > 0 && container.height > 0) {
            maxOf(container.width, container.height).toFloat() /
                minOf(container.width, container.height).toFloat()
        } else {
            Float.MAX_VALUE
        }
    return maxAspect > 1.12f && maxAspect <= 1.25f
}

private const val DEFROST_START_SCALE = 0.96f
private const val DEFROST_BLUR_DP = 10f
private val PASSPORT_WIDE_LYRICS_HEIGHT = 224.dp
    