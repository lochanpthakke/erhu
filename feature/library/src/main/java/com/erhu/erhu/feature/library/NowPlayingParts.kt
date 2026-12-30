package com.erhu.erhu.feature.library

import com.erhu.erhu.core.designsystem.component.metadataMarquee
import com.erhu.erhu.core.model.MetadataTextField

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.luminance
import com.erhu.erhu.core.designsystem.theme.LocalCustomColors
import com.erhu.erhu.core.designsystem.theme.LocalIsDominantColorTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.database.repository.AnimatedArtworkRepository
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.LocalUseStarFavoriteIcon
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.component.favoriteIcon
import com.erhu.erhu.core.designsystem.component.pressScale
import com.erhu.erhu.core.designsystem.component.selectionJiggle
import com.erhu.erhu.core.designsystem.foundation.ComponentSize
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.model.Artist
import com.erhu.erhu.core.model.PlaybackState
import com.erhu.erhu.core.model.RepeatMode
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.feature.library.PlayerTransitionState
import com.erhu.erhu.feature.library.components.AnimatedAlbumCoverPlayer
import com.erhu.erhu.feature.library.components.CoverVideoHost
import com.erhu.erhu.feature.library.components.rememberAnimatedArtworkPath
import kotlin.math.abs

/*
 * Now Playing's building blocks: the carousel's artwork card, the title, the favourite button and
 * the transport row.
 */

/** Reports the embedded Now Playing artwork bounds as the hero transition origin/target. */
val LocalEmbeddedMiniArtworkBounds = staticCompositionLocalOf<((Rect) -> Unit)?> { null }

/** The current card's share of the screen width (the neighbours peek in beside it). */
private const val CARD_WIDTH_FRACTION = 0.8f

/** Inset between the card's edge and its artwork / metadata. */
private val CARD_PADDING = 10.dp

/** The card's corners: the artwork's corners plus the inset, so the two curves run parallel. */
private val CARD_SHAPE = RoundedCornerShape(Radius.large + CARD_PADDING)

/** Title and artist lines with their gaps; the album line adds its own height when shown. */
private val METADATA_HEIGHT = 62.dp
private val ALBUM_LINE_HEIGHT = 18.dp

/** Only carousels at least this tall show the album line. */
private val ALBUM_LINE_MIN_HEIGHT = 340.dp

/** Never smaller than this, even on very short screens. */
private val MIN_ART_SIDE = 140.dp

private const val ALBUM_ALPHA = 0.8f

/** How dark a neighbour card gets one place away from the centre. */
private const val SIDE_CARD_DIM = 0.45f

/** A toggle that is off: its icon dimmed. */
private const val INACTIVE_ALPHA = 0.6f

private const val CARD_FADE_START = 0.35f
private const val CARD_FADE_SPAN = 0.45f

/**
 * One card of the carousel: the artwork with the track's title, artist and album beneath it, as
 * one rounded card. It takes the room it is given: the artwork is as large as the width and height
 * allow, and the album line shows only when there is height for it.
 *
 * The complete current card travels as one composition and carries the favourite button;
 * neighbours are dimmed with their distance and select their track when tapped.
 */
