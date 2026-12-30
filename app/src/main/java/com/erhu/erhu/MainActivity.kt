package com.erhu.erhu

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.erhu.erhu.core.datastore.repository.ThemeRepository
import com.erhu.erhu.core.playback.service.PlaybackServiceConnector
import com.erhu.erhu.feature.library.MetadataRepairOperation
import com.erhu.erhu.feature.library.service.MetadataRepairService
import com.erhu.erhu.perf.FrameDiagnostics
import com.erhu.erhu.ui.layout.rememberIsClamshellCoverScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var playbackServiceConnector: PlaybackServiceConnector

    @Inject lateinit var announcements: com.erhu.erhu.announcements.AnnouncementController

    @Inject lateinit var metadataRepair: MetadataRepairOperation

    @Inject lateinit var themeRepository: ThemeRepository

    private fun openMetadataRepair(intent: Intent) {
        if (intent.getBooleanExtra(MetadataRepairService.EXTRA_OPEN_REPAIR, false)) {
            intent.removeExtra(MetadataRepairService.EXTRA_OPEN_REPAIR)
            metadataRepair.requestOpen()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openMetadataRepair(intent)
        announcements.requestFromNotification(intent.getStringExtra(com.erhu.erhu.announcements.ANNOUNCEMENT_EXTRA))
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openMetadataRepair(intent)
        if (savedInstanceState ==
            null
        ) {
            announcements.requestFromNotification(intent.getStringExtra(com.erhu.erhu.announcements.ANNOUNCEMENT_EXTRA))
        }
        // Bind the MediaLibraryService up front so the media session (and the
        // notification / lock-screen controls) exist as soon as playback starts.
        playbackServiceConnector.ensureConnected()
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes =
                window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
        }
        // Debug builds: slow frames logged with what the app was doing (no-op otherwise).
        FrameDiagnostics.install(this)
        // Compose otherwise reports every appearing UI node to the system content-capture service
        // on the main thread; on Samsung that work lands in the frames of each track change.
        androidx.compose.ui.contentcapture.ContentCaptureManager.isEnabled = false
        setContent {
            val portraitImmersive by themeRepository.portraitImmersiveMode.collectAsState()
            val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val isClamshellCover = rememberIsClamshellCoverScreen()
            val hideStatusBars = isLandscape || isClamshellCover || portraitImmersive
            val view = LocalView.current
            LaunchedEffect(hideStatusBars, isClamshellCover) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (isClamshellCover) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.navigationBars())
                    if (hideStatusBars) {
                        controller.hide(WindowInsetsCompat.Type.statusBars())
                    } else {
                        controller.show(WindowInsetsCompat.Type.statusBars())
                    }
                }
            }
            com.erhu.erhu.onboarding
                .AppEntry()
        }
    }
}
