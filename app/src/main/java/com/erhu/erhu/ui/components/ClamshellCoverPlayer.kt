package com.erhu.erhu.ui.components

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.erhu.erhu.core.common.R as CommonR
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.common.locale.LocaleFormatters
import com.erhu.erhu.core.database.repository.AnimatedArtworkRepository
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.component.favoriteIcon
import com.erhu.erhu.core.designsystem.component.metadataMarquee
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Motion
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.ErhuTheme
import com.erhu.erhu.core.designsystem.theme.LocalCustomColors
import com.erhu.erhu.core.designsystem.theme.LocalGlassBackdrop
import com.erhu.erhu.core.designsystem.theme.LocalIsDominantColorTheme
import com.erhu.erhu.core.designsystem.theme.LocalThemeGlassTokens
import com.erhu.erhu.core.designsystem.theme.glassBackdropSource
import com.erhu.erhu.core.designsystem.theme.liquidGlass
import com.erhu.erhu.core.designsystem.theme.rememberGlassBackdrop
import com.erhu.erhu.core.model.MetadataTextField
import com.erhu.erhu.core.model.PlaybackStatus
import com.erhu.erhu.core.model.RepeatMode
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.playback.repository.PlaybackRepository
import com.erhu.erhu.feature.library.AnimatedTrack
import com.erhu.erhu.feature.library.CoverLyricsOverlay
import com.erhu.erhu.feature.library.LinearSeekBar
import com.erhu.erhu.feature.library.LyricsActions
import com.erhu.erhu.feature.library.LyricsColors
import com.erhu.erhu.feature.library.SongLyrics
import com.erhu.erhu.feature.library.SwapIcon
import com.erhu.erhu.feature.library.collectPlaybackDuration
import com.erhu.erhu.feature.library.collectPlaybackPosition
import com.erhu.erhu.feature.library.collectStablePlaybackState
import com.erhu.erhu.feature.library.components.AnimatedAlbumCoverPlayer
import com.erhu.erhu.feature.library.components.rememberAnimatedArtworkPath
import com.erhu.erhu.feature.library.components.rememberCoverVideoHost
import com.erhu.erhu.feature.library.rememberLyricsColors
import com.erhu.erhu.ui.layout.CoverScreenMetrics
import com.erhu.erhu.ui.layout.computeCoverScreenMetrics

/**
 * Full-bleed quick-access Now Playing experience for clamshell foldable outer cover screens
 * (Galaxy Z Flip 5/6, Galaxy Z Flip 7, Moto Razr, etc.).
 *
 * Concept A layout:
 * - Edge-to-edge full-bleed album artwork with a smooth dark bottom scrim.
 * - Top-left frosted liquid-glass "Lyrics" pill that morphs smoothly into a full-screen lyrics view.
 * - Oversized bold title/artist + Favorite toggle, Now Playing's shiny wavy [LinearSeekBar] with
 *   timestamps, and a chunky frosted liquid-glass 5-button playback capsule.
 */