@Composable
@Suppress("LongMethod", "LongParameterList")
internal fun CarouselCard(
    track: Song,
    isCurrent: Boolean,
    distance: () -> Float,
    transition: PlayerTransitionState?,
    isFavorite: State<Boolean>,
    onToggleFavorite: () -> Unit,
    onSelect: () -> Unit,
    /** Plays the current card's animated cover (when the album has one). */
    isPlaying: Boolean = false,
    libraryRepository: LibraryRepository? = null,
    animatedArtworkRepository: AnimatedArtworkRepository? = null,
    /** Now Playing's one cover video, handed from card to card (see CoverVideoHost). */
    coverVideo: CoverVideoHost? = null,
    /** False while the neighbours are stacked behind the current card: a tap there must not reach them. */
    selectable: Boolean = true,
    onOpenArtist: ((Long) -> Unit)? = null,
    onOpenAlbum: ((Long) -> Unit)? = null,
    customArtworkPath: String? = null,
    isCustomAnimated: Boolean = false,
    isCarouselMoving: () -> Boolean = { false },
) {
    // Defer Room navigation-link queries until track-change card motion settles so they never
    // run SQLite reads or recompose CardMetadata during swipe frames.
    val artists by produceState<List<Artist>>(initialValue = emptyList(), isCurrent, libraryRepository, track.id) {
        if (isCurrent && libraryRepository != null) {
            kotlinx.coroutines.delay(TRACK_CHANGE_SETTLE_MS)
            libraryRepository.getArtistsForSong(track.id).collect { value = it }
        } else {
            value = emptyList()
        }
    }
    val albumId by produceState<Long?>(initialValue = null, isCurrent, libraryRepository, track.id) {
        if (isCurrent && libraryRepository != null) {
            kotlinx.coroutines.delay(TRACK_CHANGE_SETTLE_MS)
            libraryRepository.getAlbumIdForSong(track.id).collect { value = it }
        } else {
            value = null
        }
    }

    val available = LocalCarouselAvailableSize.current
    if (available != DpSize.Unspecified) {
        CarouselCardBody(
            maxWidth = available.width,
            maxHeight = available.height,
            track = track,
            isCurrent = isCurrent,
            distance = distance,
            transition = transition,
            isFavorite = isFavorite,
            onToggleFavorite = onToggleFavorite,
            onSelect = onSelect,
            isPlaying = isPlaying,
            libraryRepository = libraryRepository,
            animatedArtworkRepository = animatedArtworkRepository,
            coverVideo = coverVideo,
            selectable = selectable,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            customArtworkPath = customArtworkPath,
            isCustomAnimated = isCustomAnimated,
            isCarouselMoving = isCarouselMoving,
            artists = artists,
            albumId = albumId,
        )
    } else {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            CarouselCardBody(
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                track = track,
                isCurrent = isCurrent,
                distance = distance,
                transition = transition,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onSelect = onSelect,
                isPlaying = isPlaying,
                libraryRepository = libraryRepository,
                animatedArtworkRepository = animatedArtworkRepository,
                coverVideo = coverVideo,
                selectable = selectable,
                onOpenArtist = onOpenArtist,
                onOpenAlbum = onOpenAlbum,
                customArtworkPath = customArtworkPath,
                isCustomAnimated = isCustomAnimated,
                isCarouselMoving = isCarouselMoving,
                artists = artists,
                albumId = albumId,
            )
        }
    }
}

