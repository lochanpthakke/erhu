@file:Suppress("detekt:All")

package com.erhu.erhu.core.designsystem.theme

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.designsystem.skin.SkinManifest
import com.erhu.erhu.core.designsystem.widget.WidgetSkinConfig
import java.io.File

@Immutable
data class CustomColors(
    val enabled: Boolean = false,
    val pillColor: Color? = null,
    val iconColor: Color? = null,
    val primaryFontColor: Color? = null,
    val secondaryFontColor: Color? = null,
    val plainCards: Boolean = false,
    val disableNowPlayingBlur: Boolean = false,
    val disableLandscapeGlow: Boolean = false,
    val nowPlayingCardColor: Color? = null,
    val lyricsCardColor: Color? = null,
    val nowPlayingBgColor: Color? = null,
    val glassTintEnabled: Boolean = false,
    val appBgColor: Color? = null,
    val overrideAppBgEnabled: Boolean = false,
    val overrideNowPlayingBgEnabled: Boolean = false,
)

val LocalCustomColors = staticCompositionLocalOf { CustomColors() }

val LocalIsDominantColorTheme = staticCompositionLocalOf { false }

/** Theme-derived glass tokens independent of the global Glass Effect toggle (used by Now Playing cards). */
val LocalThemeGlassTokens = staticCompositionLocalOf<GlassTokens?> { null }
val LocalErhuColors = staticCompositionLocalOf { BuiltInThemes.DEFAULT_DARK.colors }
val LocalErhuShapes = staticCompositionLocalOf { BuiltInThemes.DEFAULT_DARK.shapes }
val LocalErhuSkin = staticCompositionLocalOf<SkinManifest?> { null }
val LocalErhuWidgetConfig = staticCompositionLocalOf { BuiltInThemes.DEFAULT_DARK.widgetConfig }

object ErhuTheme {
    val colors: ErhuColors
        @Composable
        @ReadOnlyComposable
        get() = LocalErhuColors.current

    val shapes: ErhuShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalErhuShapes.current

    val skin: SkinManifest?
        @Composable
        @ReadOnlyComposable
        get() = LocalErhuSkin.current

