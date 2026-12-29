package com.erhu.erhu.onboarding

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.erhu.erhu.R
import com.erhu.erhu.audioPermission
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.core.designsystem.component.ScrollMoreContainer
import com.erhu.erhu.core.designsystem.foundation.Motion
import com.erhu.erhu.core.designsystem.theme.ErhuTheme
import com.erhu.erhu.core.designsystem.theme.LocalGlassBackdrop
import com.erhu.erhu.core.designsystem.theme.glassBackdropSource
import com.erhu.erhu.core.designsystem.theme.rememberGlassBackdrop
import com.erhu.erhu.feature.library.LibrarySection
import com.erhu.erhu.feature.library.NavigationQuickAccessPicker
import com.erhu.erhu.feature.library.navigationQuickAccess
import com.erhu.erhu.feature.settings.component.SettingsSwitchRow
import com.erhu.erhu.feature.settings.theme.GlassIntensityControl
import com.erhu.erhu.findActivity
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import com.erhu.erhu.core.common.R as CommonR
import com.erhu.erhu.feature.library.R as LibraryR

@Suppress("MagicNumber") // Onboarding palette, isolated from the app theme.
private val IntroductionBackground = Color(0xff0b0e11)

/** Comfortable max width for onboarding content on foldables and tablets; phones stay edge-to-edge. */
private val OnboardingContentMaxWidth = 600.dp

