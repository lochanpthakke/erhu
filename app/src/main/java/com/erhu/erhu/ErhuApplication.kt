package com.erhu.erhu

import android.app.Application
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.erhu.erhu.app.theme.CrashThemeHandler
import com.erhu.erhu.core.common.artwork.ArtworkLoader
import com.erhu.erhu.core.common.locale.AppLocaleManager
import com.erhu.erhu.widget.WidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class ErhuApplication :
    Application(),
    Configuration.Provider,
    ImageLoaderFactory {
    @Inject
    lateinit var widgetUpdater: WidgetUpdater

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var crashThemeHandler: CrashThemeHandler

    @Inject lateinit var announcements: com.erhu.erhu.announcements.AnnouncementController

    @Inject lateinit var animatedArtworkRepository: com.erhu.erhu.core.database.repository.AnimatedArtworkRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(): ImageLoader =
        ImageLoader
            .Builder(this)
            .memoryCache {
                MemoryCache
                    .Builder(this)
                    .maxSizePercent(0.06)
                    .build()
            }.diskCache {
                DiskCache
                    .Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(25L * 1024 * 1024)
                    .build()
            }.components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }.build()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ArtworkLoader.trimMemory(level)
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        com.erhu.erhu.feature.library.remote.RemoteLibraryFeatures.googleDriveAvailable = BuildConfig.GOOGLE_DRIVE_ENABLED
        AppLocaleManager.restoreLegacyLocaleOnStartup(this)
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        crashThemeHandler.install()
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                    announcements.resumed()
                }

                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                    announcements.paused()
                }
            },
        )
        widgetUpdater.start()
        appScope.launch {
            com.erhu.erhu.announcements.AnnouncementPush
                .initialize(this@ErhuApplication)
            if (announcements.configured) {
                com.erhu.erhu.announcements.AnnouncementPush
                    .periodic(this@ErhuApplication)
            }
            com.erhu.erhu.widget.WidgetPreviewWorker
                .enqueue(this@ErhuApplication)
            androidx.work.WorkManager.getInstance(this@ErhuApplication).enqueueUniquePeriodicWork(
                "monthly-app-update-check",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                androidx.work
                    .PeriodicWorkRequestBuilder<MonthlyUpdateWorker>(30, java.util.concurrent.TimeUnit.DAYS)
                    .setConstraints(
                        androidx.work.Constraints
                            .Builder()
                            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                            .build(),
                    ).build(),
            )
            runCatching { animatedArtworkRepository.cleanupOnStartup() }
            runCatching {
                val apk = java.io.File(cacheDir, "updates/update.apk")
                if (apk.exists() && System.currentTimeMillis() - apk.lastModified() > 7L * 24 * 60 * 60 * 1000L) {
                    apk.delete()
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLocaleManager.notifyLocaleChanged()
    }
}