    val widgetConfig: WidgetSkinConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalErhuWidgetConfig.current
}

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
fun ErhuTheme(
    themeManifest: ThemeManifest = BuiltInThemes.DEFAULT_DARK,
    skinManifest: SkinManifest? = null,
    glassEffectEnabled: Boolean = true,
    popupGlassOpacity: Float = 0.5f,
    customColors: CustomColors = CustomColors(),
    primaryFontFamily: FontFamily = FontFamily.Default,
    secondaryFontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit,
) {
    val colors = themeManifest.colors
    val shapes = themeManifest.shapes

    val baseColorScheme =
        remember(themeManifest) {
            if (themeManifest.isDark) {
                darkColorScheme(
                    primary = colors.getPrimaryColor(),
                    onPrimary = colors.getOnPrimaryColor(),
                    primaryContainer = colors.getPrimaryContainerColor(),
                    onPrimaryContainer = colors.getOnPrimaryContainerColor(),
                    secondary = colors.getSecondaryColor(),
                    onSecondary = colors.getOnSecondaryColor(),
                    background = colors.getBackgroundColor(),
                    onBackground = colors.getOnBackgroundColor(),
                    surface = colors.getSurfaceColor(),
                    onSurface = colors.getOnSurfaceColor(),
                    surfaceVariant = colors.getSurfaceVariantColor(),
                    onSurfaceVariant = colors.getOnSurfaceVariantColor(),
                    outline = colors.getOutlineColor(),
                )
            } else {
                lightColorScheme(
                    primary = colors.getPrimaryColor(),
                    onPrimary = colors.getOnPrimaryColor(),
                    primaryContainer = colors.getPrimaryContainerColor(),
                    onPrimaryContainer = colors.getOnPrimaryContainerColor(),
                    secondary = colors.getSecondaryColor(),
                    onSecondary = colors.getOnSecondaryColor(),
                    background = colors.getBackgroundColor(),
                    onBackground = colors.getOnBackgroundColor(),
                    surface = colors.getSurfaceColor(),
                    onSurface = colors.getOnSurfaceColor(),
                    surfaceVariant = colors.getSurfaceVariantColor(),
                    onSurfaceVariant = colors.getOnSurfaceVariantColor(),
                    outline = colors.getOutlineColor(),
                )
            }
        }

    // Glass is a material on top of the theme, not part of it: with the Glass
    // Effect on, floating surfaces become glass tinted by this theme's own
    // environment, and container roles are frosted. Off, the exact scheme above.
    // Skins draw their own chrome and are left alone.
    val customAppBg = if (customColors.enabled && customColors.overrideAppBgEnabled) customColors.appBgColor else null
    val effectiveColors =
        if (customAppBg != null) {
            val isLightBg = customAppBg.luminance() > 0.5f
            val bgLong = customAppBg.toArgb().toLong() and 0xFFFFFFFFL
            val surfaceLong = lerp(customAppBg, if (isLightBg) Color.Black else Color.White, 0.04f).toArgb().toLong() and 0xFFFFFFFFL
            colors.copy(
                background = bgLong,
                surface = surfaceLong,
            )
        } else {
            colors
        }
    val effectiveIsDark = if (customAppBg != null) customAppBg.luminance() <= 0.5f else themeManifest.isDark
    val themeGlassTokens =
        remember(themeManifest, skinManifest, effectiveColors, effectiveIsDark, customColors.glassTintEnabled) {
            if (ErhuGlass.isSupported && skinManifest == null) {
                (if (customAppBg == null) themeManifest.glass else null) ?: GlassTokens.derivedFrom(
                    effectiveColors,
                    effectiveIsDark,
                    // Artwork-coloured themes get tinted glass only when Glass tint is enabled.
                    tinted = themeManifest.id == BuiltInThemes.DOMINANT_COLOR_ID && customColors.glassTintEnabled,
                )
            } else {
                null
            }
        }
    val glass = if (glassEffectEnabled) themeGlassTokens else null
    val isDominantTheme = themeManifest.id == BuiltInThemes.DOMINANT_COLOR_ID
    val effectiveCustomColors =
        if (isDominantTheme) {
            customColors.copy(
                iconColor = null,
                primaryFontColor = null,
                secondaryFontColor = null,
                lyricsCardColor = null,
            )
        } else {
            customColors
        }
    val customBaseColorScheme =
        remember(baseColorScheme, effectiveCustomColors, glass, isDominantTheme) {
            if (!effectiveCustomColors.enabled) {
                baseColorScheme
            } else {
                val pill = if (glass == null) effectiveCustomColors.pillColor else null
                val icon = effectiveCustomColors.iconColor
                val primaryFont = effectiveCustomColors.primaryFontColor
                val secondaryFont = effectiveCustomColors.secondaryFontColor
                val appBg = if (effectiveCustomColors.overrideAppBgEnabled) effectiveCustomColors.appBgColor else null
                val isLightAppBg = appBg != null && appBg.luminance() > 0.5f
                val derivedSurface =
                    appBg?.let { androidx.compose.ui.graphics.lerp(it, if (isLightAppBg) Color.Black else Color.White, 0.04f) }
                val derivedSurfaceVariant =
                    appBg?.let { androidx.compose.ui.graphics.lerp(it, if (isLightAppBg) Color.Black else Color.White, 0.10f) }
                val derivedInk =
                    if (isDominantTheme) null else appBg?.let { if (isLightAppBg) Color(0xFF171717) else Color(0xFFF3F3F3) }
                val derivedSecondaryInk =
                    if (isDominantTheme) null else appBg?.let { if (isLightAppBg) Color(0xFF525252) else Color(0xFFB3B3B3) }
                baseColorScheme.copy(
                    primary = icon ?: baseColorScheme.primary,
                    onPrimary = icon?.let { if (it.luminance() > 0.5f) Color(0xFF121212) else Color.White } ?: baseColorScheme.onPrimary,
                    primaryContainer = pill ?: baseColorScheme.primaryContainer,
                    onPrimaryContainer = pill?.let { if (it.luminance() > 0.5f) Color(0xFF121212) else Color.White } ?: baseColorScheme.onPrimaryContainer,
                    background = appBg ?: baseColorScheme.background,
                    surface = derivedSurface ?: baseColorScheme.surface,
                    surfaceVariant = pill ?: derivedSurfaceVariant ?: baseColorScheme.surfaceVariant,
                    onBackground = primaryFont ?: derivedInk ?: baseColorScheme.onBackground,
                    onSurface = primaryFont ?: derivedInk ?: baseColorScheme.onSurface,
                    onSurfaceVariant = secondaryFont ?: derivedSecondaryInk ?: baseColorScheme.onSurfaceVariant,
                    outline = derivedInk?.copy(alpha = 0.25f) ?: baseColorScheme.outline,
                )
            }
        }
    val colorScheme =
        remember(customBaseColorScheme, glass) {
            if (glass != null) customBaseColorScheme.withGlassContainers(glass) else customBaseColorScheme
        }

    val materialShapes =
        remember(shapes) {
            Shapes(
                extraSmall = RoundedCornerShape(shapes.cardCornerRadiusDp.dp),
                small = RoundedCornerShape(shapes.buttonCornerRadiusDp.dp),
                medium = RoundedCornerShape(shapes.cardCornerRadiusDp.dp),
                large = RoundedCornerShape(shapes.sheetCornerRadiusDp.dp),
            )
        }
    val customTypography =
        remember(primaryFontFamily, secondaryFontFamily) {
            buildCustomTypography(primaryFontFamily, secondaryFontFamily)
        }

    val popupBackdrop = rememberGlassBackdrop("popups", screenCoordinates = true)
    CompositionLocalProvider(
        LocalPopupGlassOpacity provides popupGlassOpacity,
        LocalPopupGlassBackdrop provides popupBackdrop,
        LocalErhuColors provides colors,
        LocalErhuShapes provides shapes,
        LocalErhuSkin provides skinManifest,
        LocalErhuWidgetConfig provides (skinManifest?.widgetConfig ?: themeManifest.widgetConfig),
        LocalGlassTokens provides glass,
        LocalThemeGlassTokens provides themeGlassTokens,
        LocalMenuGlassTokens provides glass,
        LocalPlainColorScheme provides customBaseColorScheme,
        LocalCustomColors provides effectiveCustomColors,
        LocalIsDominantColorTheme provides isDominantTheme,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = materialShapes,
            typography = customTypography,
        ) {
            // Always the same node, whether or not the theme is glass: branching here
            // would remount the whole app (and reset navigation) on every theme switch.
            Box(Modifier.glassBackdropSource(popupBackdrop, enabled = popupBackdrop.consumers > 0)) {
                GlassBackground(glass = glass, content = content)
            }
        }
    }
}

