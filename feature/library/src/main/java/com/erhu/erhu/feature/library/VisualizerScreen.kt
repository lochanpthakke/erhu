package com.erhu.erhu.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erhu.erhu.core.common.R
import com.erhu.erhu.core.common.artwork.ArtworkLoader
import com.erhu.erhu.core.designsystem.artwork.GlassArtworkBackdrop
import com.erhu.erhu.core.designsystem.artwork.SongArtwork
import com.erhu.erhu.core.designsystem.component.PressIconButton
import com.erhu.erhu.core.designsystem.foundation.IconSize
import com.erhu.erhu.core.designsystem.foundation.Motion
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.designsystem.theme.DominantColorExtractor
import com.erhu.erhu.core.model.PlaybackState
import com.erhu.erhu.core.model.PlaybackStatus
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.VisualizerMode
import com.erhu.erhu.core.model.VisualizerSensitivity
import com.erhu.erhu.core.model.VisualizerSettings
import com.erhu.erhu.core.model.VisualizerSmoothing
import com.erhu.erhu.core.sound.visualizer.VisualizerEngine
import com.erhu.erhu.core.sound.visualizer.VisualizerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val FULL_RATE_FPS = 60
private const val REDUCED_RATE_FPS = 24
private const val NANOS_PER_SECOND = 1_000_000_000L
private const val ARTWORK_SAMPLE_PX = 64
private const val COLOR_FADE_MS = 450

private const val BAR_FILL = 0.62f
private const val BARS_BASELINE = 0.72f
private const val BARS_HEIGHT = 0.54f
private const val MIN_BAR = 3
private const val CIRCLE_INNER = 0.235f
private const val CIRCLE_REACH = 0.21f
private const val SPOKE_FILL = 0.56f
private const val ARTWORK_FILL = 0.86f
private const val SCOPE_HEIGHT = 0.32f
private const val SCOPE_CORE_STROKE = 2.2f
private const val SCOPE_GLOW_STROKE = 7.5f
private const val PEAK_GRAVITY = 0.55f
private const val PEAK_DROP_SCALE = 2.2f
private const val BASS_PULSE_MAX = 0.055f

private val VisualizerBaseInk = Color(0xFFF4F6F5)
private val VisualizerMutedInk = Color(0xFFB5BDB9)
private val VisualizerDarkBase = Color(0xFF0B0E10)

/** Holds zero-allocation peak-hold state for spectrum bars across frames. */
private class PeakTracker(
    count: Int,
) {
    val values = FloatArray(count)
    private val velocities = FloatArray(count)

    fun update(
        levels: FloatArray,
        dtSeconds: Float,
    ) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        for (i in levels.indices) {
            val level = levels[i]
            if (level >= values[i]) {
                values[i] = level
                velocities[i] = 0f
            } else {
                velocities[i] += PEAK_GRAVITY * dt
                values[i] = (values[i] - velocities[i] * dt * PEAK_DROP_SCALE).coerceAtLeast(level)
            }
        }
    }

    fun reset() {
        values.fill(0f)
        velocities.fill(0f)
    }
}

private data class VisualizerPalette(
    val tip: Color,
    val mid: Color,
    val base: Color,
)

/**
 * Full-screen liquid-glass visualizer layered over an opaque ambient artwork backdrop.
 * Owns no playback state; controls forward directly to Now Playing's playback commands.
 * Analysis runs only while visible; each frame redraws only the Canvas without recomposing.
 */