@Composable
@Suppress("LongMethod", "LongParameterList")
fun ClamshellCoverPlayer(
    playbackRepository: PlaybackRepository,
    isFavorite: State<Boolean>,
    lyrics: State<SongLyrics?>,
    lyricsActions: LyricsActions?,
    onToggleFavorite: (Song) -> Unit,
    onShufflePlayLibrary: () -> Unit,
    hasAudioPermission: Boolean,
    modifier: Modifier = Modifier,
    libraryRepository: LibraryRepository? = null,
    animatedArtworkRepository: AnimatedArtworkRepository? = null,
    customArtworkPath: String? = null,
    isCustomAnimated: Boolean = false,
) {
    val playbackState by playbackRepository.collectStablePlaybackState()
    val position = playbackRepository.collectPlaybackPosition()
    val duration by playbackRepository.collectPlaybackDuration()
    val song = playbackState.currentSong
    val durationMs = (if (duration > 0L) duration else song?.durationMs ?: 0L).coerceAtLeast(1L)
    val isPlaying =
        playbackState.status == PlaybackStatus.PLAYING ||
            playbackState.status == PlaybackStatus.BUFFERING
    var lyricsExpanded by rememberSaveable { mutableStateOf(false) }

    val custom = LocalCustomColors.current
    val coverBackdrop = rememberGlassBackdrop("clamshell-cover-art")
    val lyricsColors = rememberLyricsColors(song)

    val context = LocalContext.current
    val reduceMotion =
        remember(context) {
            runCatching {
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }.getOrDefault(false)
        }

    // Theme, Dominant Color UI & custom color resolution
    val isDominantTheme = LocalIsDominantColorTheme.current
    val isDarkScheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryTextColor =
        custom.takeIf { it.enabled }?.primaryFontColor
            ?: if (isDominantTheme || isDarkScheme) MaterialTheme.colorScheme.onSurface else Color.White
    val secondaryTextColor =
        custom.takeIf { it.enabled }?.secondaryFontColor
            ?: if (isDominantTheme || isDarkScheme) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                Color.White.copy(alpha = 0.78f)
            }
    val iconInk =
        custom.takeIf { it.enabled }?.iconColor
            ?: if (isDominantTheme || isDarkScheme) MaterialTheme.colorScheme.onSurface else Color.White
    val accentColor =
        custom.takeIf { it.enabled }?.iconColor ?: MaterialTheme.colorScheme.primary
    val playCircleColor =
        if (isDominantTheme) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.White
        }
    val playTriangleColor =
        if (isDominantTheme) {
            Color.White
        } else if (accentColor.luminance() > 0.85f) {
            lerp(accentColor, Color(0xFF111214), 0.55f)
        } else {
            accentColor
        }
    val scrimBase =
        custom.takeIf { it.enabled && it.overrideNowPlayingBgEnabled }?.nowPlayingBgColor
            ?: if (isDarkScheme) {
                MaterialTheme.colorScheme.background
            } else {
                lerp(Color(0xFF0A0B0D), lyricsColors.surface, 0.25f)
            }

    if (song == null) {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.displayCutout),
        ) {
            CoverEmptyState(
                hasAudioPermission = hasAudioPermission,
                onShufflePlayLibrary = onShufflePlayLibrary,
                modifier = Modifier.fillMaxSize().padding(Spacing.xl),
            )
        }
        return
    }

    val scope = rememberCoroutineScope()
    val lyricsExpansion = remember { Animatable(if (lyricsExpanded) 1f else 0f) }
    LaunchedEffect(lyricsExpanded) {
        lyricsExpansion.animateTo(
            targetValue = if (lyricsExpanded) 1f else 0f,
            animationSpec = Motion.hero(),
        )
    }
    BackHandler(enabled = lyricsExpanded || lyricsExpansion.value > 0.01f) {
        lyricsExpanded = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed edge-to-edge static artwork captured into backdrop for frosted glass controls.
        // Live video sits OUTSIDE glassBackdropSource and AnimatedTrack so GlassBackdrop never
        // records/blurs 30-60fps video frames and only one TextureView ever attaches to CoverVideoHost.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .glassBackdropSource(
                        backdrop = coverBackdrop,
                        enabled = !custom.plainCards,
                        ignoreGlobalToggle = true,
                    ),
        ) {
            AnimatedTrack(
                song = song,
                index = playbackState.currentIndex,
                shuffle = playbackState.shuffleModeEnabled,
                animate = lyricsExpansion.value < 0.5f,
                modifier = Modifier.fillMaxSize(),
            ) { track ->
                SongArtwork(
                    song = track,
                    contentDescription = stringResource(CommonR.string.cd_album_artwork),
                    customArtworkPath = customArtworkPath,
                    isAnimated = isCustomAnimated,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // 1b. Live artwork overlay outside the backdrop recorder, deferred past track-slide settle.
        run {
            val coverVideo = rememberCoverVideoHost()
            val overrideLivePath = com.erhu.erhu.feature.library.LocalOverrideLiveCoverPath.current
            var settledAlbumKey by remember { mutableStateOf<String?>(null) }
            val albumId by produceState<Long?>(initialValue = null, libraryRepository, song.id) {
                if (libraryRepository == null) {
                    value = null
                    return@produceState
                }
                val albumKey = "${song.album}|${song.artist}"
                if (settledAlbumKey != null && settledAlbumKey != albumKey) {
                    // Let the track-change slide finish before spinning up a new video decoder.
                    value = null
                    kotlinx.coroutines.delay(300L)
                }
                settledAlbumKey = albumKey
                libraryRepository.getAlbumIdForSong(song.id).collect { value = it }
            }
            val liveCoverPath =
                if (!overrideLivePath.isNullOrBlank()) {
                    overrideLivePath
                } else if (animatedArtworkRepository != null && customArtworkPath.isNullOrBlank()) {
                    rememberAnimatedArtworkPath(albumId, animatedArtworkRepository)
                } else {
                    null
                }
            if (liveCoverPath != null) {
                AnimatedAlbumCoverPlayer(
                    filePath = liveCoverPath,
                    isPlaying = lyricsExpansion.value < 0.99f,
                    host = coverVideo,
                    modifier = Modifier.fillMaxSize(),
                ) {}
            }
        }

        // Top vignette (for top-left pill readability) + rich bottom scrim (for controls/text)
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    colorStops =
                                        arrayOf(
                                            0.00f to scrimBase.copy(alpha = 0.34f),
                                            0.22f to Color.Transparent,
                                            0.44f to Color.Transparent,
                                            0.66f to scrimBase.copy(alpha = 0.62f),
                                            0.84f to scrimBase.copy(alpha = 0.90f),
                                            1.00f to scrimBase.copy(alpha = 0.97f),
                                        ),
                                ),
                        )
                    },
        )

        // 2. Interactive foreground layer (top-left Now Playing pill, bottom controls, morphing bottom Lyrics sheet)
        CompositionLocalProvider(LocalGlassBackdrop provides coverBackdrop) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val fullW = maxWidth
                val fullH = maxHeight
                val metrics = computeCoverScreenMetrics(fullW.value, fullH.value)
                val t = lyricsExpansion.value.coerceIn(0f, 1f)
                val bottomLyricsPeekH = metrics.lyricsPillHeight + 10.dp

                val usePlainCard = custom.plainCards
                val pillGlass = !usePlainCard && LocalThemeGlassTokens.current != null
                val plainPillColor =
                    custom.takeIf { it.enabled }?.lyricsCardColor
                        ?: custom.takeIf { it.enabled }?.pillColor
                        ?: if (isDominantTheme) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                val nowPlayingGlassTint =
                    custom.takeIf { it.enabled }?.pillColor
                        ?: if (isDominantTheme) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else if (custom.glassTintEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Black
                        }
                val lyricsGlassTint =
                    custom.takeIf { it.enabled }?.lyricsCardColor
                        ?: if (isDominantTheme) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else if (custom.glassTintEnabled) {
                            custom.takeIf { it.enabled }?.pillColor ?: MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                // Light frost layer (reduced by 70% for clamshell cover) so the bottom Lyrics sheet
                // retains glass clarity while staying legible over the dark bottom scrim.
                val lyricsFrostOverlayColor =
                    when {
                        usePlainCard -> Color.Transparent
                        isDominantTheme -> lyricsGlassTint.copy(alpha = 0.084f)
                        else -> lerp(lyricsGlassTint, Color.White, 0.14f).copy(alpha = 0.102f)
                    }
                val lyricsPillTextColor =
                    custom.takeIf { it.enabled }?.primaryFontColor
                        ?: if (isDominantTheme) MaterialTheme.colorScheme.onSurface else primaryTextColor
                val lyricsPillIconColor =
                    custom.takeIf { it.enabled }?.iconColor
                        ?: if (isDominantTheme) MaterialTheme.colorScheme.primary else iconInk

                // Top-left visual indicator pill ("Now Playing") — 5-10% larger & tucked cleanly top-left
                val indicatorShape = CircleShape
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .windowInsetsPadding(WindowInsets.displayCutout)
                            .padding(
                                start = (metrics.horizontalPadding - 6.dp).coerceAtLeast(10.dp),
                                top = (metrics.verticalPadding - 6.dp).coerceAtLeast(10.dp),
                            ).graphicsLayer {
                                alpha = (1f - t * 2.5f).coerceIn(0f, 1f)
                            }.clip(indicatorShape)
                            .then(
                                if (pillGlass) {
                                    Modifier.liquidGlass(
                                        shape = indicatorShape,
                                        ignoreGlobalToggle = true,
                                        tintOverride = nowPlayingGlassTint,
                                        tintAlpha = 0.34f,
                                        edgeBoost = 1.25f,
                                        materialTint = true,
                                    )
                                } else {
                                    Modifier.background(plainPillColor.copy(alpha = 0.88f), indicatorShape)
                                },
                            ).padding(horizontal = Spacing.md + 4.dp, vertical = Spacing.sm),
                ) {
                    Text(
                        text = stringResource(CommonR.string.onboarding_preview_now_playing),
                        style =
                            MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        color = primaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Bottom Now Playing overlay (anchored cleanly above the bottom Lyrics sheet)
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.displayCutout)
                            .padding(
                                start = metrics.horizontalPadding,
                                end = metrics.horizontalPadding,
                                bottom = bottomLyricsPeekH + metrics.sectionGap,
                            ).graphicsLayer {
                                alpha = (1f - t * 2f).coerceIn(0f, 1f)
                            },
                ) {
                    // Row 1: Big bold Title & Artist + Like (Heart/Star)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                modifier = Modifier.metadataMarquee(MetadataTextField.SONG_TITLE),
                                style =
                                    MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = metrics.titleFontSizeSp.sp,
                                        lineHeight = (metrics.titleFontSizeSp + 4f).sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                color = primaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artist,
                                modifier = Modifier.metadataMarquee(MetadataTextField.ARTIST),
                                style =
                                    MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = metrics.artistFontSizeSp.sp,
                                        lineHeight = (metrics.artistFontSizeSp + 4f).sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        // Center-align the heart icon directly above the right-aligned duration timestamp (~28 dp wide).
                        val timestampCenterOffset = ((metrics.transportButtonSize - 28.dp) / 2).coerceAtLeast(0.dp)
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides metrics.transportButtonSize) {
                            PressIconButton(
                                onClick = { onToggleFavorite(song) },
                                modifier =
                                    Modifier
                                        .offset(x = timestampCenterOffset)
                                        .size(metrics.transportButtonSize),
                            ) {
                                Icon(
                                    imageVector = favoriteIcon(filled = isFavorite.value),
                                    contentDescription =
                                        stringResource(
                                            if (isFavorite.value) {
                                                CommonR.string.song_cd_favorite_remove
                                            } else {
                                                CommonR.string.song_cd_favorite_add
                                            },
                                        ),
                                    tint = if (isFavorite.value) accentColor else iconInk.copy(alpha = 0.85f),
                                    modifier = Modifier.size(metrics.transportIconSize),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(metrics.sectionGap))

                    // Row 2: Timestamps above Now Playing's shiny wavy LinearSeekBar
                    CoverSeekSection(
                        position = position,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        accent = accentColor,
                        timestampColor = secondaryTextColor,
                        timestampFontSizeSp = metrics.timestampFontSizeSp,
                        reduceMotion = reduceMotion,
                        disableGlow = custom.disableLandscapeGlow,
                        onSeek = { playbackRepository.seekTo(it) },
                    )

                    Spacer(modifier = Modifier.height(metrics.tightGap))

                    // Row 3: Clean floating 5-button playback controls (no outer pill)
                    CoverTransportRow(
                        shuffleEnabled = playbackState.shuffleModeEnabled,
                        repeatMode = playbackState.repeatMode,
                        isPlaying = isPlaying,
                        accentColor = accentColor,
                        iconInk = iconInk,
                        playCircleColor = playCircleColor,
                        playTriangleColor = playTriangleColor,
                        metrics = metrics,
                        onToggleShuffle = {
                            playbackRepository.setShuffleModeEnabled(!playbackState.shuffleModeEnabled)
                        },
                        onPrevious = { playbackRepository.skipPrevious() },
                        onPlayPause = {
                            if (isPlaying) playbackRepository.pause() else playbackRepository.play()
                        },
                        onNext = { playbackRepository.skipNext() },
                        onCycleRepeat = {
                            playbackRepository.setRepeatMode(playbackState.repeatMode.nextMode())
                        },
                    )
                }

                // 3. Bottom edge-bleeding Lyrics pill -> Full-Screen Lyrics Page (1:1 swipe/flick gestures)
                val collapsedSideMargin = metrics.horizontalPadding
                val collapsedW = (fullW - collapsedSideMargin * 2).coerceAtLeast(1.dp)
                val currentX = lerp(collapsedSideMargin, 0.dp, t)
                val currentW = lerp(collapsedW, fullW, t)
                val currentH = lerp(bottomLyricsPeekH, fullH, t)
                val currentTopRadius = lerp(22.dp, 0.dp, t)
                val density = LocalDensity.current
                val travelPx = with(density) { (fullH - bottomLyricsPeekH).toPx().coerceAtLeast(1f) }
                val fastFlickDownPx = with(density) { 1100.dp.toPx() }
                val edgeFlickPx = with(density) { 450.dp.toPx() }
                val settleLyrics: (Float) -> Unit = { velocityFractionPerSec ->
                    val shouldExpand =
                        when {
                            velocityFractionPerSec > 0.85f -> true
                            velocityFractionPerSec < -0.85f -> false
                            else -> lyricsExpansion.value > 0.42f
                        }
                    lyricsExpanded = shouldExpand
                    scope.launch {
                        lyricsExpansion.animateTo(
                            targetValue = if (shouldExpand) 1f else 0f,
                            animationSpec = Motion.hero(),
                            initialVelocity = velocityFractionPerSec,
                        )
                    }
                }
                val lyricsNestedScroll =
                    remember(travelPx, fastFlickDownPx, edgeFlickPx) {
                        object : NestedScrollConnection {
                            override fun onPreScroll(
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (source != NestedScrollSource.UserInput) return Offset.Zero
                                val v = lyricsExpansion.value
                                if (v > 0f && v < 1f && available.y != 0f) {
                                    val next = (v - available.y / travelPx).coerceIn(0f, 1f)
                                    scope.launch { lyricsExpansion.snapTo(next) }
                                    return Offset(0f, available.y)
                                }
                                return Offset.Zero
                            }

                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (source != NestedScrollSource.UserInput) return Offset.Zero
                                if (available.y > 0f && lyricsExpansion.value > 0f) {
                                    val next = (lyricsExpansion.value - available.y / travelPx).coerceIn(0f, 1f)
                                    scope.launch { lyricsExpansion.snapTo(next) }
                                    return Offset(0f, available.y)
                                }
                                return Offset.Zero
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                val v = lyricsExpansion.value
                                if (v > 0f && v < 1f) {
                                    settleLyrics(-available.y / travelPx)
                                    return available
                                }
                                // A fast downward flick anywhere on expanded lyrics collapses immediately,
                                // even when scrolled mid-song.
                                if (v >= 0.99f && available.y >= fastFlickDownPx) {
                                    settleLyrics(-available.y / travelPx)
                                    return available
                                }
                                return Velocity.Zero
                            }

                            override suspend fun onPostFling(
                                consumed: Velocity,
                                available: Velocity,
                            ): Velocity {
                                val v = lyricsExpansion.value
                                if (v > 0f && v < 1f) {
                                    settleLyrics(-available.y / travelPx)
                                    return available
                                }
                                // At top/bottom edge (or non-scrollable lyrics), a flick in either direction collapses.
                                if (v >= 0.99f && abs(available.y) >= edgeFlickPx) {
                                    settleLyrics(-abs(available.y) / travelPx)
                                    return available
                                }
                                return Velocity.Zero
                            }
                        }
                    }
                val bottomOvershoot = lerp(64.dp, 0.dp, t)
                val morphShape =
                    if (t >= 0.995f) {
                        RectangleShape
                    } else {
                        RoundedCornerShape(
                            topStart = currentTopRadius,
                            topEnd = currentTopRadius,
                            bottomStart = 0.dp,
                            bottomEnd = 0.dp,
                        )
                    }
                val glassBgShape =
                    if (t >= 0.995f) {
                        RectangleShape
                    } else {
                        RoundedCornerShape(
                            topStart = currentTopRadius,
                            topEnd = currentTopRadius,
                            bottomStart = 0.dp,
                            bottomEnd = 0.dp,
                        )
                    }

                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .offset { IntOffset(currentX.roundToPx(), 0) }
                            .size(width = currentW, height = currentH)
                            .clip(morphShape),
                ) {
                    // Extend the glass background past the bottom edge so liquidGlass's bottom rim
                    // is pushed off-screen and the pill bleeds seamlessly into the bottom edge.
                    if (t < 0.85f) {
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.TopStart)
                                    .fillMaxWidth()
                                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                    .height(currentH + bottomOvershoot)
                                    .then(
                                        if (pillGlass) {
                                            Modifier
                                                .liquidGlass(
                                                    shape = glassBgShape,
                                                    ignoreGlobalToggle = true,
                                                    tintOverride = lyricsGlassTint,
                                                    tintAlpha = if (isDominantTheme) 0.42f else 0.34f,
                                                    edgeBoost = 1.25f,
                                                    materialTint = true,
                                                ).background(lyricsFrostOverlayColor, glassBgShape)
                                        } else {
                                            Modifier.background(plainPillColor.copy(alpha = 0.92f))
                                        },
                                    ),
                        )
                    }
                    // Collapsed bottom Lyrics pill content ("Lyrics" + expand icon) — tap or swipe/flick up
                    if (t < 0.5f) {
                        val expandLabel = stringResource(CommonR.string.lyrics_cd_expand)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .pointerInput(travelPx) {
                                        val tracker = VelocityTracker()
                                        detectVerticalDragGestures(
                                            onDragStart = { tracker.resetTracking() },
                                            onDragCancel = { settleLyrics(0f) },
                                            onDragEnd = { settleLyrics(-tracker.calculateVelocity().y / travelPx) },
                                            onVerticalDrag = { change, dragAmount ->
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                change.consume()
                                                val next = (lyricsExpansion.value - dragAmount / travelPx).coerceIn(0f, 1f)
                                                scope.launch { lyricsExpansion.snapTo(next) }
                                            },
                                        )
                                    }.clickable(
                                        enabled = !lyricsExpanded,
                                        role = Role.Button,
                                        onClickLabel = expandLabel,
                                        onClick = { lyricsExpanded = true },
                                    ).padding(horizontal = Spacing.lg)
                                    .graphicsLayer {
                                        alpha = (1f - t * 3f).coerceIn(0f, 1f)
                                    },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(CommonR.string.queue_tab_lyrics),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = lyricsPillTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = expandLabel,
                                tint = lyricsPillIconColor,
                                modifier = Modifier.size(IconSize.small),
                            )
                        }
                    }

                    // Expanded full-screen lyrics view — swipe/flick down (or flick header up) to close
                    if (t > 0.12f) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .nestedScroll(lyricsNestedScroll)
                                    .graphicsLayer {
                                        alpha = ((t - 0.12f) / 0.55f).coerceIn(0f, 1f)
                                    },
                        ) {
                            CoverLyricsOverlay(
                                song = song,
                                lyrics = lyrics.value,
                                position = position,
                                isPlaying = isPlaying,
                                actions = lyricsActions,
                                colors = lyricsColors,
                                onSeek = { playbackRepository.seekTo(it) },
                                onPlayPause = {
                                    if (isPlaying) playbackRepository.pause() else playbackRepository.play()
                                },
                                onPrevious = { playbackRepository.skipPrevious() },
                                onNext = { playbackRepository.skipNext() },
                                onCollapse = { lyricsExpanded = false },
                                headerModifier =
                                    Modifier.pointerInput(travelPx) {
                                        val tracker = VelocityTracker()
                                        var dragSign = -1f
                                        var initialized = false
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                tracker.resetTracking()
                                                initialized = false
                                                dragSign = -1f
                                            },
                                            onDragCancel = { settleLyrics(0f) },
                                            onDragEnd = {
                                                val v = dragSign * tracker.calculateVelocity().y / travelPx
                                                if (abs(v) > 0.85f || lyricsExpansion.value < 0.65f) {
                                                    settleLyrics(if (v < 0f) v else -1.2f)
                                                } else {
                                                    settleLyrics(0f)
                                                }
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                if (!initialized && dragAmount != 0f) {
                                                    // Both flick/drag down AND flick/drag up on the header collapse.
                                                    dragSign = if (dragAmount < 0f) 1f else -1f
                                                    initialized = true
                                                }
                                                change.consume()
                                                val next = (lyricsExpansion.value + dragSign * dragAmount / travelPx).coerceIn(0f, 1f)
                                                scope.launch { lyricsExpansion.snapTo(next) }
                                            },
                                        )
                                    },
                                shape = morphShape,
                                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun CoverSeekSection(
    position: State<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    accent: Color,
    timestampColor: Color,
    timestampFontSizeSp: Float,
    reduceMotion: Boolean,
    disableGlow: Boolean,
    onSeek: (Long) -> Unit,
) {
    var previewMs by remember { mutableStateOf<Long?>(null) }
    val locale = AppLocaleManager.activeLocale(LocalContext.current)
    val timestampStyle =
        MaterialTheme.typography.labelMedium.copy(
            fontSize = timestampFontSizeSp.sp,
            fontWeight = FontWeight.Medium,
        )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val elapsed = (previewMs ?: position.value).coerceIn(0L, durationMs)
            Text(
                text = LocaleFormatters.formatDurationClock(elapsed, locale),
                style = timestampStyle,
                color = timestampColor,
            )
            Text(
                text = LocaleFormatters.formatDurationClock(durationMs, locale),
                style = timestampStyle,
                color = timestampColor,
            )
        }
        LinearSeekBar(
            position = position,
            isPlaying = isPlaying,
            previewPositionMs = previewMs,
            durationMs = durationMs,
            bookmarkPositions = emptyList(),
            loop = null,
            accent = accent,
            track = Color.White.copy(alpha = 0.24f),
            bookmarkColor = Color.White.copy(alpha = 0.8f),
            reduceMotion = reduceMotion,
            onPreview = { previewMs = it },
            onSeek = onSeek,
            disableGlow = disableGlow,
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun CoverTransportRow(
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    isPlaying: Boolean,
    accentColor: Color,
    iconInk: Color,
    playCircleColor: Color,
    playTriangleColor: Color,
    metrics: CoverScreenMetrics,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalMinimumInteractiveComponentSize provides metrics.transportButtonSize,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressIconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.size(metrics.transportButtonSize),
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription =
                        stringResource(
                            if (shuffleEnabled) CommonR.string.player_cd_shuffle_on else CommonR.string.player_cd_shuffle_off,
                        ),
                    tint = if (shuffleEnabled) accentColor else iconInk.copy(alpha = 0.78f),
                    modifier = Modifier.size(metrics.transportIconSize),
                )
            }
            PressIconButton(
                onClick = onPrevious,
                nudge = -1,
                modifier = Modifier.size(metrics.transportButtonSize),
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = stringResource(CommonR.string.cd_previous_track),
                    tint = iconInk,
                    modifier = Modifier.size(metrics.transportIconSize),
                )
            }
            FilledIconButton(
                onClick = onPlayPause,
                shape = CircleShape,
                modifier = Modifier.size(metrics.playButtonSize),
                colors =
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = playCircleColor,
                        contentColor = playTriangleColor,
                    ),
            ) {
                SwapIcon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow) { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(if (isPlaying) CommonR.string.cd_pause else CommonR.string.cd_play),
                        modifier = Modifier.size(metrics.playIconSize),
                    )
                }
            }
            PressIconButton(
                onClick = onNext,
                nudge = 1,
                modifier = Modifier.size(metrics.transportButtonSize),
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = stringResource(CommonR.string.cd_next_track),
                    tint = iconInk,
                    modifier = Modifier.size(metrics.transportIconSize),
                )
            }
            PressIconButton(
                onClick = onCycleRepeat,
                modifier = Modifier.size(metrics.transportButtonSize),
            ) {
                SwapIcon(if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat) { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription =
                            stringResource(
                                when (repeatMode) {
                                    RepeatMode.OFF -> CommonR.string.player_cd_repeat_off
                                    RepeatMode.ALL -> CommonR.string.player_cd_repeat_all
                                    RepeatMode.ONE -> CommonR.string.player_cd_repeat_one
                                },
                            ),
                        tint = if (repeatMode != RepeatMode.OFF) accentColor else iconInk.copy(alpha = 0.78f),
                        modifier = Modifier.size(metrics.transportIconSize),
                    )
                }
            }
        }
    }
}

private fun RepeatMode.nextMode(): RepeatMode =
    when (this) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
    }

@Composable
private fun CoverEmptyState(
    hasAudioPermission: Boolean,
    onShufflePlayLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(44.dp),
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            text = "Unfold for library",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (hasAudioPermission) {
            Spacer(modifier = Modifier.height(Spacing.md))
            Button(onClick = onShufflePlayLibrary) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(stringResource(CommonR.string.library_cd_shuffle_play))
            }
        }
    }
}

@Preview(name = "Z Flip 5/6 Cover", widthDp = 360, heightDp = 374, showBackground = true)
@Preview(name = "Z Flip 7 Cover", widthDp = 440, heightDp = 486, showBackground = true)
@Preview(name = "Moto Razr Cover", widthDp = 411, heightDp = 485, showBackground = true)
@Composable
private fun CoverEmptyStatePreview() {
    ErhuTheme {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CoverEmptyState(
                hasAudioPermission = true,
                onShufflePlayLibrary = {},
                modifier = Modifier.fillMaxSize().padding(Spacing.xl),
            )
        }
    }
}
