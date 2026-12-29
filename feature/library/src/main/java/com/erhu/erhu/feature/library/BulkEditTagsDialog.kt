package com.erhu.erhu.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.erhu.erhu.core.designsystem.component.GlassAlertDialog
import com.erhu.erhu.core.designsystem.component.ScrollMoreContainer
import com.erhu.erhu.core.designsystem.foundation.Spacing
import com.erhu.erhu.core.model.RemoteRef
import com.erhu.erhu.core.model.Song
import com.erhu.erhu.core.common.R as CommonR

/**
 * Snapshot of how a single tag field behaves across a multi-selected batch of songs.
 * [isMixed] is true when selected songs have differing values, triggering the smart override gate.
 */
internal data class BulkTagFieldAnalysis(
    val uniformValue: String?,
    val isMixed: Boolean,
)

/** Computed bulk-edit payload: any null field leaves that tag untouched on every file. */
internal data class BulkTagEdits(
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val bpm: Int? = null,
) {
    val hasChanges: Boolean get() = artist != null || album != null || genre != null || year != null || bpm != null
}

internal fun analyzeBulkField(values: List<String>): BulkTagFieldAnalysis {
    if (values.isEmpty()) return BulkTagFieldAnalysis(uniformValue = null, isMixed = false)
    val distinct = values.map { it.trim() }.distinct()
    return if (distinct.size == 1) {
        BulkTagFieldAnalysis(uniformValue = distinct.first(), isMixed = false)
    } else {
        BulkTagFieldAnalysis(uniformValue = null, isMixed = true)
    }
}

/**
 * Resolves the final value to write for one field:
 * - Gated mixed field without override -> null (untouched)
 * - Blank text (including typed then erased back to blank) -> null (untouched)
 * - Unchanged uniform value -> null (untouched)
 */
internal fun resolveBulkFieldWrite(
    analysis: BulkTagFieldAnalysis,
    overrideEnabled: Boolean,
    input: String,
): String? {
    if (analysis.isMixed && !overrideEnabled) return null
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    if (!analysis.isMixed && trimmed == analysis.uniformValue) return null
    return trimmed
}

/**
 * Bulk ID3 tag editor with smart gating:
 * - Fields whose value is identical across all selected local songs are immediately editable.
 * - Fields with differing values are locked behind an explicit "Override" toggle that shows a red
 *   warning explaining all differing values will be overwritten.
 * - Blank fields (even if typed and erased back to blank) always leave existing tags untouched.
 */