@Composable
@Suppress("LongMethod")
internal fun VisualizerScreen(
    playbackState: PlaybackState,
    viewModel: VisualizerViewModel,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showQuickSettings by remember { mutableStateOf(false) }
    BackHandler {
        if (showQuickSettings) showQuickSettings = false else onClose()
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val engine = remember { VisualizerEngine(viewModel.audioTap) }
    val peaks = remember(engine.bandCount) { PeakTracker(engine.bandCount) }
    val frame = remember { mutableLongStateOf(0L) }
    var status by remember { mutableStateOf(VisualizerStatus.WAITING) }
    var visible by remember { mutableStateOf(false) }

    val song = playbackState.currentSong
    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    val themeFallback = MaterialTheme.colorScheme.primary
    val accentTarget = rememberArtworkAccent(song, fallback = themeFallback)
    val accent by animateColorAsState(accentTarget, tween(COLOR_FADE_MS), label = "VisualizerAccent")
    val palette =
        remember(accent) {
            VisualizerPalette(
                tip = lerp(accent, Color.White, 0.72f),
                mid = accent,
                base = lerp(accent, Color.Black, 0.45f),
            )
        }

    LifecycleStartEffect(viewModel.audioTap) {
        viewModel.audioTap.acquire()
        visible = true
        onStopOrDispose {
            visible = false
            viewModel.audioTap.release()
            engine.reset()
            peaks.reset()
        }
    }
    LaunchedEffect(settings) { engine.apply(settings) }
    LaunchedEffect(visible, settings.reduceMotion) {
        if (!visible) return@LaunchedEffect
        val interval = NANOS_PER_SECOND / if (settings.reduceMotion) REDUCED_RATE_FPS else FULL_RATE_FPS
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (now - last >= interval) {
                    val dt = if (last == 0L) 0f else (now - last) / NANOS_PER_SECOND.toFloat()
                    last = now
                    engine.update(now, viewModel.clock())
                    peaks.update(engine.spectrum, dt)
                    frame.longValue = now
                    if (engine.status != status) status = engine.status
                }
            }
        }
    }

    CompositionLocalProvider(LocalContentColor provides VisualizerBaseInk) {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(VisualizerDarkBase)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (showQuickSettings) showQuickSettings = false },
                    ),
        ) {
            // Opaque ambient artwork backdrop prevents Now Playing ghosting/bleed-through.
            GlassArtworkBackdrop(song = song, modifier = Modifier.fillMaxSize())
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to VisualizerDarkBase.copy(alpha = 0.52f),
                                0.45f to VisualizerDarkBase.copy(alpha = 0.36f),
                                1f to VisualizerDarkBase.copy(alpha = 0.80f),
                            ),
                        ),
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = Spacing.lg),
            ) {
                VisualizerHeader(
                    onClose = onClose,
                    onToggleSettings = { showQuickSettings = !showQuickSettings },
                )
                ModeSegmentedControl(
                    selectedMode = settings.mode,
                    onSelect = viewModel::setMode,
                )
                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (settings.mode == VisualizerMode.CIRCULAR_SPECTRUM && song != null) {
                        val artworkSize = minOf(maxWidth, maxHeight) * (CIRCLE_INNER * 2 * ARTWORK_FILL)
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(artworkSize * 1.28f)
                                        .graphicsLayer {
                                            frame.longValue
                                            val bass = bassEnergy(engine.spectrum)
                                            alpha = if (settings.reduceMotion) 0.28f else 0.26f + bass * 0.40f
                                        }.background(
                                            Brush.radialGradient(
                                                0f to palette.mid.copy(alpha = 0.72f),
                                                1f to Color.Transparent,
                                            ),
                                            CircleShape,
                                        ),
                            )
                            SongArtwork(
                                song = song,
                                modifier =
                                    Modifier
                                        .size(artworkSize)
                                        .graphicsLayer {
                                            frame.longValue
                                            val scale =
                                                if (settings.reduceMotion || !isPlaying) {
                                                    1f
                                                } else {
                                                    1f + bassEnergy(engine.spectrum) * BASS_PULSE_MAX
                                                }
                                            scaleX = scale
                                            scaleY = scale
                                        }.clip(CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                            )
                        }
                    }
                    VisualizerCanvas(
                        mode = settings.mode,
                        engine = engine,
                        peaks = peaks,
                        palette = palette,
                        frame = frame,
                        modifier = Modifier.fillMaxSize(),
                    )
                    StatusMessage(status = status, song = song)
                }
                TrackInfo(song = song)
                TransportDeck(
                    isPlaying = isPlaying,
                    accent = palette.mid,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                )
            }

            if (showQuickSettings) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(top = 60.dp, end = Spacing.lg),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    QuickSettingsPopover(
                        settings = settings,
                        accent = palette.mid,
                        onSensitivity = viewModel::setSensitivity,
                        onSmoothing = viewModel::setSmoothing,
                        onReduceMotion = viewModel::setReduceMotion,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberArtworkAccent(
    song: Song?,
    fallback: Color,
): Color {
    val context = LocalContext.current
    val accent by produceState(initialValue = fallback, key1 = song?.uri, key2 = song?.artworkUri, key3 = fallback) {
        if (song == null) {
            value = fallback
            return@produceState
        }
        val extracted =
            withContext(Dispatchers.Default) {
                val bitmap = ArtworkLoader.load(context, song.uri, song.artworkUri, ARTWORK_SAMPLE_PX)
                if (bitmap == null) {
                    null
                } else {
                    val colors = DominantColorExtractor.extractColors(bitmap)
                    if (colors.isAchromatic) null else colors.accentColor
                }
            }
        value = extracted ?: fallback
    }
    return accent
}

@Composable
private fun VisualizerHeader(
    onClose: () -> Unit,
    onToggleSettings: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
    ) {
        PressIconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.visualizer_cd_close),
                tint = VisualizerBaseInk,
            )
        }
        Text(
            text = stringResource(R.string.player_menu_visualizer),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = VisualizerBaseInk,
            modifier = Modifier.weight(1f).padding(start = Spacing.xs),
        )
        PressIconButton(onClick = onToggleSettings) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = stringResource(R.string.settings_category_visualizer_title),
                tint = VisualizerBaseInk,
            )
        }
    }
}