@Composable
@Suppress("LongMethod", "LongParameterList")
private fun CarouselCardBody(
    maxWidth: Dp,
    maxHeight: Dp,
    track: Song,
    isCurrent: Boolean,
    distance: () -> Float,
    transition: PlayerTransitionState?,
    isFavorite: State<Boolean>,
    onToggleFavorite: () -> Unit,
    onSelect: () -> Unit,
    isPlaying: Boolean,
    libraryRepository: LibraryRepository?,
    animatedArtworkRepository: AnimatedArtworkRepository?,
    coverVideo: CoverVideoHost?,
    selectable: Boolean,
    onOpenArtist: ((Long) -> Unit)?,
    onOpenAlbum: ((Long) -> Unit)?,
    customArtworkPath: String?,
    isCustomAnimated: Boolean,
    isCarouselMoving: () -> Boolean,
    artists: List<Artist>,
    albumId: Long?,
) {
    val showAlbum = maxHeight >= ALBUM_LINE_MIN_HEIGHT
    val metadataHeight = if (showAlbum) METADATA_HEIGHT + ALBUM_LINE_HEIGHT else METADATA_HEIGHT
    val artSide =
        minOf(maxWidth * CARD_WIDTH_FRACTION - CARD_PADDING * 2, maxHeight - metadataHeight - CARD_PADDING * 2)
            .coerceAtLeast(MIN_ART_SIDE)
    val colors = rememberCardColors(track, changeDelayMs = TRACK_CHANGE_SETTLE_MS, delayInitialMiss = true)
    val inset = with(LocalDensity.current) { CARD_PADDING.toPx() }
    val embeddedBoundsReporter = LocalEmbeddedMiniArtworkBounds.current
    val playTrackLabel = stringResource(R.string.player_cd_play_track)
    val selectInteraction = remember { MutableInteractionSource() }
    val select =
        if (isCurrent || !selectable) {
            Modifier
        } else {
            Modifier.clickable(
                interactionSource = selectInteraction,
                indication = null,
                onClickLabel = playTrackLabel,
                onClick = onSelect,
            )
        }
    // Single unified tree across current and neighbour roles so TrackCarousel's song key
    // preserves the card's glassPanel, shadow, artwork, and metadata across every track handoff.
    Box(
        modifier =
            Modifier
                .width(artSide + CARD_PADDING * 2)
                .then(select)
                .onSizeChanged {
                    if (isCurrent && transition != null) {
                        val newSize = Size(it.width.toFloat(), it.height.toFloat())
                        if (transition.cardSize != newSize) {
                            transition.cardSize = newSize
                        }
                        if (transition.cardArtworkInset != inset) {
                            transition.cardArtworkInset = inset
                        }
                    }
                },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha =
                            if (isCurrent && transition != null) {
                                ((transition.fraction - CARD_FADE_START) / CARD_FADE_SPAN).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                    }.carouselCardSurface(colors, CARD_SHAPE, infoTop = CARD_PADDING + artSide)
                    .padding(CARD_PADDING),
        ) {
            Spacer(modifier = Modifier.size(artSide))
            LyricsSurfaceTheme(colors) {
                CardMetadata(
                    track = track,
                    showAlbum = showAlbum,
                    favorite = if (isCurrent) ({ FavoriteButton(isFavorite.value, track.id, onToggleFavorite) }) else null,
                    modifier = Modifier.height(metadataHeight),
                    artists = artists,
                    albumId = albumId,
                    onOpenArtist = if (isCurrent) onOpenArtist else null,
                    onOpenAlbum = if (isCurrent) onOpenAlbum else null,
                    enableMarquee = isCurrent,
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .padding(top = CARD_PADDING)
                    .size(artSide)
                    .onGloballyPositioned { coordinates ->
                        if (!isCurrent || isCarouselMoving()) return@onGloballyPositioned
                        val bounds = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
                        if (bounds.width > 0f) {
                            if (transition != null && transition.measuredCardArtworkBounds != bounds) {
                                // Where the artwork really is, also when the page has scrolled it partly or fully
                                // off screen: boundsInRoot() clips to what is visible, so a close from the lyrics
                                // started the artwork from a cut-off box, or from its old resting place.
                                transition.measuredCardArtworkBounds = bounds
                            } else if (transition == null && embeddedBoundsReporter != null) {
                                embeddedBoundsReporter(bounds)
                            }
                        }
                    },
        ) {
            HeroAnimatedArtwork(
                song = track,
                isCurrent = isCurrent,
                isPlaying = isPlaying,
                libraryRepository = libraryRepository,
                animatedArtworkRepository = animatedArtworkRepository,
                coverVideo = coverVideo,
                customArtworkPath = customArtworkPath,
                isCustomAnimated = isCustomAnimated,
                deferArtworkWhile = if (!isCurrent) isCarouselMoving else null,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .playerArtworkTravel(if (isCurrent) transition else null),
            )
        }

        // Neighbour dim overlay as its own graphicsLayer sibling so distance changes never
        // invalidate the card's glassPanel / shadow / artwork RenderNodes during a swipe.
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = if (isCurrent) 0f else abs(distance()).coerceAtMost(1f) * SIDE_CARD_DIM
                        shape = CARD_SHAPE
                        clip = true
                    }.background(Color.Black),
        )
    }
}

