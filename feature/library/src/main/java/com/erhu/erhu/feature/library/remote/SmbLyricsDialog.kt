package com.erhu.erhu.feature.library.remote

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erhu.erhu.core.database.repository.RemoteLibraryRepository
import com.erhu.erhu.core.designsystem.component.GlassAlertDialog
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.network.remote.smb.SmbLibrary
import com.erhu.erhu.core.network.remote.smb.SmbLyricsEdit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SmbEditState(val songId: Long = -1, val text: String = "", val revision: String? = null,
    val busy: Boolean = false, val message: String? = null)

@HiltViewModel
class SmbLyricsViewModel @Inject constructor(
    private val smb: SmbLibrary,
    private val sync: DriveLibrarySync,
    private val library: RemoteLibraryRepository,
    @ApplicationContext context: Context,
) : ViewModel() {
    val state = MutableStateFlow(SmbEditState())
    private val drafts = context.getSharedPreferences("smb-lyrics-drafts", Context.MODE_PRIVATE)
    private var job: Job? = null

    fun load(song: Song, ref: RemoteRef) {
        if (state.value.busy && state.value.songId == song.id) return
        job?.cancel()
        val key = ref.streamUri()
        state.value = SmbEditState(song.id, drafts.getString(key, "").orEmpty(), drafts.getString("$key.rev", null), true)
        job = viewModelScope.launch {
            try {
                val local = library.getTracks(listOf(song.id))[song.id]?.lyrics.orEmpty()
                if (!drafts.contains(key)) state.value = state.value.copy(text = local)
                val file = withContext(Dispatchers.IO) { smb.editLyrics(ref) }
                val base = state.value.revision
                if (base != null && base != file.revision && drafts.contains(key)) {
                    state.value = state.value.copy(busy = false, message = "File changed. Copy your draft before reloading the file.", revision = null)
                } else {
                    state.value = SmbEditState(song.id, drafts.getString(key, file.lyrics).orEmpty(), file.revision)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.value = state.value.copy(busy = false, message = e.message ?: "Share unavailable") }
        }
    }

    fun draft(ref: RemoteRef, value: String) {
        val current = state.value
        drafts.edit().putString(ref.streamUri(), value).putString(ref.streamUri() + ".rev", current.revision).apply()
        state.value = current.copy(text = value)
    }

    fun reload(song: Song, ref: RemoteRef) {
        drafts.edit().remove(ref.streamUri()).remove(ref.streamUri() + ".rev").apply()
        load(song, ref)
    }

    fun save(ref: RemoteRef) {
        val current = state.value
        val revision = current.revision ?: return
        if (current.busy) return
        state.value = current.copy(busy = true, message = null)
        job = viewModelScope.launch {
            try {
                val result: SmbLyricsEdit = withContext(Dispatchers.IO) { smb.editLyrics(ref, revision, current.text) }
                drafts.edit().remove(ref.streamUri()).remove(ref.streamUri() + ".rev").apply()
                sync.syncSource(ref.sourceId)
                state.value = current.copy(busy = false, revision = result.revision, message = "Lyrics saved to the MP3")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                state.value = current.copy(busy = false, message = e.message ?: "Could not verify save")
            }
        }
    }
}

@Composable
internal fun SmbLyricsDialog(song: Song, ref: RemoteRef, dismiss: () -> Unit, vm: SmbLyricsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    val mp3 = ref.remoteId.endsWith(".mp3", true)
    LaunchedEffect(song.id) { if (mp3) vm.load(song, ref) }
    GlassAlertDialog(
        onDismissRequest = dismiss,
        title = { Text(song.title) },
        text = {
            Column {
                if (mp3) {
                    OutlinedTextField(state.text, { vm.draft(ref, it) }, Modifier.fillMaxWidth(),
                        enabled = !state.busy && state.songId == song.id, label = { Text("Embedded lyrics") })
                    state.message?.let { Text(it) }
                    if (state.message != null && !state.busy) TextButton(onClick = { vm.reload(song, ref) }) { Text("Discard draft and reload") }
                } else Text("Embedded lyrics editing supports MP3 files.")
            }
        },
        confirmButton = {
            if (mp3) TextButton(enabled = !state.busy && state.songId == song.id && state.revision != null,
                onClick = { vm.save(ref) }) { Text("Save lyrics to file") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Close") } },
    )
}