@Composable
private fun ModeSegmentedControl(
    selectedMode: VisualizerMode,
    onSelect: (VisualizerMode) -> Unit,
) {
    val modes =
        remember {
            listOf(
                VisualizerMode.SPECTRUM_BARS to R.string.visualizer_mode_bars,
                VisualizerMode.CIRCULAR_SPECTRUM to R.string.visualizer_mode_circle,
                VisualizerMode.OSCILLOSCOPE to R.string.visualizer_mode_waveform,
            )
        }
    val selectedIndex = modes.indexOfFirst { it.first == selectedMode }.coerceAtLeast(0)
    val capsuleFraction by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = Motion.expressive(),
        label = "VisualizerModeCapsule",
    )
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xs, bottom = Spacing.sm)
                .height(42.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(4.dp),
    ) {
        val segmentWidth = maxWidth / modes.size
        Box(
            modifier =
                Modifier
                    .graphicsLayer { translationX = segmentWidth.toPx() * capsuleFraction }
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.24f),
                            1f to Color.White.copy(alpha = 0.12f),
                        ),
                    ).border(0.75.dp, Color.White.copy(alpha = 0.30f), CircleShape),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            modes.forEach { (mode, labelRes) ->
                val active = mode == selectedMode
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(role = Role.Tab) { onSelect(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) VisualizerBaseInk else VisualizerBaseInk.copy(alpha = 0.68f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSettingsPopover(
    settings: VisualizerSettings,
    accent: Color,
    onSensitivity: (VisualizerSensitivity) -> Unit,
    onSmoothing: (VisualizerSmoothing) -> Unit,
    onReduceMotion: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier =
            Modifier
                .width(260.dp)
                .clip(shape)
                .background(Color(0xFF14181A).copy(alpha = 0.88f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ).padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = stringResource(R.string.settings_visualizer_sensitivity_title),
            style = MaterialTheme.typography.labelMedium,
            color = VisualizerMutedInk,
        )
        QuickPillRow(
            labels =
                listOf(
                    stringResource(R.string.settings_visualizer_sensitivity_low),
                    stringResource(R.string.settings_visualizer_sensitivity_normal),
                    stringResource(R.string.settings_visualizer_sensitivity_high),
                ),
            selectedIndex = settings.sensitivity.ordinal,
            accent = accent,
            onSelect = { onSensitivity(VisualizerSensitivity.entries[it]) },
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.settings_visualizer_movement_title),
            style = MaterialTheme.typography.labelMedium,
            color = VisualizerMutedInk,
        )
        QuickPillRow(
            labels =
                listOf(
                    stringResource(R.string.settings_visualizer_movement_responsive),
                    stringResource(R.string.settings_visualizer_movement_balanced),
                    stringResource(R.string.settings_visualizer_movement_smooth),
                ),
            selectedIndex = settings.smoothing.ordinal,
            accent = accent,
            onSelect = { onSmoothing(VisualizerSmoothing.entries[it]) },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.settings_visualizer_reduce_motion_title),
                style = MaterialTheme.typography.bodyMedium,
                color = VisualizerBaseInk,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = settings.reduceMotion,
                onCheckedChange = onReduceMotion,
            )
        }
    }
}

