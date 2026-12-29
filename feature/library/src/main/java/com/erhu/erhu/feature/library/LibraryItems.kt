package com.erhu.erhu.feature.library

import com.erhu.erhu.core.designsystem.component.metadataMarquee
import com.erhu.erhu.core.model.MetadataTextField

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.erhu.erhu.core.designsystem.artwork.AlbumArtwork
import com.erhu.erhu.core.designsystem.artwork.ArtistArtwork
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.ARTWORK_PRESSED_SCALE
import com.erhu.erhu.core.designsystem.component.pressScale
import com.erhu.erhu.core.designsystem.foundation.ArtworkSize
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Radius
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.foundation.TextStyles
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.model.Album
import com.erhu.erhu.core.model.Artist
import com.erhu.erhu.core.model.Playlist
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.common.R as CommonR

/*
 * Library content items (Tracks, Favorites, Albums, Artists). Rows share one
 * structure — 48 dp leading visual, a strong title, one quiet secondary line —
 * and sit directly on the screen background: no cards, borders or dividers.
 */

/** Separator between pieces of secondary metadata. */
private const val META_SEPARATOR = " · "

/**
 * A track in the library: artwork, title (accent colour when it is the playing
 * song), "artist · album", then [trailing] actions.
 */
@Composable
fun TrackRow(
    song: Song,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showTrackNumber: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    LibraryRow(
        title = song.title,
        subtitle = "",
        subtitleContent = {
            com.erhu.erhu.core.designsystem.component.MetadataSubtitle(song.artist, song.album, TextStyles.listSubtitle, MaterialTheme.colorScheme.onSurfaceVariant)
        },
        isHighlighted = isCurrent,
        onClick = onClick,
        onLongClick = onLongClick,
        isSelected = isSelected,
        modifier = modifier,
        leading = {
            if (leadingContent != null) {
                leadingContent()
            } else if (showTrackNumber && song.trackNumber > 0) {
                Box(
                    modifier = Modifier.size(ArtworkSize.list),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = song.trackNumber.toString(),
                        style = TextStyles.itemTitle,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                SongArtwork(
                    song = song,
                    modifier =
                        Modifier
                            .size(ArtworkSize.list)
                            .clip(Radius.smallShape),
                )
            }
        },
        trailing = trailing,
    )
}

/** An artist: monogram avatar, name, "n songs · n albums". */
@Composable
fun ArtistRow(
    artist: Artist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LibraryRow(
        title = artist.name,
        titleField = MetadataTextField.ARTIST,
        subtitle = "${songCountText(artist.songCount)}$META_SEPARATOR${albumCountText(artist.albumCount)}",
        isHighlighted = false,
        onClick = onClick,
        // No action buttons: the text keeps the same gutter as the leading side.
        endInset = Spacing.screenGutter,
        modifier = modifier,
        leading = { ArtistMonogram(name = artist.name) },
    )
}

/** An album tile for the artwork grid: square cover, title, artist. Width comes from the grid. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumTile(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
) {
    // Not clipped to a rounded shape: the corner would cut into the first glyph of
    // the bottom text line. Only the artwork is rounded.
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Column(
        modifier =
            modifier.combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick =
                    onLongClick?.let { longClick ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            longClick()
                        }
                    },
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .pressScale(interaction, ARTWORK_PRESSED_SCALE)
                    .clip(Radius.mediumShape)
                    .then(
                        if (isSelected) {
                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, Radius.mediumShape)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            AlbumArtwork(
                artworkUri = album.artworkUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            if (selectionMode) {
                TileSelectionBadge(
                    isSelected = isSelected,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            modifier = Modifier.metadataMarquee(MetadataTextField.ALBUM_TITLE),
            text = album.title,
            style = TextStyles.tileTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            modifier = Modifier.metadataMarquee(MetadataTextField.ARTIST),
            text = album.artist,
            style = TextStyles.tileSubtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A playlist's cover: the user's own artwork, or the default playlist cover. */
@Composable
fun PlaylistCover(
    playlist: Playlist,
    modifier: Modifier = Modifier,
) {
    AlbumArtwork(
        artworkUri = playlist.artworkUri,
        contentDescription = null,
        placeholderIcon = Icons.AutoMirrored.Filled.QueueMusic,
        modifier = modifier,
    )
}

/** Artwork-first playlist card, the same treatment as [AlbumTile]. */
@Composable
fun PlaylistTile(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(modifier = modifier.clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)) {
        PlaylistCover(
            playlist = playlist,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .pressScale(interaction, ARTWORK_PRESSED_SCALE)
                    .clip(Radius.mediumShape),
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            text = playlist.name,
            style = TextStyles.tileTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = songCountText(playlist.songCount),
            style = TextStyles.tileSubtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** First cell of the playlist grid: same footprint as a playlist card. */
@Composable
fun NewPlaylistTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(modifier = modifier.clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .pressScale(interaction, ARTWORK_PRESSED_SCALE)
                    .clip(Radius.mediumShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(IconSize.large),
            )
        }
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(text = stringResource(CommonR.string.playlist_new), style = TextStyles.tileTitle, maxLines = 1)
    }
}

/**
 * An artist tile for the artwork grid: a circular artist picture (or a large
 * monogram when there is none), the name, and song / album counts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistTile(
    artist: Artist,
    artworkUri: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Column(
        modifier =
            modifier.combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick =
                    onLongClick?.let { longClick ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            longClick()
                        }
                    },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .pressScale(interaction, ARTWORK_PRESSED_SCALE),
        ) {
            ArtistArtwork(
                artworkUri = artworkUri,
                artistName = artist.name,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isSelected) {
                                Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
            )
            if (selectionMode) {
                TileSelectionBadge(
                    isSelected = isSelected,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            modifier = Modifier.metadataMarquee(MetadataTextField.ARTIST),
            text = artist.name,
            style = TextStyles.tileTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "${songCountText(artist.songCount)}$META_SEPARATOR${albumCountText(artist.albumCount)}",
            style = TextStyles.tileSubtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TileSelectionBadge(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.surface else Color.Black.copy(alpha = 0.45f),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryRow(
    title: String,
    subtitle: String,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    // Trailing icon buttons carry their own padding, so rows with actions use a small end inset.
    endInset: Dp = Spacing.xs,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    titleField: MetadataTextField = MetadataTextField.SONG_TITLE,
    subtitleContent: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (isSelected) {
                        Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    } else {
                        Modifier
                    },
                ).combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                    onLongClick =
                        onLongClick?.let { longClick ->
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                longClick()
                            }
                        },
                ).padding(start = Spacing.screenGutter, end = endInset, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.pressScale(interaction, ARTWORK_PRESSED_SCALE)) { leading() }
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = TextStyles.listTitle,
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.metadataMarquee(titleField),
            )
            if (subtitleContent != null) subtitleContent() else Text(
                text = subtitle,
                style = TextStyles.listSubtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** Artists have no artwork in the library data, so they get a quiet initial in a circle. */
@Composable
private fun ArtistMonogram(name: String) {
    val initial = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
    Box(
        modifier =
            Modifier
                .size(ArtworkSize.list)
                .clip(CircleShape)
                .background(ErhuGlass.chromeColor(MaterialTheme.colorScheme.surfaceVariant)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = TextStyles.listTitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
