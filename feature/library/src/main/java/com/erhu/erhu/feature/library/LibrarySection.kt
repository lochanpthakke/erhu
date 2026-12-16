package com.erhu.erhu.feature.library

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.erhu.erhu.core.designsystem.R
import com.erhu.erhu.core.designsystem.component.favoriteIcon
import com.erhu.erhu.core.common.R as CommonR

/**
 * The primary destinations, switched by [LibraryNavigationBar] (Search is the
 * separate button beside it): Home (the home feed and every track; still TRACKS in code), Albums, Library, VYBE (on-device discovery).
 */
enum class LibrarySection(
    val label: String,
    @param:StringRes val labelRes: Int,
    /** The page's own title in its header; the navigation keeps [label]. */
    val pageTitle: String = label,
    @param:StringRes val pageTitleRes: Int = labelRes,
) {
    TRACKS("Home", CommonR.string.library_section_home),
    ALBUMS("Albums", CommonR.string.library_section_albums),
    LIBRARY("Library", CommonR.string.library_section_library),
    VYBE("VYBE", CommonR.string.library_section_vybe),
    ARTISTS("Artists", CommonR.string.library_shelf_artists),
    ;

    val icon: ImageVector
        @Composable get() =
            when (this) {
                TRACKS -> Icons.Outlined.Home
                ALBUMS -> Icons.Outlined.Album
                LIBRARY -> Icons.Outlined.LibraryMusic
                ARTISTS -> Icons.Outlined.Person
                VYBE -> ImageVector.vectorResource(R.drawable.ic_boombox)
            }

    val selectedIcon: ImageVector
        @Composable get() =
            when (this) {
                TRACKS -> Icons.Filled.Home
                ALBUMS -> Icons.Filled.Album
                LIBRARY -> Icons.Filled.LibraryMusic
                ARTISTS -> Icons.Filled.Person
                VYBE -> ImageVector.vectorResource(R.drawable.ic_boombox)
            }
}

const val NAVIGATION_SHORTCUT_LIMIT = 4

/** Resolve saved names, preserving order and keeping Home in the first slot. */
fun navigationQuickAccess(
    saved: List<String>,
    vybeEnabled: Boolean,
): List<LibrarySection> {
    val sections =
        if (saved.isEmpty()) {
            listOf(LibrarySection.ALBUMS, LibrarySection.LIBRARY, LibrarySection.VYBE)
        } else {
            saved.mapNotNull { name -> LibrarySection.entries.firstOrNull { it.name == name } }
        }
    return (listOf(LibrarySection.TRACKS) + sections)
        .distinct()
        .filter { vybeEnabled || it != LibrarySection.VYBE }
        .take(NAVIGATION_SHORTCUT_LIMIT)
}

/** The full shelves the Library overview opens with "More". */
enum class LibraryShelf(
    val label: String,
    @param:StringRes val labelRes: Int,
) {
    PLAYLISTS("Playlists", CommonR.string.library_shelf_playlists),
    FAVORITES("Favorites", CommonR.string.library_shelf_favorites),
    ARTISTS("Artists", CommonR.string.library_shelf_artists),
    ;

    val icon: ImageVector
        @Composable get() =
            when (this) {
                PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
                FAVORITES -> favoriteIcon(filled = true)
                ARTISTS -> Icons.Filled.Person
            }
}
