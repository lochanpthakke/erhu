package com.erhu.erhu.feature.library.remote

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erhu.erhu.core.designsystem.component.GlassMenuItem
import com.erhu.erhu.core.model.RemoteProvider
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SmbDownloadViewModel @Inject constructor(private val queue: SmbDownloadQueue) : ViewModel() {
    fun download(songs: List<Song>, feedback: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val count = queue.enqueue(songs)
                if (count > 0) feedback(if (count == 1) "Song download queued" else "$count songs queued for download")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedback(e.message ?: "Could not queue download")
            }
        }
    }
}

@Composable
internal fun SmbDownloadMenuItem(songs: List<Song>, label: String, dismiss: () -> Unit) {
    if (songs.none { RemoteRef.parseStream(it.uri)?.provider == RemoteProvider.SMB }) return
    val vm: SmbDownloadViewModel = hiltViewModel()
    val context = LocalContext.current.applicationContext
    GlassMenuItem(
        icon = Icons.Default.Download,
        text = { Text(label) },
        onClick = {
            dismiss()
            vm.download(songs) { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        },
    )
}