/** The theme's colour scheme without the glass containers: what the app uses with the Glass Effect off. */
val LocalPlainColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

/**
 * [content] exactly as with the Glass Effect off, whatever the setting: no glass material (so no
 * frosting, blur or glass layers) and the theme's plain, opaque colour scheme. For screens whose
 * glass costs more than it gives (the expanded player).
 */
@Composable
fun WithoutGlass(content: @Composable () -> Unit) {
    val plain = LocalPlainColorScheme.current ?: MaterialTheme.colorScheme
    CompositionLocalProvider(LocalGlassTokens provides null) {
        MaterialTheme(colorScheme = plain, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography, content = content)
    }
}

/**
 * Frosted container roles for glass themes:
 * - background is transparent so the app-wide gradient shows behind every screen;
 * - drawer/bottom sheets are strongly frosted (content scrolls behind them);
 * - dialogs and menus stay almost opaque so their text is always readable.
 */
@Suppress("MagicNumber")
private fun ColorScheme.withGlassContainers(glass: GlassTokens): ColorScheme {
    val strong = Color(glass.panelFillStrong)
    return copy(
        background = Color.Transparent,
        surfaceContainerLowest = strong.copy(alpha = 0.85f),
        surfaceContainerLow = strong.copy(alpha = 0.98f),
        surfaceContainer = strong.copy(alpha = 0.96f),
        surfaceContainerHigh = strong.copy(alpha = 0.98f),
        surfaceContainerHighest = Color(glass.panelFill).copy(alpha = 0.18f),
        secondaryContainer = primaryContainer,
        onSecondaryContainer = onPrimaryContainer,
    )
}

/** Loads a previously applied custom font copied into app internal storage. */
fun loadAppliedFontFamily(path: String): FontFamily {
    if (path.isBlank()) return FontFamily.Default
    val file = File(path)
    if (!file.exists() || !file.canRead()) return FontFamily.Default
    return runCatching { FontFamily(Typeface.createFromFile(file)) }
        .getOrDefault(FontFamily.Default)
}

/**
 * Builds Material 3 [Typography] with separate primary and secondary font families:
 * - Primary: display*, headline*, title*, bodyLarge
 * - Secondary: bodyMedium, bodySmall, label*
 */
fun buildCustomTypography(
    primary: FontFamily,
    secondary: FontFamily,
): Typography {
    val base = Typography()
    if (primary == FontFamily.Default && secondary == FontFamily.Default) return base
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = primary),
        displayMedium = base.displayMedium.copy(fontFamily = primary),
        displaySmall = base.displaySmall.copy(fontFamily = primary),
        headlineLarge = base.headlineLarge.copy(fontFamily = primary),
        headlineMedium = base.headlineMedium.copy(fontFamily = primary),
        headlineSmall = base.headlineSmall.copy(fontFamily = primary),
        titleLarge = base.titleLarge.copy(fontFamily = primary),
        titleMedium = base.titleMedium.copy(fontFamily = primary),
        titleSmall = base.titleSmall.copy(fontFamily = primary),
        bodyLarge = base.bodyLarge.copy(fontFamily = primary),
        bodyMedium = base.bodyMedium.copy(fontFamily = secondary),
        bodySmall = base.bodySmall.copy(fontFamily = secondary),
        labelLarge = base.labelLarge.copy(fontFamily = secondary),
        labelMedium = base.labelMedium.copy(fontFamily = secondary),
        labelSmall = base.labelSmall.copy(fontFamily = secondary),
    )
}