@Composable
@Suppress("LongMethod")
internal fun BulkEditTagsDialog(
    songs: List<Song>,
    onConfirm: (BulkTagEdits) -> Unit,
    onDismiss: () -> Unit,
    canEditSong: (Song) -> Boolean = { !RemoteRef.isStreamUri(it.uri) },
) {
    val editableSongs = remember(songs) { songs.filter(canEditSong) }
    val skippedCount = songs.size - editableSongs.size

    val artistAnalysis = remember(editableSongs) { analyzeBulkField(editableSongs.map { it.artist }) }
    val albumAnalysis = remember(editableSongs) { analyzeBulkField(editableSongs.map { it.album }) }
    val genreAnalysis = remember(editableSongs) { analyzeBulkField(editableSongs.map { it.genre.orEmpty() }) }
    val yearAnalysis = remember(editableSongs) { BulkTagFieldAnalysis(uniformValue = null, isMixed = editableSongs.size > 1) }
    val bpmAnalysis = remember(editableSongs) { analyzeBulkField(editableSongs.map { it.bpm?.takeIf { b -> b > 0 }?.toString().orEmpty() }) }

    var artist by remember(editableSongs) { mutableStateOf(artistAnalysis.uniformValue.orEmpty()) }
    var album by remember(editableSongs) { mutableStateOf(albumAnalysis.uniformValue.orEmpty()) }
    var genre by remember(editableSongs) { mutableStateOf(genreAnalysis.uniformValue.orEmpty()) }
    var year by remember(editableSongs) { mutableStateOf(yearAnalysis.uniformValue.orEmpty()) }
    var bpm by remember(editableSongs) { mutableStateOf(bpmAnalysis.uniformValue.orEmpty()) }

    var overrideArtist by remember(editableSongs) { mutableStateOf(false) }
    var overrideAlbum by remember(editableSongs) { mutableStateOf(false) }
    var overrideGenre by remember(editableSongs) { mutableStateOf(false) }
    var overrideYear by remember(editableSongs) { mutableStateOf(false) }
    var overrideBpm by remember(editableSongs) { mutableStateOf(false) }

    val resolvedEdits =
        BulkTagEdits(
            artist = resolveBulkFieldWrite(artistAnalysis, overrideArtist, artist),
            album = resolveBulkFieldWrite(albumAnalysis, overrideAlbum, album),
            genre = resolveBulkFieldWrite(genreAnalysis, overrideGenre, genre),
            year = resolveBulkFieldWrite(yearAnalysis, overrideYear, year)?.toIntOrNull()?.takeIf { it > 0 },
            bpm = resolveBulkFieldWrite(bpmAnalysis, overrideBpm, bpm)?.toIntOrNull()?.takeIf { it > 0 },
        )

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit tags (${editableSongs.size} songs)") },
        text = {
            ScrollMoreContainer(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        text = "Leave any field blank to keep existing tags untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (skippedCount > 0) {
                        Text(
                            text = "$skippedCount read-only track(s) will be skipped.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    SmartGatedTagField(
                        label = "Artist",
                        pluralNoun = "artists",
                        analysis = artistAnalysis,
                        value = artist,
                        onValueChange = { artist = it },
                        overrideEnabled = overrideArtist,
                        onOverrideChange = {
                            overrideArtist = it
                            if (!it) artist = ""
                        },
                    )
                    SmartGatedTagField(
                        label = "Album",
                        pluralNoun = "albums",
                        analysis = albumAnalysis,
                        value = album,
                        onValueChange = { album = it },
                        overrideEnabled = overrideAlbum,
                        onOverrideChange = {
                            overrideAlbum = it
                            if (!it) album = ""
                        },
                    )
                    SmartGatedTagField(
                        label = "Genre",
                        pluralNoun = "genres",
                        analysis = genreAnalysis,
                        value = genre,
                        onValueChange = { genre = it },
                        overrideEnabled = overrideGenre,
                        onOverrideChange = {
                            overrideGenre = it
                            if (!it) genre = ""
                        },
                    )
                    SmartGatedTagField(
                        label = "Year",
                        pluralNoun = "years",
                        analysis = yearAnalysis,
                        value = year,
                        onValueChange = { year = it.filter(Char::isDigit).take(4) },
                        overrideEnabled = overrideYear,
                        onOverrideChange = {
                            overrideYear = it
                            if (!it) year = ""
                        },
                        numeric = true,
                    )
                    SmartGatedTagField(
                        label = "BPM",
                        pluralNoun = "BPM values",
                        analysis = bpmAnalysis,
                        value = bpm,
                        onValueChange = { bpm = it.filter(Char::isDigit).take(3) },
                        overrideEnabled = overrideBpm,
                        onOverrideChange = {
                            overrideBpm = it
                            if (!it) bpm = ""
                        },
                        numeric = true,
                    )
                    Spacer(modifier = Modifier.height(Spacing.xs))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = editableSongs.isNotEmpty() && resolvedEdits.hasChanges,
                onClick = {
                    onConfirm(resolvedEdits)
                    onDismiss()
                },
            ) {
                Text("Save tags")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CommonR.string.action_cancel))
            }
        },
    )
}

@Composable
private fun SmartGatedTagField(
    label: String,
    pluralNoun: String,
    analysis: BulkTagFieldAnalysis,
    value: String,
    onValueChange: (String) -> Unit,
    overrideEnabled: Boolean,
    onOverrideChange: (Boolean) -> Unit,
    numeric: Boolean = false,
) {
    val editable = !analysis.isMixed || overrideEnabled
    Column(modifier = Modifier.fillMaxWidth()) {
        if (analysis.isMixed) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "$label (mixed)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Override",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (overrideEnabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(checked = overrideEnabled, onCheckedChange = onOverrideChange)
                }
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = editable,
            singleLine = true,
            label = { Text(label) },
            placeholder = {
                Text(
                    if (analysis.isMixed && !overrideEnabled) {
                        "Locked — enable Override to replace"
                    } else {
                        "Leave blank to keep existing"
                    },
                )
            },
            keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            modifier = Modifier.fillMaxWidth(),
        )
        if (analysis.isMixed && overrideEnabled) {
            Text(
                text = "Selected tracks have different $pluralNoun. Going ahead will override all of them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