/** Title, artist and (when there is room) album under the artwork; long names end in an ellipsis. */
@Composable
internal fun CardMetadata(
    track: Song,
    showAlbum: Boolean,
    favorite: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    artists: List<Artist> = emptyList(),
    albumId: Long? = null,
    onOpenArtist: ((Long) -> Unit)? = null,
    onOpenAlbum: ((Long) -> Unit)? = null,
    startPadding: Dp = Spacing.xs,
    fontSizeBoostSp: Float = 0f,
    enableMarquee: Boolean = true,
) {
    val boostSp: (androidx.compose.ui.text.TextStyle) -> androidx.compose.ui.text.TextStyle = { style ->
        if (fontSizeBoostSp > 0f) {
            style.copy(
                fontSize = androidx.compose.ui.unit.TextUnit(style.fontSize.value + fontSizeBoostSp, androidx.compose.ui.unit.TextUnitType.Sp),
                lineHeight = androidx.compose.ui.unit.TextUnit(style.lineHeight.value + fontSizeBoostSp, androidx.compose.ui.unit.TextUnitType.Sp),
            )
        } else {
            style
        }
    }
    val titleStyle = boostSp(MaterialTheme.typography.titleLarge)
    val artistStyle = boostSp(MaterialTheme.typography.bodyMedium)
    val albumStyle = boostSp(MaterialTheme.typography.labelMedium)
    Row(
        modifier = modifier.fillMaxWidth().padding(start = startPadding, top = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                modifier = Modifier.metadataMarquee(MetadataTextField.SONG_TITLE, active = enableMarquee),
                text = track.title,
                style = titleStyle,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (artists.size > 1 && onOpenArtist != null) {
                val annotatedString =
                    remember(artists) {
                        buildAnnotatedString {
                            artists.forEachIndexed { index, artist ->
                                if (index > 0) {
                                    append(", ")
                                }
                                pushStringAnnotation(tag = "artist_id", annotation = artist.id.toString())
                                append(artist.name)
                                pop()
                            }
                        }
                    }
                var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                Text(
                    text = annotatedString,
                    style = artistStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { textLayoutResult = it },
                    modifier =
                        Modifier.metadataMarquee(com.erhu.erhu.core.model.MetadataTextField.ARTIST, active = enableMarquee).pointerInput(annotatedString) {
                            detectTapGestures { offset ->
                                val layout = textLayoutResult ?: return@detectTapGestures
                                val charOffset = layout.getOffsetForPosition(offset)
                                val annotation =
                                    annotatedString.getStringAnnotations("artist_id", charOffset, charOffset).firstOrNull()
                                if (annotation != null) {
                                    annotation.item.toLongOrNull()?.let { onOpenArtist(it) }
                                }
                            }
                        },
                )
            } else {
                val singleArtistId = artists.singleOrNull()?.id
                val artistModifier =
                    Modifier.metadataMarquee(MetadataTextField.ARTIST, active = enableMarquee).then(
                        if (singleArtistId != null && onOpenArtist != null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onOpenArtist(singleArtistId) },
                            )
                        } else {
                            Modifier
                        },
                    )
                Text(
                    modifier = artistModifier,
                    text = track.artist,
                    style = artistStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (showAlbum && track.album.isNotBlank()) {
                Text(
                    text = track.album,
                    style = albumStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = ALBUM_ALPHA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier.metadataMarquee(MetadataTextField.ALBUM_TITLE, active = enableMarquee).then(
                            if (albumId != null && onOpenAlbum != null) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onOpenAlbum(albumId) },
                                )
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
        favorite?.invoke()
    }
}

@Composable
internal fun FavoriteButton(
    isFavorite: Boolean,
    songId: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val useStar = LocalUseStarFavoriteIcon.current
    PressIconButton(onClick = onClick, modifier = modifier) {
        val customIcon = LocalCustomColors.current.takeIf { it.enabled }?.iconColor
        val heartColor =
            animatedStateColor(
                if (isFavorite) MaterialTheme.colorScheme.primary else (customIcon ?: MaterialTheme.colorScheme.onSurface),
                label = "favoriteTint",
            )
        Box(Modifier.selectionJiggle(isFavorite, identity = songId, expressive = true)) {
            Icon(
                imageVector = favoriteIcon(isFavorite),
                contentDescription = stringResource(if (isFavorite) R.string.song_cd_favorite_remove else R.string.song_cd_favorite_add),
                tint = heartColor,
                modifier = if (useStar) Modifier.size(STAR_FAVORITE_ICON_SIZE) else Modifier,
            )
        }
    }
}

private val STAR_FAVORITE_ICON_SIZE = 27.6.dp

/**
 * Shuffle, previous, play / pause (the centrepiece), next, repeat: the player's real state and
 * commands. Below them, under shuffle, play / pause and repeat, the secondary actions: add the
 * playing song to a playlist, the album stack toggle and the queue. Both rows share one grid of
 * five equal columns, so every control is evenly spaced and the layout is symmetrical around play / pause.
 */
@Composable
@Suppress("LongParameterList", "LongMethod")
internal fun TransportControls(
    playbackState: PlaybackState,
    isPlaying: Boolean,
    onShuffle: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onQueue: () -> Unit,
    onRepeat: () -> Unit,
    /** Whether the neighbour cards are stacked into one behind the current card. */
    stacked: Boolean,
    onToggleStack: () -> Unit,
    stackProgress: () -> Float = { if (stacked) 1f else 0f },
    modifier: Modifier = Modifier,
    showUtilityRow: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slot {
                ToggleIconButton(active = playbackState.shuffleModeEnabled, onClick = onShuffle) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription =
                            stringResource(
                                if (playbackState.shuffleModeEnabled) R.string.player_cd_shuffle_on else R.string.player_cd_shuffle_off,
                            ),
                    )
                }
            }
            Slot {
                PressIconButton(onClick = onPrevious, nudge = -1) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous_track),
                        modifier = Modifier.size(IconSize.large),
                    )
                }
            }
            Slot {
                val playInteraction = rememberInteraction()
                val isLightScreen = MaterialTheme.colorScheme.background.luminance() > 0.5f
                val isDominantTheme = LocalIsDominantColorTheme.current
                val customColors = LocalCustomColors.current
                val customAccent = customColors.takeIf { it.enabled }?.iconColor
                val playCircleColor =
                    when {
                        isLightScreen -> Color.White
                        customAccent != null -> MaterialTheme.colorScheme.surfaceVariant
                        isDominantTheme -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    }
                val playGlyphColor =
                    when {
                        customAccent != null -> customAccent
                        isLightScreen -> Color(0xFF121212)
                        isDominantTheme -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onPrimary
                    }
                FilledIconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(ComponentSize.primaryButton).pressScale(playInteraction, pressedScale = 0.92f),
                    shape = CircleShape,
                    colors =
                        IconButtonDefaults.filledIconButtonColors(
                            containerColor = playCircleColor,
                            contentColor = playGlyphColor,
                        ),
                    interactionSource = playInteraction,
                ) {
                    Box {
                        SwapIcon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                modifier = Modifier.size(IconSize.hero),
                            )
                        }
                    }
                }
            }
            Slot {
                PressIconButton(onClick = onNext, enabled = hasNext(playbackState), nudge = 1) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.cd_next_track),
                        modifier = Modifier.size(IconSize.large),
                    )
                }
            }
            Slot {
                ToggleIconButton(
                    active = playbackState.repeatMode != RepeatMode.OFF,
                    feedbackValue = playbackState.repeatMode,
                    onClick = onRepeat,
                ) {
                    SwapIcon(if (playbackState.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat) {
                        Icon(
                            imageVector = it,
                            contentDescription =
                                stringResource(
                                    when (playbackState.repeatMode) {
                                        RepeatMode.OFF -> R.string.player_cd_repeat_off
                                        RepeatMode.ALL -> R.string.player_cd_repeat_all
                                        RepeatMode.ONE -> R.string.player_cd_repeat_one
                                    },
                                ),
                        )
                    }
                }
            }
        }
        if (showUtilityRow) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Slot {
                    PressIconButton(onClick = onAddToPlaylist) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.playlist_add_to_title))
                    }
                }
                // The actions sit under shuffle, play / pause and repeat; the columns between stay empty.
                Slot {}
                Slot {
                    PressIconButton(onClick = onToggleStack) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = if (!stacked) stringResource(R.string.player_cd_stack_albums) else null,
                                modifier = Modifier.graphicsLayer { alpha = 1f - stackProgress().coerceIn(0f, 1f) },
                            )
                            Icon(
                                imageVector = Icons.Default.ViewCarousel,
                                contentDescription = if (stacked) stringResource(R.string.player_cd_unstack_albums) else null,
                                modifier = Modifier.graphicsLayer { alpha = stackProgress().coerceIn(0f, 1f) },
                            )
                        }
                    }
                }
                Slot {}
                Slot {
                    PressIconButton(onClick = onQueue) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.player_menu_queue),
                        )
                    }
                }
            }
        }
    }
}