@Composable
private fun QuickPillRow(
    labels: List<String>,
    selectedIndex: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (selected) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                        .border(
                            0.75.dp,
                            if (selected) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f),
                            CircleShape,
                        ).clickable(role = Role.RadioButton) { onSelect(index) }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) VisualizerBaseInk else VisualizerBaseInk.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatusMessage(
    status: VisualizerStatus,
    song: Song?,
) {
    val textRes =
        when {
            song == null -> R.string.visualizer_empty
            status == VisualizerStatus.UNAVAILABLE -> R.string.visualizer_unavailable
            status == VisualizerStatus.WAITING -> R.string.visualizer_waiting
            status == VisualizerStatus.PAUSED -> R.string.visualizer_paused
            else -> null
        } ?: return
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodyMedium,
        color = VisualizerBaseInk.copy(alpha = 0.85f),
        textAlign = TextAlign.Center,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    )
}

@Composable
private fun TrackInfo(song: Song?) {
    if (song == null) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = VisualizerBaseInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = VisualizerMutedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransportDeck(
    isPlaying: Boolean,
    accent: Color,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressIconButton(onClick = onPrevious) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = stringResource(R.string.cd_previous_track),
                tint = VisualizerBaseInk,
                modifier = Modifier.size(IconSize.large),
            )
        }
        Box(
            modifier =
                Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.24f),
                            1f to accent.copy(alpha = 0.18f),
                        ),
                    ).border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                    .clickable(role = Role.Button, onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                tint = VisualizerBaseInk,
                modifier = Modifier.size(IconSize.hero),
            )
        }
        PressIconButton(onClick = onNext) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = stringResource(R.string.cd_next_track),
                tint = VisualizerBaseInk,
                modifier = Modifier.size(IconSize.large),
            )
        }
    }
}

/**
 * Draws the engine's current values. Reading [frame] in the draw phase makes each analysed frame
 * redraw only this canvas. Geometry buffers are reused across frames.
 */
@Composable
private fun VisualizerCanvas(
    mode: VisualizerMode,
    engine: VisualizerEngine,
    peaks: PeakTracker,
    palette: VisualizerPalette,
    frame: MutableLongState,
    modifier: Modifier = Modifier,
) {
    val path = remember { Path() }
    val fillPath = remember { Path() }
    val description =
        stringResource(
            when (mode) {
                VisualizerMode.SPECTRUM_BARS -> R.string.visualizer_cd_bars
                VisualizerMode.CIRCULAR_SPECTRUM -> R.string.visualizer_cd_circle
                VisualizerMode.OSCILLOSCOPE -> R.string.visualizer_cd_waveform
            },
        )
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        frame.longValue // redraw on every analysed frame
        when (mode) {
            VisualizerMode.SPECTRUM_BARS -> drawBars(engine.spectrum, peaks.values, palette)
            VisualizerMode.CIRCULAR_SPECTRUM -> drawRadialSpectrum(engine.spectrum, palette)
            VisualizerMode.OSCILLOSCOPE -> drawSmoothScope(engine.waveform, path, fillPath, palette)
        }
    }
}

