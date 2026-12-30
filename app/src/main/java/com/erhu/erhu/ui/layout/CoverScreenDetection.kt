package com.erhu.erhu.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.erhu.erhu.findActivity

/**
 * Maximum long-edge window size (dp) unconditionally classified as a clamshell cover screen
 * regardless of aspect ratio (e.g. Z Flip 5/6, compact or wide outer strips).
 */
const val CLAMSHELL_COVER_MAX_LONG_EDGE_DP = 560f

/**
 * Upper bound on the long edge (dp) for near-square clamshell cover displays rendered at
 * lower densities (e.g. Moto Razr 1080x1272 @ 320 dpi = 540x636 dp, or @ 360 dpi = 480x565 dp).
 */
const val CLAMSHELL_COVER_SQUARE_MAX_LONG_EDGE_DP = 680f

/** Maximum short-edge size (dp) for clamshell covers, keeping tablets and unfolded book-folds (>= 600 dp) excluded. */
private const val CLAMSHELL_COVER_MAX_SHORT_EDGE_DP = 600f

/** Maximum aspect ratio for near-square clamshell covers (Razr 1272/1080 = 1.18, Z Flip 7 = 1.11, Flip 5/6 = 1.04). */
private const val CLAMSHELL_COVER_MAX_ASPECT_RATIO = 1.35f

/**
 * Pure, OEM-agnostic classifier for clamshell foldable outer cover displays.
 *
 * Matches:
 * - Any non-multi-window display with `max(w, h) <= 560 dp`
 * - Near-square displays (`aspect <= 1.35`) with `min(w, h) < 600 dp` and `max(w, h) <= 680 dp`
 *   (covers 1080x1272 at lower densities such as 320/360 dpi)
 *
 * Multi-window / split-screen windows, standard phones (>= 640 dp with aspect >= 1.6),
 * book-style foldables, and tablets (minEdge >= 600 dp) are explicitly excluded.
 */
fun isClamshellCoverScreen(
    windowWidthDp: Float,
    windowHeightDp: Float,
    isInMultiWindowMode: Boolean = false,
): Boolean {
    if (isInMultiWindowMode) return false
    if (windowWidthDp <= 0f || windowHeightDp <= 0f) return false
    val maxEdge = maxOf(windowWidthDp, windowHeightDp)
    val minEdge = minOf(windowWidthDp, windowHeightDp)
    if (maxEdge <= CLAMSHELL_COVER_MAX_LONG_EDGE_DP) return true
    val aspectRatio = maxEdge / minEdge
    return maxEdge <= CLAMSHELL_COVER_SQUARE_MAX_LONG_EDGE_DP &&
        minEdge < CLAMSHELL_COVER_MAX_SHORT_EDGE_DP &&
        aspectRatio <= CLAMSHELL_COVER_MAX_ASPECT_RATIO
}

@Composable
fun rememberIsClamshellCoverScreen(): Boolean {
    val context = LocalContext.current
    val density = LocalDensity.current
    val container = LocalWindowInfo.current.containerSize
    val config = LocalConfiguration.current
    val widthDp = if (container.width > 0) container.width / density.density else config.screenWidthDp.toFloat()
    val heightDp = if (container.height > 0) container.height / density.density else config.screenHeightDp.toFloat()
    val isMultiWindow = context.findActivity()?.isInMultiWindowMode == true
    return isClamshellCoverScreen(widthDp, heightDp, isMultiWindow)
}

/**
 * Dynamically scaled layout tokens for [com.erhu.erhu.ui.components.ClamshellCoverPlayer].
 * Computed purely from usable container dimensions so unit tests can assert bounds across
 * Z Flip 5/6, Z Flip 7, Moto Razr, and other clamshell cover screens.
 */
@Immutable
data class CoverScreenMetrics(
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val sectionGap: Dp,
    val tightGap: Dp,
    val lyricsPillHeight: Dp,
    val lyricsPillWidth: Dp,
    val playButtonSize: Dp,
    val transportButtonSize: Dp,
    val transportIconSize: Dp,
    val playIconSize: Dp,
    val titleFontSizeSp: Float,
    val artistFontSizeSp: Float,
    val timestampFontSizeSp: Float,
    val compactTypography: Boolean,
)

fun computeCoverScreenMetrics(
    usableWidthDp: Float,
    usableHeightDp: Float,
): CoverScreenMetrics {
    val shortEdge = minOf(usableWidthDp, usableHeightDp).coerceAtLeast(1f)
    val isCompact = usableHeightDp < 390f || usableWidthDp < 370f
    val scale = (shortEdge / 420f).coerceIn(0.84f, 1.12f)

    return CoverScreenMetrics(
        horizontalPadding = if (isCompact) 14.dp else 18.dp,
        verticalPadding = if (isCompact) 12.dp else 16.dp,
        sectionGap = if (isCompact) 8.dp else 12.dp,
        tightGap = if (isCompact) 4.dp else 6.dp,
        lyricsPillHeight = (38f * scale).coerceIn(34f, 44f).dp,
        lyricsPillWidth = (108f * scale).coerceIn(96f, 124f).dp,
        playButtonSize = (52f * scale).coerceIn(44f, 58f).dp,
        transportButtonSize = (44f * scale).coerceIn(38f, 48f).dp,
        transportIconSize = (24f * scale).coerceIn(21f, 27f).dp,
        playIconSize = (28f * scale).coerceIn(24f, 32f).dp,
        titleFontSizeSp = (28f * scale).coerceIn(24f, 32f),
        artistFontSizeSp = (17f * scale).coerceIn(15f, 19.5f),
        timestampFontSizeSp = (12f * scale).coerceIn(11f, 13.5f),
        compactTypography = isCompact,
    )
}
