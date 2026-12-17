@file:Suppress("detekt:All")

package com.erhu.erhu.core.designsystem.theme

import com.erhu.erhu.core.designsystem.skin.SkinManifest
import com.erhu.erhu.core.designsystem.widget.WidgetLayoutPreset
import com.erhu.erhu.core.designsystem.widget.WidgetSkinConfig

@Suppress("VariableNaming", "MagicNumber", "LongMethod")
object BuiltInThemes {
    val DEFAULT_LIGHT =
        ThemeManifest(
            id = "default_light",
            name = "Light",
            author = "erhu",
            isDark = false,
            colors =
                ErhuColors(
                    primary = 0xFF121316L,
                    onPrimary = 0xFFFFFAF3L,
                    primaryContainer = 0xFFEDE6DCL,
                    onPrimaryContainer = 0xFF121316L,
                    secondary = 0xFF4A5568L,
                    onSecondary = 0xFFFFFAF3L,
                    background = 0xFFFFFAF3L,
                    onBackground = 0xFF121316L,
                    surface = 0xFFFFFAF3L,
                    onSurface = 0xFF121316L,
                    surfaceVariant = 0xFFEDE6DCL,
                    onSurfaceVariant = 0xFF4A5568L,
                    outline = 0xFFD4CBBFL,
                    bevelLight = 0xFFFFFAF3L,
                    bevelDark = 0xFFACA396L,
                    lcdBackground = 0xFFEDE6DCL,
                    lcdText = 0xFF121316L,
                    lcdGlow = 0xFF718096L,
                    cardBackground = 0xFFFFFAF3L,
                    glassScrim = 0xCCFFFAF3L,
                ),
            shapes =
                ErhuShapes(
                    cardCornerRadiusDp = 16,
                    buttonCornerRadiusDp = 24,
                    sheetCornerRadiusDp = 28,
                    miniPlayerCornerRadiusDp = 16,
                    borderWidthDp = 1,
                    isRetroBevelEnabled = false,
                ),
            widgetConfig =
                WidgetSkinConfig(
                    layoutPreset = WidgetLayoutPreset.BOTTOM_CONTROLS_CENTER,
                ),
        )

    val DEFAULT_DARK =
        ThemeManifest(
            id = "default_dark",
            name = "Dark",
            author = "erhu",
            isDark = true,
            colors =
                ErhuColors(
                    primary = 0xFFF8F9FAL,
                    onPrimary = 0xFF121212L,
                    primaryContainer = 0xFF2A2A2AL,
                    onPrimaryContainer = 0xFFF8F9FAL,
                    secondary = 0xFF9E9E9EL,
                    onSecondary = 0xFF121212L,
                    background = 0xFF121212L,
                    onBackground = 0xFFF8F9FAL,
                    surface = 0xFF1E1E1EL,
                    onSurface = 0xFFF8F9FAL,
                    surfaceVariant = 0xFF2A2A2AL,
                    onSurfaceVariant = 0xFF9E9E9EL,
                    outline = 0xFF3D3D3DL,
                    bevelLight = 0xFF3D3D3DL,
                    bevelDark = 0xFF0A0A0AL,
                    lcdBackground = 0xFF1E1E1EL,
                    lcdText = 0xFFF8F9FAL,
                    lcdGlow = 0xFF3D3D3DL,
                    cardBackground = 0xFF1E1E1EL,
                    glassScrim = 0x99121212L,
                ),
            shapes =
                ErhuShapes(
                    cardCornerRadiusDp = 16,
                    buttonCornerRadiusDp = 24,
                    sheetCornerRadiusDp = 28,
                    miniPlayerCornerRadiusDp = 16,
                    borderWidthDp = 1,
                    isRetroBevelEnabled = false,
                ),
            widgetConfig =
                WidgetSkinConfig(
                    layoutPreset = WidgetLayoutPreset.COMPACT_ROW,
                ),
        )

    const val DOMINANT_COLOR_ID = "dominant_color"
    const val LEGACY_GRADIENT_UI_ID = "gradient_ui"

    val DOMINANT_COLOR =
        ThemeManifest(
            id = DOMINANT_COLOR_ID,
            name = "Dominant Color",
            author = "erhu",
            isDark = true,
            colors = DEFAULT_DARK.colors,
            shapes = DEFAULT_DARK.shapes,
            widgetConfig = DEFAULT_DARK.widgetConfig,
        )

    val ALL_BUILT_IN_THEMES = listOf(DEFAULT_LIGHT, DEFAULT_DARK, DOMINANT_COLOR)
    val ALL_BUILT_IN_SKINS = emptyList<SkinManifest>()

    /** Theme used when a stored id is blank or unknown (the app's long-standing default). */
    val FALLBACK_THEME: ThemeManifest get() = DEFAULT_DARK

    /**
     * App theme selection that follows the device's light/dark setting. It is not
     * a palette of its own: it shows [DEFAULT_LIGHT] or [DEFAULT_DARK], chosen at
     * runtime with [forSystemAppearance].
     */
    const val SYSTEM_DEFAULT_ID = "system_default"

    /**
     * Id of the removed Glassmorphism theme. Glass is now a separate Glass Effect
     * setting; stored selections of this id are migrated to [SYSTEM_DEFAULT_ID].
     */
    const val LEGACY_GLASSMORPHISM_ID = "glassmorphism"

    /** The theme System Default shows for the device's current appearance. */
    fun forSystemAppearance(isSystemDark: Boolean): ThemeManifest = if (isSystemDark) DEFAULT_DARK else DEFAULT_LIGHT

    /**
     * Resolves a persisted theme/skin id: a built-in theme, or a built-in skin
     * (rendered on top of the fallback theme), or the fallback theme.
     * System Default (and the legacy Glassmorphism id) resolve to Default Dark here.
     */
    fun resolve(id: String): ResolvedTheme {
        // Without a UI context (widget, rollback) the device appearance is unknown: use Dark.
        if (id == SYSTEM_DEFAULT_ID || id == LEGACY_GLASSMORPHISM_ID) return ResolvedTheme(DEFAULT_DARK, null)
        if (id == LEGACY_GRADIENT_UI_ID) return ResolvedTheme(DOMINANT_COLOR, null)
        ALL_BUILT_IN_THEMES.find { it.id == id }?.let { return ResolvedTheme(it, null) }
        ALL_BUILT_IN_SKINS.find { it.id == id }?.let { return ResolvedTheme(FALLBACK_THEME, it) }
        return ResolvedTheme(FALLBACK_THEME, null)
    }
}

data class ResolvedTheme(
    val theme: ThemeManifest,
    val skin: SkinManifest?,
)
