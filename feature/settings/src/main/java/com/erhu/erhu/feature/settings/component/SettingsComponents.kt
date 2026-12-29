package com.erhu.erhu.feature.settings.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.platform.LocalDensity
import com.erhu.erhu.core.designsystem.component.AppScaffold
import com.erhu.erhu.core.designsystem.component.IconBadge
import com.erhu.erhu.core.designsystem.component.LocalCollapsingTitle
import com.erhu.erhu.core.designsystem.component.OverlayHeader
import com.erhu.erhu.core.designsystem.component.ReportTitleScroll
import com.erhu.erhu.core.designsystem.component.ScrollMoreOverlay
import com.erhu.erhu.core.designsystem.component.ScrollingPadding
import com.erhu.erhu.core.designsystem.component.TopBarNavigation
import com.erhu.erhu.core.designsystem.component.forScrollingContent
import com.erhu.erhu.core.designsystem.component.rememberCollapsingTitleState
import com.erhu.erhu.core.designsystem.foundation.Spacing

/** Minimum height of a settings row: comfortably above the 48 dp touch target. */
private val ROW_MIN_HEIGHT = 56.dp

/** Gap between a row's leading icon and its text. */
private val ICON_TEXT_GAP = 14.dp

/**
 * One Settings page: the app's floating header (round back / drawer button and title, the same
 * header as the album and playlist pages) over a scrolling column with the standard gutters.
 * Content scrolls underneath the header and stays clear of the mini player.
 * With [pinnedContent], the header and pinned content stay above the scroll viewport,
 * which ends at the bottom chrome.
 */
@Composable
fun SettingsPage(
    title: String,
    navigation: TopBarNavigation,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    pinnedContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // The page title merges into the header button as the page scrolls.
    val collapsingTitle = rememberCollapsingTitleState()
    AppScaffold(
        topBar = {
            OverlayHeader(
                navigation = navigation,
                title = title,
                collapsingTitle = collapsingTitle.takeIf { pinnedContent == null },
                actions = actions,
            )
        },
        snackbarHost = snackbarHost,
        modifier = modifier,
    ) { innerPadding ->
        val scroll =
            if (pinnedContent == null) {
                innerPadding.forScrollingContent(topOverlay = true)
            } else {
                ScrollingPadding(container = innerPadding, contentBottom = 0.dp)
            }
        val scrollState = rememberScrollState()
        val scope = rememberCoroutineScope()
        val scrollStepPx = with(LocalDensity.current) { 160.dp.toPx() }
        if (pinnedContent == null) {
            CompositionLocalProvider(LocalCollapsingTitle provides collapsingTitle) { ReportTitleScroll(scrollState) }
        }
        Column(Modifier.fillMaxSize().padding(scroll.container)) {
            pinnedContent?.invoke()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = Spacing.screenGutter)
                            .padding(top = scroll.contentTop + Spacing.sm, bottom = scroll.contentBottom + Spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xl),
                    content = content,
                )
                ScrollMoreOverlay(
                    canScrollMore = scrollState.canScrollForward,
                    onScrollMore = {
                        scope.launch {
                            scrollState.animateScrollBy(
                                value = scrollStepPx,
                                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                            )
                        }
                    },
                    fadeColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.padding(bottom = scroll.contentBottom),
                )
            }
        }
    }
}

/** A titled block of settings: a small accent heading, its content, and an optional footnote. */
@Composable
fun SettingsSection(
    title: String?,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = Spacing.sm).semantics { heading() },
            )
        }
        content()
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

/** Collects the open rows of a [SettingsGroup], retaining their display order. */
class SettingsGroupScope internal constructor() {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * Open rows on the page background, separated by their own vertical padding.
 * [selectable] preserves single-choice group semantics for accessibility.
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    selectable: Boolean = false,
    build: SettingsGroupScope.() -> Unit,
) {
    val rows = SettingsGroupScope().apply(build).rows
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (selectable) Modifier.selectableGroup() else Modifier),
    ) {
        rows.forEach { row -> row() }
    }
}

/** Open content aligned with the page gutter; previews and graphs keep their own surfaces. */
@Composable
fun SettingsPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.md),
        content = content,
    )
}

/** Leading icon of a row: the shared accent [IconBadge]. */
@Composable
fun SettingsIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    IconBadge(icon = icon, modifier = modifier)
}

/** Shared row layout: optional leading slot, title and summary, optional trailing slot. */
@Composable
private fun SettingsRowLayout(
    title: String,
    summary: String?,
    modifier: Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val contentAlpha = if (enabled) 1f else DISABLED_ALPHA
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ROW_MIN_HEIGHT)
                .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(ICON_TEXT_GAP))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = SUMMARY_GAP),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(Spacing.md))
            trailing()
        }
    }
}

/** Space between a row's title and its summary. */
private val SUMMARY_GAP = 2.dp

/** Content alpha of disabled settings controls (Material disabled emphasis). */
internal const val DISABLED_ALPHA = 0.38f

/** Opens another page or screen. */
@Composable
fun SettingsNavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    SettingsRowLayout(
        title = title,
        summary = summary,
        enabled = enabled,
        modifier = modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        leading = icon?.let { { SettingsIcon(it) } },
        trailing =
            trailing ?: {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
    )
}

/** An on/off setting. The whole row toggles; the switch only shows the state. */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    SettingsRowLayout(
        title = title,
        summary = summary,
        modifier =
            modifier
                .alpha(if (enabled) 1f else 0.38f)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        leading = icon?.let { { SettingsIcon(it) } },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors =
                    SwitchDefaults.colors(
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f),
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
            )
        },
    )
}

/** One option of a single-choice group: the whole row selects; the radio button shows the state. */
@Composable
fun SettingsChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    SettingsRowLayout(
        title = title,
        summary = summary,
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        leading = leading,
        trailing = { RadioButton(selected = selected, onClick = null) },
    )
}
