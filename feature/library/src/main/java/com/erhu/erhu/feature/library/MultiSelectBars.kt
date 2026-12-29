package com.erhu.erhu.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.designsystem.component.GlassMenu
import com.erhu.erhu.core.designsystem.component.GlassMenuAnchor
import com.erhu.erhu.core.designsystem.component.GlassMenuDivider
import com.erhu.erhu.core.designsystem.component.GlassMenuItem
import com.erhu.erhu.core.designsystem.component.GlassMenuSection
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.component.favoriteIcon
import com.erhu.erhu.core.designsystem.component.glassMenuTrigger
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.ErhuGlass
import com.erhu.erhu.core.designsystem.theme.liquidGlass
import com.erhu.erhu.core.common.R as CommonR

private val SELECTION_PILL_HEIGHT = 52.dp

/** Contextual top pill replacing [OverlayHeader] while multi-select is active. */
@Composable
internal fun MultiSelectTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val barShape = CircleShape
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .height(SELECTION_PILL_HEIGHT)
                .liquidGlass(barShape),
        shape = barShape,
        color = ErhuGlass.containerColor(MaterialTheme.colorScheme.surfaceVariant),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressIconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear selection",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs),
            )
            PressIconButton(onClick = onToggleSelectAll) {
                Icon(
                    imageVector = Icons.Default.SelectAll,
                    contentDescription = if (allSelected) "Deselect all" else "Select all",
                    tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

internal data class MultiSelectBarCallbacks(
    val onPlay: () -> Unit,
    val onPlayNext: () -> Unit,
    val onAddToQueue: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onBulkEditTags: () -> Unit,
    val onAddToAutoFixQueue: () -> Unit,
    val onDelete: () -> Unit,
    val onDownloadSmb: (() -> Unit)? = null,
    val onToggleFavorite: (() -> Unit)? = null,
    val allFavorited: Boolean = false,
    val onToggleHiddenFromMixes: (() -> Unit)? = null,
    val allHiddenFromMixes: Boolean = false,
    val onRemoveFromPlaylist: (() -> Unit)? = null,
    val hasLocalFiles: Boolean = true,
)

/**
 * Slim icon-only liquid-glass action pill stacked directly below [MultiSelectTopBar], sharing the
 * exact same [liquidGlass] optics, shape, and height as the MiniPlayer pill.
 */
@Composable
internal fun MultiSelectActionBar(
    visible: Boolean,
    callbacks: MultiSelectBarCallbacks,
    modifier: Modifier = Modifier,
) {
    val shape = CircleShape
    var moreOpen by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it / 3 },
        exit = fadeOut() + slideOutVertically { -it / 3 },
        modifier = modifier,
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(SELECTION_PILL_HEIGHT)
                    .liquidGlass(shape),
            shape = shape,
            color = ErhuGlass.containerColor(MaterialTheme.colorScheme.surfaceVariant),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SlimIconAction(
                    icon = Icons.Default.PlayArrow,
                    description = "Play",
                    onClick = callbacks.onPlay,
                )
                SlimIconAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    description = "Add to playlist",
                    onClick = callbacks.onAddToPlaylist,
                )
                if (callbacks.hasLocalFiles) {
                    SlimIconAction(
                        icon = Icons.Default.Edit,
                        description = "Edit tags",
                        onClick = callbacks.onBulkEditTags,
                    )
                    SlimIconAction(
                        icon = Icons.Default.DeleteOutline,
                        description = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = callbacks.onDelete,
                    )
                } else if (callbacks.onDownloadSmb != null) {
                    SlimIconAction(
                        icon = Icons.Default.Download,
                        description = "Download songs",
                        onClick = callbacks.onDownloadSmb,
                    )
                }
                GlassMenuAnchor {
                    SlimIconAction(
                        icon = Icons.Default.MoreVert,
                        description = "More actions",
                        onClick = { moreOpen = true },
                        modifier = Modifier.glassMenuTrigger(),
                    )
                    GlassMenu(
                        label = "More actions",
                        expanded = moreOpen,
                        onDismissRequest = { moreOpen = false },
                    ) {
                        val close: (() -> Unit) -> () -> Unit = { action ->
                            {
                                moreOpen = false
                                action()
                            }
                        }
                        GlassMenuSection(stringResource(CommonR.string.menu_section_playback))
                        GlassMenuItem(
                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                            text = { Text(stringResource(CommonR.string.song_menu_play_next)) },
                            onClick = close(callbacks.onPlayNext),
                        )
                        GlassMenuItem(
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            text = { Text(stringResource(CommonR.string.song_menu_add_to_queue)) },
                            onClick = close(callbacks.onAddToQueue),
                        )
                        GlassMenuDivider()
                        GlassMenuSection(stringResource(CommonR.string.menu_section_library))
                        if (callbacks.hasLocalFiles) {
                            GlassMenuItem(
                                icon = Icons.Default.AutoFixHigh,
                                text = { Text("Add to Auto-Fix queue") },
                                onClick = close(callbacks.onAddToAutoFixQueue),
                            )
                        }
                        callbacks.onDownloadSmb?.let { download ->
                            GlassMenuItem(
                                icon = Icons.Default.Download,
                                text = { Text("Download songs") },
                                onClick = close(download),
                            )
                        }
                        callbacks.onToggleFavorite?.let { toggleFav ->
                            GlassMenuItem(
                                icon = favoriteIcon(!callbacks.allFavorited),
                                text = {
                                    Text(
                                        if (callbacks.allFavorited) {
                                            "Remove from Favorites"
                                        } else {
                                            "Add to Favorites"
                                        },
                                    )
                                },
                                onClick = close(toggleFav),
                            )
                        }
                        if (LocalVybeEnabled.current) {
                            callbacks.onToggleHiddenFromMixes?.let { toggleHidden ->
                                GlassMenuItem(
                                    icon = if (callbacks.allHiddenFromMixes) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    text = {
                                        Text(
                                            if (callbacks.allHiddenFromMixes) {
                                                stringResource(CommonR.string.player_menu_show_smart_playlists)
                                            } else {
                                                stringResource(CommonR.string.player_menu_hide_smart_playlists)
                                            },
                                        )
                                    },
                                    onClick = close(toggleHidden),
                                )
                            }
                        }
                        callbacks.onRemoveFromPlaylist?.let { remove ->
                            GlassMenuDivider()
                            GlassMenuItem(
                                icon = Icons.Default.RemoveCircleOutline,
                                destructive = true,
                                text = { Text(stringResource(CommonR.string.song_menu_remove_from_playlist)) },
                                onClick = close(remove),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Stacked container rendering the slim selected pill and the slim icon-only action pill below it. */
@Composable
internal fun MultiSelectTopBarStack(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    callbacks: MultiSelectBarCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        MultiSelectTopBar(
            selectedCount = selectedCount,
            allSelected = allSelected,
            onClose = onClose,
            onToggleSelectAll = onToggleSelectAll,
        )
        MultiSelectActionBar(
            visible = true,
            callbacks = callbacks,
        )
    }
}

@Composable
private fun SlimIconAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier =
            modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}
