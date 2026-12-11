package com.erhu.erhu.feature.library.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.erhu.erhu.core.database.repository.LibraryRepository
import com.erhu.erhu.core.datastore.repository.ThemeRepository
import com.erhu.erhu.core.model.RemoteProvider
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.model.SongLookup
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmbDownloadQueue @Inject constructor(
    @ApplicationContext private val context: Context,
    private val theme: ThemeRepository,
    private val files: SmbLocalDownload,
) {
    internal val lock = Mutex()
    private val directory = File(context.noBackupFilesDir, "smb-download-queue")

    internal fun requestFile(id: String): File = File(directory, UUID.fromString(id).toString() + ".json")

    suspend fun enqueue(songs: List<Song>): Int = withContext(Dispatchers.IO) {
        val remote = songs.filter { RemoteRef.parseStream(it.uri)?.provider == RemoteProvider.SMB }.distinctBy { it.uri }
        if (remote.isEmpty()) return@withContext 0
        val tree = if (theme.isCustomScanLocationEnabled.value) {
            theme.customScanLocationUri.value.takeIf { it.isNotBlank() }
                ?: throw IOException("Select your music folder in Settings → Library.")
        } else null
        files.validateDestination(tree)
        val id = UUID.randomUUID().toString()
        val request = OneTimeWorkRequestBuilder<SmbDownloadWorker>()
            .setInputData(Data.Builder().putString("request", id).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // Job payload lives in app storage, so even a 1,500-song playlist does not exceed WorkManager's input limit.
        directory.mkdirs()
        val file = requestFile(id)
        val payload = JSONObject().put("ids", JSONArray(remote.map { it.id })).put("tree", tree)
        val atomic = android.util.AtomicFile(file)
        val output = atomic.startWrite()
        try { output.write(payload.toString().toByteArray()); atomic.finishWrite(output) }
        catch (e: Exception) { atomic.failWrite(output); throw e }
        try {
            WorkManager.getInstance(context).enqueue(request).result.get()
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        remote.size
    }
}

@HiltWorker
class SmbDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val queue: SmbDownloadQueue,
    private val files: SmbLocalDownload,
    private val lookup: SongLookup,
    private val library: LibraryRepository,
) : CoroutineWorker(context, parameters) {
    private val manager = applicationContext.getSystemService(NotificationManager::class.java)
    private val notificationId = 7800 + (id.hashCode() and 0x3fffffff)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        queue.lock.withLock {
            val request = inputData.getString("request") ?: return@withLock Result.failure()
            val file = queue.requestFile(request)
            val payload = try { JSONObject(file.readText()) } catch (_: Exception) { return@withLock Result.failure() }
            val raw = payload.getJSONArray("ids")
            val ids = List(raw.length()) { raw.getLong(it) }
            val tree = payload.optString("tree").takeIf { it.isNotBlank() }
            var saved = 0
            var skipped = 0
            var failed = 0
            var error: String? = null
            var lastUpdate = 0L
            var rescanRequested = false
            try {
                setForeground(foreground(0, ids.size, "Preparing download…"))
                val songs = ids.chunked(200).flatMap { lookup.getSongsByIds(it) }.associateBy { it.id }
                for ((index, songId) in ids.withIndex()) {
                    val song = songs[songId]
                    val ref = song?.let { RemoteRef.parseStream(it.uri) }
                    if (song == null || ref?.provider != RemoteProvider.SMB) {
                        failed++
                        error = "A selected track is no longer available"
                        continue
                    }
                    setForeground(foreground(index, ids.size, song.title))
                    try {
                        val downloaded = files.download(song, ref, tree) { bytes, total ->
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastUpdate >= 750) {
                                lastUpdate = now
                                val percent = (bytes * 100.0 / total).toInt().coerceIn(0, 100)
                                notifyProgress(index, ids.size, "${song.title} · $percent%")
                            }
                        }
                        if (downloaded) saved++ else skipped++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed++
                        error = if (e is IOException) e.message ?: "I/O failure" else e.javaClass.simpleName
                    }
                }
                if (saved > 0 || skipped > 0) {
                    library.requestRescanAfterChange()
                    rescanRequested = true
                }
                file.delete()
                val retry = error?.let { "$it. Select Download again to retry incomplete tracks." }
                completion("$saved downloaded · $skipped already on device · $failed failed", retry)
                if (failed == 0) Result.success() else Result.failure()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                completion("Download stopped", e.message ?: e.javaClass.simpleName)
                Result.failure()
            } finally {
                if (!rescanRequested) withContext(NonCancellable) { library.requestRescanAfterChange() }
            }
        }
    }

    override suspend fun getForegroundInfo() = foreground(0, 0, "Preparing download…")

    private fun notification(done: Int, total: Int, status: String): NotificationCompat.Builder {
        manager.createNotificationChannel(NotificationChannel("smb-downloads", "Music downloads", NotificationManager.IMPORTANCE_LOW))
        return NotificationCompat.Builder(applicationContext, "smb-downloads")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (total > 0) "Downloading music · $done/$total" else "Downloading music")
            .setContentText(status).setProgress(total, done, total == 0).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", WorkManager.getInstance(applicationContext).createCancelPendingIntent(id))
    }

    private fun foreground(done: Int, total: Int, status: String): ForegroundInfo {
        val notification = notification(done, total, status).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId, notification)
    }

    private fun notifyProgress(done: Int, total: Int, status: String) {
        runCatching { manager.notify(notificationId, notification(done, total, status).build()) }
    }

    private fun completion(summary: String, error: String?) {
        runCatching {
            manager.notify(notificationId + 1, NotificationCompat.Builder(applicationContext, "smb-downloads")
                .setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("Music download finished")
                .setContentText(summary).setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(summary, error).joinToString("\n")))
                .setAutoCancel(true).build())
        }
    }
}