/** Local UI state is saveable; completion, VYBE visibility and glass use existing persisted settings. */
@Suppress("LongMethod", "CyclomaticComplexMethod") // Existing declarative navigation/permission tree.
@Composable
fun OnboardingScreen(
    vybeEnabled: Boolean,
    onVybeEnabledChange: (Boolean) -> Unit,
    onFinish: suspend () -> Boolean = { false },
    onExit: () -> Unit,
    glassEffectEnabled: Boolean,
    onGlassEffectEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    quickAccessOnly: Boolean = false,
    legacyStartSection: String = "",
    onConfirmShortcuts: (suspend (List<String>) -> Boolean)? = null,
    glassIntensity: Float = 0.5f,
    onGlassIntensityChange: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNavigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (lightStatus != null) controller.isAppearanceLightStatusBars = lightStatus
            if (lightNavigation != null) controller.isAppearanceLightNavigationBars = lightNavigation
        }
    }
    var resumed by remember { mutableStateOf(false) }
    var motionEnabled by remember { mutableStateOf(true) }
    LifecycleResumeEffect(context) {
        resumed = true
        motionEnabled = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        onPauseOrDispose { resumed = false }
    }
    val permission = audioPermission()

    fun permissionGranted() = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var mediaGranted by remember { mutableStateOf(permissionGranted()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }

    fun refreshPermission() {
        mediaGranted = permissionGranted()
        permanentlyDenied = requested &&
            !mediaGranted &&
            context.findActivity()?.let {
                !ActivityCompat.shouldShowRequestPermissionRationale(it, permission)
            } == true
    }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshPermission()
        }
    LifecycleResumeEffect(permission) {
        refreshPermission()
        onPauseOrDispose {}
    }
    val widgetsAvailable =
        remember(context) {
            runCatching {
                val receivers = setOf("MusicWidgetReceiver", "GlassMusicWidgetReceiver", "VinylMusicWidgetReceiver")
                val available =
                    AppWidgetManager
                        .getInstance(context)
                        .installedProviders
                        .filter { it.provider.packageName == context.packageName }
                        .map { it.provider.className.substringAfterLast('.') }
                        .toSet()
                available.containsAll(receivers)
            }.getOrDefault(false)
        }
    val initialSetup = onConfirmShortcuts != null && !quickAccessOnly
    val permissionRequired = initialSetup && !mediaGranted
    val pages =
        remember(vybeEnabled, widgetsAvailable, quickAccessOnly, initialSetup) {
            if (quickAccessOnly) listOf(IntroductionPage.QUICK_ACCESS) else introductionPages(vybeEnabled, initialSetup)
        }
    var shortcutDraft by rememberSaveable {
        val initial =
            if (quickAccessOnly) {
                val legacy = navigationQuickAccess(emptyList(), vybeEnabled).map { it.name }
                val start = legacy.firstOrNull { it.equals(legacyStartSection, ignoreCase = true) }
                navigationQuickAccess(listOfNotNull(start) + legacy, vybeEnabled)
            } else {
                listOf(LibrarySection.TRACKS)
            }
        mutableStateOf(ArrayList(initial.map { it.name }))
    }
    val shortcuts = navigationQuickAccess(shortcutDraft, vybeEnabled)
    val initialLanguageTag =
        remember(context) {
            AppLocaleManager.selectedLanguageTag(context)
        }
    var selectedLanguageTag by rememberSaveable { mutableStateOf(initialLanguageTag) }
    var savedPage by rememberSaveable { mutableStateOf(IntroductionPage.LANGUAGE.name) }
    var finishing by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun finish(skip: Boolean = false) {
        refreshPermission()
        if (initialSetup && !permissionGranted()) return
        if (!finishing) {
            finishing = true
            saveError = false
            scope.launch {
                refreshPermission()
                if (initialSetup && !permissionGranted()) {
                    finishing = false
                    return@launch
                }
                val selection = if (skip && shortcutDraft.size == 1) navigationQuickAccess(emptyList(), vybeEnabled) else shortcuts
                val confirmed = onConfirmShortcuts?.invoke(selection.map { it.name }) ?: onFinish()
                if (!confirmed) {
                    finishing = false
                    saveError = true
                }
            }
        }
    }
    val colors =
        darkColorScheme(
            primary = Color(0xfff3f2ee),
            onPrimary = IntroductionBackground,
            secondary = Color(0xfff3f2ee),
            onSecondary = IntroductionBackground,
            background = IntroductionBackground,
            surface = Color(0xff191b1d),
            onSurface = Color(0xfff3f2ee),
            onSurfaceVariant = Color(0xffb7bab7),
            secondaryContainer = Color(0xff35383a),
            onSecondaryContainer = Color.White,
            outline = Color(0xff45494a),
        )
    OnboardingGlassEnvironment(glassEffectEnabled, glassIntensity) {
        MaterialTheme(colorScheme = colors) {
            Surface(color = Color.Transparent, contentColor = colors.onSurface) {
                // Discard legacy numeric pager state; the saved page identity above owns migration.
                key("eight-page-onboarding", pages) {
                    val welcomeIndex = pages.indexOf(IntroductionPage.WELCOME)
                    val accessiblePageCount = if (permissionRequired) welcomeIndex + 1 else pages.size
                    val pager =
                        rememberPagerState(
                            initialPage = restoredIntroductionPage(savedPage, pages).coerceAtMost(accessiblePageCount - 1),
                            pageCount = { accessiblePageCount },
                        )
                    // Also clamp restored pager state and an in-flight scroll after permission revocation.
                    LaunchedEffect(pager, permissionRequired) {
                        if (permissionRequired && (pager.currentPage > welcomeIndex || pager.targetPage > welcomeIndex)) {
                            pager.scrollToPage(welcomeIndex)
                        }
                    }
                    LaunchedEffect(pager) {
                        snapshotFlow { pager.settledPage }.collect { savedPage = pages[it].name }
                    }
                    val previous: () -> Unit = {
                        if (!finishing) {
                            if (pager.targetPage == 0) {
                                onExit()
                            } else {
                                scope.launch {
                                    pager.animateScrollToPage(
                                        (pager.targetPage - 1).coerceAtLeast(0),
                                        animationSpec = tween(if (motionEnabled) Motion.CONTENT else 0, easing = Motion.Standard),
                                    )
                                }
                            }
                        }
                    }
                    BackHandler(onBack = previous)
                    var entered by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { entered = true }
                    val entrance by animateFloatAsState(if (entered) 1f else 0f, tween(Motion.CONTENT), label = "introductionEntrance")
                    Column(
                        modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .graphicsLayer { alpha = entrance },
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Row(
                                Modifier
                                    .widthIn(max = OnboardingContentMaxWidth)
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Image(painterResource(R.drawable.erhu_logo), null, Modifier.size(32.dp))
                                    Image(
                                        painterResource(R.drawable.onb_wordmark),
                                        stringResource(R.string.app_name),
                                        Modifier.width(82.dp).height(32.dp),
                                    )
                                }
                                if (!quickAccessOnly) {
                                    TextButton(onClick = { finish(skip = true) }, enabled = !finishing && !permissionRequired) {
                                        Text(stringResource(CommonR.string.action_skip))
                                    }
                                }
                            }
                        }
                        HorizontalPager(
                            state = pager,
                            key = { pages[it].name },
                            userScrollEnabled = !finishing,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { index ->
                            val page = pages[index]
                            if (page == IntroductionPage.QUICK_ACCESS) {
                                val quickAccessContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                                    Text(
                                        stringResource(
                                            if (quickAccessOnly) LibraryR.string.navigation_quick_access_title else page.titleRes,
                                        ),
                                        style = MaterialTheme.typography.headlineSmall,
                                        modifier = Modifier.semantics { heading() },
                                    )
                                    NavigationQuickAccessPicker(
                                        selected = shortcuts,
                                        vybeEnabled = vybeEnabled,
                                        onSelectionChange = { updated -> shortcutDraft = ArrayList(updated.map { it.name }) },
                                        motionEnabled = motionEnabled,
                                        compact = !quickAccessOnly,
                                    )
                                    if (!quickAccessOnly) {
                                        val glassSupported = com.erhu.erhu.core.designsystem.theme.ErhuGlass.isSupported
                                        val effectiveGlass = glassEffectEnabled && glassSupported
                                        SettingsSwitchRow(
                                            title = stringResource(CommonR.string.onboarding_glass_title),
                                            summary =
                                                if (glassSupported) {
                                                    stringResource(CommonR.string.onboarding_glass_summary)
                                                } else {
                                                    "Glass effect is only for Android 12+"
                                                },
                                            checked = effectiveGlass,
                                            onCheckedChange = onGlassEffectEnabledChange,
                                            enabled = glassSupported,
                                        )
                                        GlassIntensityControl(
                                            opacity = glassIntensity,
                                            onOpacityChange = onGlassIntensityChange,
                                            modifier = Modifier.weight(1f),
                                            compact = true,
                                            enabled = effectiveGlass,
                                        )
                                    }
                                }
                                if (quickAccessOnly) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                        ScrollMoreContainer(
                                            modifier = Modifier.widthIn(max = OnboardingContentMaxWidth).fillMaxSize(),
                                            fadeColor = IntroductionBackground,
                                            contentModifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                                            content = quickAccessContent,
                                        )
                                    }
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                        Column(
                                            modifier =
                                                Modifier
                                                    .widthIn(max = OnboardingContentMaxWidth)
                                                    .fillMaxSize()
                                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            content = quickAccessContent,
                                        )
                                    }
                                }
                            } else {
                                IntroductionContent(
                                    page = page,
                                    active = resumed && pager.settledPage == index && !pager.isScrollInProgress,
                                    motionEnabled = motionEnabled,
                                    pageOffset = { ((pager.currentPage - index) + pager.currentPageOffsetFraction).absoluteValue },
                                    mediaGranted = mediaGranted,
                                    requested = requested,
                                    permanentlyDenied = permanentlyDenied,
                                    onRequestPermission = {
                                        requested = true
                                        permissionLauncher.launch(permission)
                                    },
                                    onOpenSettings = {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null),
                                            ),
                                        )
                                    },
                                    vybeEnabled = vybeEnabled,
                                    onVybeEnabledChange = onVybeEnabledChange,
                                    showReadyVybeChoice = !initialSetup,
                                    widgetsAvailable = widgetsAvailable,
                                    selectedLanguageTag = selectedLanguageTag,
                                    onLanguageSelected = { tag ->
                                        selectedLanguageTag = tag
                                        AppLocaleManager.setLanguageTag(context, tag)
                                    },
                                )
                            }
                        }
                        Box(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                modifier = Modifier.widthIn(max = OnboardingContentMaxWidth).fillMaxWidth(),
                                color = Color(0xed11161b),
                                shape = RoundedCornerShape(28.dp),
                            ) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 16.dp),
                                ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        pages.indices.forEach { i ->
                                            val emphasis by animateFloatAsState(
                                                if (i == pager.currentPage) 1f else .35f,
                                                tween(Motion.MICRO),
                                                label = "pageIndicator",
                                            )
                                            Box(
                                                Modifier
                                                    .width(12.dp)
                                                    .height(4.dp)
                                                    .graphicsLayer {
                                                        scaleX = emphasis
                                                        alpha = emphasis
                                                    }.background(Color.White, CircleShape),
                                            )
                                        }
                                    }
                                    Text(
                                        stringResource(CommonR.string.onboarding_page_indicator, pager.currentPage + 1, pages.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (saveError) {
                                    Text(
                                        stringResource(CommonR.string.onboarding_save_error),
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = previous,
                                        enabled = pager.targetPage > 0 && !finishing,
                                    ) { Text(stringResource(CommonR.string.action_back)) }
                                    Spacer(Modifier.weight(1f))
                                    Button(
                                        onClick = {
                                            refreshPermission()
                                            if (pager.settledPage == pages.lastIndex) {
                                                finish()
                                            } else {
                                                scope.launch {
                                                    val lastAccessiblePage =
                                                        if (initialSetup && !permissionGranted()) welcomeIndex else pages.lastIndex
                                                    pager.animateScrollToPage(
                                                        (pager.targetPage + 1).coerceAtMost(lastAccessiblePage),
                                                        animationSpec =
                                                            tween(
                                                                if (motionEnabled) Motion.CONTENT else 0,
                                                                easing = Motion.Standard,
                                                            ),
                                                    )
                                                }
                                            }
                                        },
                                        enabled = !finishing && (!permissionRequired || pager.targetPage < welcomeIndex),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            stringResource(
                                                when {
                                                    finishing -> CommonR.string.action_saving
                                                    quickAccessOnly -> R.string.onboarding_quick_access_confirm
                                                    pager.settledPage == pages.lastIndex -> CommonR.string.onboarding_start_listening
                                                    pager.settledPage == 0 && pages.firstOrNull() == IntroductionPage.LANGUAGE ->
                                                        CommonR.string.action_continue
                                                    else -> CommonR.string.action_next
                                                },
                                            ),
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList") // Keep the existing page explanations and callbacks together.
@Composable
private fun IntroductionContent(
    page: IntroductionPage,
    active: Boolean,
    motionEnabled: Boolean,
    pageOffset: () -> Float,
    mediaGranted: Boolean,
    requested: Boolean,
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    vybeEnabled: Boolean,
    onVybeEnabledChange: (Boolean) -> Unit,
    widgetsAvailable: Boolean,
    showReadyVybeChoice: Boolean,
    selectedLanguageTag: String?,
    onLanguageSelected: (String?) -> Unit,
) {
    val carouselPage = page in listOf(IntroductionPage.ARTWORK, IntroductionPage.LYRICS, IntroductionPage.SOUND)
    val pageModifier =
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val offset = if (motionEnabled) pageOffset().coerceIn(0f, 1f) else 0f
                alpha = 1f - offset * .18f
                translationY = offset * 6.dp.toPx()
            }
    val pageContent: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        Text(
            stringResource(page.titleRes),
            style =
                if (page == IntroductionPage.WELCOME ||
                    page == IntroductionPage.READY ||
                    page == IntroductionPage.LANGUAGE
                ) {
                    MaterialTheme.typography.displaySmall
                } else {
                    MaterialTheme.typography.headlineLarge
                },
            fontWeight = FontWeight.SemiBold,
            modifier =
                Modifier.semantics {
                    heading()
                },
        )
        Text(
            stringResource(page.descriptionRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (page == IntroductionPage.LANGUAGE) {
            LanguageSelectionContent(
                selectedTag = selectedLanguageTag,
                onLanguageSelected = onLanguageSelected,
            )
        }
        if (page == IntroductionPage.READY) {
            IntroductionVisual(page, null, active, motionEnabled)
        }
        if (page == IntroductionPage.VYBE) {
            ExistingPreviewImages(vybePreviews())
        }
        if (page == IntroductionPage.VYBE || (page == IntroductionPage.READY && showReadyVybeChoice)) {
            SettingsSwitchRow(
                title = stringResource(CommonR.string.onboarding_vybe_title),
                summary = stringResource(CommonR.string.onboarding_vybe_summary),
                checked = vybeEnabled,
                onCheckedChange = onVybeEnabledChange,
            )
        }
        if (page == IntroductionPage.READY) {
            if (widgetsAvailable) {
                Text(stringResource(CommonR.string.onboarding_page_widgets_title), style = MaterialTheme.typography.titleLarge)
                WidgetPreviewGrid()
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.CheckCircle, null)
                Text(
                    stringResource(
                        if (mediaGranted) {
                            CommonR.string.onboarding_permission_allowed
                        } else {
                            CommonR.string.permission_music_title
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                stringResource(CommonR.string.onboarding_ready_choose_song),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        when (page) {
            IntroductionPage.WELCOME -> {
                PairedRecordingPreviews(PreviewRecording.NOW_PLAYING, PreviewRecording.HOME, active)
                SettingsSwitchRow(
                    title = stringResource(R.string.onboarding_music_access),
                    summary = stringResource(CommonR.string.permission_music_rationale),
                    checked = mediaGranted,
                    onCheckedChange = { if (mediaGranted || permanentlyDenied) onOpenSettings() else onRequestPermission() },
                )
                if (!mediaGranted && requested && permanentlyDenied) {
                    Text(
                        stringResource(
                            if (permanentlyDenied) {
                                CommonR.string.permission_music_permanently_denied
                            } else {
                                CommonR.string.permission_music_rationale
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IntroductionPage.ARTWORK -> UtilityPreviewCarousel(active, motionEnabled, Modifier.weight(1f))
            IntroductionPage.LYRICS ->
                RecordingCarousel(
                    listOf(PreviewRecording.LYRICS, PreviewRecording.QUEUE),
                    active,
                    motionEnabled,
                    Modifier.weight(1f),
                )
            IntroductionPage.SOUND ->
                RecordingCarousel(
                    listOf(PreviewRecording.EQUALIZER, PreviewRecording.TRANSITIONS),
                    active,
                    motionEnabled,
                    Modifier.weight(1f),
                )
            else -> Unit
        }
        if (page == IntroductionPage.VYBE) {
            Text(
                stringResource(CommonR.string.onboarding_vybe_pack_later),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (carouselPage) {
        Box(modifier = pageModifier, contentAlignment = Alignment.TopCenter) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = OnboardingContentMaxWidth)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = pageContent,
            )
        }
    } else {
        Box(modifier = pageModifier, contentAlignment = Alignment.TopCenter) {
            ScrollMoreContainer(
                modifier = Modifier.widthIn(max = OnboardingContentMaxWidth).fillMaxSize(),
                fadeColor = IntroductionBackground,
                contentModifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp), content = pageContent)
                },
            )
        }
    }
}

@Composable
private fun LanguageSelectionContent(
    selectedTag: String?,
    onLanguageSelected: (String?) -> Unit,
) {
    val context = LocalContext.current
    val systemLanguageName = remember(context, selectedTag) { AppLocaleManager.systemLanguageDisplayName(context) }
    val systemSummary =
        if (systemLanguageName.isNotBlank()) {
            stringResource(CommonR.string.settings_language_system_default_summary, systemLanguageName)
        } else {
            stringResource(CommonR.string.settings_language_system_default_fallback)
        }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LanguageSelectionItem(
            title = stringResource(CommonR.string.settings_language_system_default),
            subtitle = systemSummary,
            isSelected = selectedTag == null,
            onClick = { onLanguageSelected(null) },
        )
        AppLocaleManager.supportedLanguages.forEach { language ->
            LanguageSelectionItem(
                title = language.nativeName,
                subtitle = language.englishName.takeIf { it != language.nativeName },
                isSelected = language.tag == selectedTag,
                onClick = { onLanguageSelected(language.tag) },
            )
        }
    }
}

@Composable
private fun LanguageSelectionItem(
    title: String,
    subtitle: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) Color(0xff2d3238) else Color(0xff181b1e),
        border =
            BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            LanguageSelectionIndicator(isSelected)
        }
    }
}

@Composable
private fun LanguageSelectionIndicator(isSelected: Boolean) {
    if (isSelected) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    } else {
        Box(
            modifier =
                Modifier
                    .size(20.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        )
    }
}

/** Glass consumers sample only the separately drawn background, never their own surfaces. */
@Composable
private fun OnboardingGlassEnvironment(
    enabled: Boolean,
    strength: Float,
    content: @Composable () -> Unit,
) {
    ErhuTheme(glassEffectEnabled = enabled, popupGlassOpacity = strength) {
        val backdrop = rememberGlassBackdrop("onboarding-background", screenCoordinates = true)
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .glassBackdropSource(backdrop)
                        .background(Brush.verticalGradient(listOf(IntroductionBackground, Color(0xff131a20), IntroductionBackground))),
                )
                content()
            }
        }
    }
}