/** One column of the controls grid: an equal share of the row, its control centred. */
@Composable
private fun RowScope.Slot(content: @Composable () -> Unit) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { content() }
}

/** The system's "remove animations" (animator duration scale 0): the carousel then slides without turning. */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
private fun ToggleIconButton(
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    feedbackValue: Any = active,
    content: @Composable () -> Unit,
) {
    val contentColor = LocalContentColor.current
    val foreground =
        animatedStateColor(
            if (active) contentColor else contentColor.copy(alpha = contentColor.alpha * INACTIVE_ALPHA),
            label = "toggleForeground",
        )
    PressIconButton(onClick = onClick, modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .selectionJiggle(feedbackValue)
                    .padding(6.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides foreground) {
                content()
            }
        }
    }
}

private fun hasNext(state: PlaybackState): Boolean =
    state.queue.size > 1 && (state.shuffleModeEnabled || state.repeatMode == RepeatMode.ALL || state.currentIndex < state.queue.lastIndex)

/**
 * The card's artwork: on the current card, the album's animated cover when one has been fetched
 * (moving while [isPlaying]); neighbours and albums without one show the still artwork. Only the
 * current card ever has a video player.
 */
@Composable
internal fun HeroAnimatedArtwork(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    libraryRepository: LibraryRepository?,
    animatedArtworkRepository: AnimatedArtworkRepository?,
    modifier: Modifier = Modifier,
    coverVideo: CoverVideoHost? = null,
    customArtworkPath: String? = null,
    isCustomAnimated: Boolean = false,
    deferArtworkWhile: (() -> Boolean)? = null,
) {
    val description =
        if (isCurrent) {
            stringResource(R.string.cd_album_artwork)
        } else {
            stringResource(R.string.player_cd_track_by_artist, song.title, song.artist)
        }
    // Single unified tree so SongArtwork keeps its measured sizePx and loaded hardware bitmap
    // across neighbour <-> current handoffs without flashing a low-res fallback or re-decoding.
    Box(modifier = modifier) {
        SongArtwork(
            song = song,
            contentDescription = description,
            customArtworkPath = customArtworkPath,
            isAnimated = isCustomAnimated,
            deferUpdateWhile = if (!isCurrent) deferArtworkWhile else null,
            modifier = Modifier.fillMaxSize(),
        )
        if (isCurrent && customArtworkPath.isNullOrBlank() && animatedArtworkRepository != null && libraryRepository != null) {
            AnimatedCoverOverlay(
                song = song,
                isPlaying = isPlaying,
                libraryRepository = libraryRepository,
                animatedArtworkRepository = animatedArtworkRepository,
                coverVideo = coverVideo,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Optional playlist custom live cover path overriding album live covers when enabled in Audio & Playback settings. */
val LocalOverrideLiveCoverPath = androidx.compose.runtime.compositionLocalOf<String?> { null }

@Composable
private fun AnimatedCoverOverlay(
    song: Song,
    isPlaying: Boolean,
    libraryRepository: LibraryRepository,
    animatedArtworkRepository: AnimatedArtworkRepository,
    coverVideo: CoverVideoHost?,
    modifier: Modifier = Modifier,
) {
    val overridePath = LocalOverrideLiveCoverPath.current
    // Deferred until track-change card motion settles so animated-cover Room queries don't compete with swipes.
    val albumId by produceState<Long?>(initialValue = null, libraryRepository, song.id) {
        kotlinx.coroutines.delay(TRACK_CHANGE_SETTLE_MS)
        libraryRepository.getAlbumIdForSong(song.id).collect { value = it }
    }
    val transition = LocalPlayerTransition.current
    val visible by remember(transition) {
        derivedStateOf { transition == null || transition.fraction > 0f }
    }
    val settled by remember(transition) {
        derivedStateOf { transition == null || transition.isSettledOpen }
    }
    var showVideo by remember(transition) { mutableStateOf(transition == null) }
    LaunchedEffect(visible, settled) {
        if (!visible) {
            showVideo = false
        } else if (settled) {
            showVideo = true
        }
    }
    val livePath = overridePath ?: rememberAnimatedArtworkPath(albumId, animatedArtworkRepository)
    val activePath = livePath.takeIf { showVideo && visible } ?: return
    AnimatedAlbumCoverPlayer(
        filePath = activePath,
        isPlaying = true,
        modifier = modifier,
        host = coverVideo,
    ) {}
}