private fun DrawScope.drawBars(
    levels: FloatArray,
    peaks: FloatArray,
    palette: VisualizerPalette,
) {
    val count = levels.size
    val slot = size.width / count
    val barWidth = slot * BAR_FILL
    val baseline = size.height * BARS_BASELINE
    val maxHeight = size.height * BARS_HEIGHT
    val minHeight = MIN_BAR.dp.toPx()
    val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
    val peakRadius = (barWidth * 0.44f).coerceAtLeast(1.4.dp.toPx())

    drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(0f, baseline),
        end = Offset(size.width, baseline),
        strokeWidth = 1.dp.toPx(),
    )

    val barBrush =
        Brush.verticalGradient(
            0f to palette.tip.copy(alpha = 0.98f),
            0.42f to palette.mid.copy(alpha = 0.88f),
            1f to palette.base.copy(alpha = 0.36f),
            startY = baseline - maxHeight,
            endY = baseline,
        )
    val reflectionBrush =
        Brush.verticalGradient(
            0f to palette.mid.copy(alpha = 0.22f),
            1f to Color.Transparent,
            startY = baseline,
            endY = baseline + maxHeight * 0.22f,
        )

    for (i in 0 until count) {
        val level = levels[i]
        val height = (level * maxHeight).coerceAtLeast(minHeight)
        val x = i * slot + (slot - barWidth) / 2f
        val top = baseline - height
        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, top),
            size = Size(barWidth, height),
            cornerRadius = radius,
        )
        drawRoundRect(
            brush = reflectionBrush,
            topLeft = Offset(x, baseline + 2.dp.toPx()),
            size = Size(barWidth, height * 0.22f),
            cornerRadius = radius,
        )
        val peak = peaks[i]
        if (peak > 0.06f) {
            val peakY = baseline - (peak * maxHeight).coerceAtLeast(minHeight) - 6.dp.toPx()
            drawCircle(
                color = palette.tip.copy(alpha = 0.86f),
                radius = peakRadius,
                center = Offset(x + barWidth / 2f, peakY),
            )
        }
    }
}

private fun DrawScope.drawRadialSpectrum(
    levels: FloatArray,
    palette: VisualizerPalette,
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val minDim = min(size.width, size.height)
    val inner = minDim * CIRCLE_INNER
    val reach = minDim * CIRCLE_REACH
    val spokes = levels.size * 2
    val stroke = (2 * PI * inner / spokes * SPOKE_FILL).toFloat()

    drawCircle(
        color = Color.White.copy(alpha = 0.22f),
        radius = inner,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )

    // Mirrored halves: bass at the top, treble at the bottom on both sides.
    for (s in 0 until spokes) {
        val band = if (s < levels.size) s else spokes - 1 - s
        val level = levels[band]
        val angle = (2 * PI * s / spokes - PI / 2).toFloat()
        val dx = cos(angle)
        val dy = sin(angle)
        val start = Offset(center.x + dx * (inner + stroke), center.y + dy * (inner + stroke))
        val length = (level * reach).coerceAtLeast(MIN_BAR.dp.toPx())
        val end = Offset(start.x + dx * length, start.y + dy * length)
        drawLine(
            color = lerp(palette.base, palette.tip, level.coerceIn(0f, 1f)).copy(alpha = 0.45f + 0.55f * level),
            start = start,
            end = end,
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawSmoothScope(
    samples: FloatArray,
    path: Path,
    fillPath: Path,
    palette: VisualizerPalette,
) {
    val mid = size.height / 2f
    val amplitude = size.height * SCOPE_HEIGHT
    drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(0f, mid),
        end = Offset(size.width, mid),
        strokeWidth = 1.dp.toPx(),
    )
    path.reset()
    val step = size.width / (samples.size - 1)
    path.moveTo(0f, mid - samples[0] * amplitude)
    for (i in 1 until samples.size - 1) {
        val xCurr = i * step
        val yCurr = mid - samples[i] * amplitude
        val xNext = (i + 1) * step
        val yNext = mid - samples[i + 1] * amplitude
        path.quadraticTo(xCurr, yCurr, (xCurr + xNext) / 2f, (yCurr + yNext) / 2f)
    }
    path.lineTo(size.width, mid - samples[samples.size - 1] * amplitude)

    fillPath.reset()
    fillPath.addPath(path)
    fillPath.lineTo(size.width, mid)
    fillPath.lineTo(0f, mid)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush =
            Brush.verticalGradient(
                0f to palette.mid.copy(alpha = 0.28f),
                0.5f to palette.base.copy(alpha = 0.05f),
                1f to palette.mid.copy(alpha = 0.28f),
                startY = mid - amplitude,
                endY = mid + amplitude,
            ),
    )
    drawPath(
        path = path,
        color = palette.mid.copy(alpha = 0.42f),
        style = Stroke(width = SCOPE_GLOW_STROKE.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = path,
        color = palette.tip.copy(alpha = 0.96f),
        style = Stroke(width = SCOPE_CORE_STROKE.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun bassEnergy(spectrum: FloatArray): Float {
    val count = min(4, spectrum.size)
    if (count == 0) return 0f
    var sum = 0f
    for (i in 0 until count) sum += spectrum[i]
    return (sum / count).coerceIn(0f, 1f)
}
