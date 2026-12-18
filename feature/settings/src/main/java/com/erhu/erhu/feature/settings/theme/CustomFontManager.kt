package com.erhu.erhu.feature.settings.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class FontSlot(
    val fileNamePrefix: String,
) {
    PRIMARY("primary"),
    SECONDARY("secondary"),
}

data class FontEntry(
    val displayName: String,
    val uri: Uri,
    val extension: String,
)

private val SUPPORTED_FONT_EXTENSIONS = setOf("ttf", "otf")

private val DOCUMENT_PROJECTION =
    arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
    )

/**
 * Recursively scans **down** the selected SAF tree (subfolders only, never up)
 * for `.ttf` and `.otf` font files.
 */
suspend fun scanFontsFolder(
    context: Context,
    treeUri: Uri,
): List<FontEntry> =
    withContext(Dispatchers.IO) {
        val rootDocId =
            runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return@withContext emptyList()
        val resolver = context.contentResolver
        val results = mutableListOf<FontEntry>()
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(rootDocId)

        while (queue.isNotEmpty()) {
            val parentDocId = queue.removeFirst()
            if (!visited.add(parentDocId)) continue

            val childrenUri =
                runCatching {
                    DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                }.getOrNull() ?: continue

            runCatching {
                resolver.query(childrenUri, DOCUMENT_PROJECTION, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                    while (cursor.moveToNext()) {
                        val docId = if (idCol >= 0) cursor.getString(idCol) else null
                        val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                        if (docId.isNullOrBlank()) continue

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (docId !in visited) {
                                queue.add(docId)
                            }
                        } else if (!name.isNullOrBlank()) {
                            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (ext in SUPPORTED_FONT_EXTENSIONS) {
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                val displayName = name.substringBeforeLast('.')
                                results.add(FontEntry(displayName = displayName, uri = docUri, extension = ext))
                            }
                        }
                    }
                }
            }
        }

        results.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
    }

/**
 * Loads a [FontFamily] directly from a SAF document URI for previewing without
 * copying the file into app internal storage.
 */
suspend fun loadPreviewFontFamily(
    context: Context,
    uri: Uri,
): FontFamily? =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val typeface = Typeface.Builder(pfd.fileDescriptor).build()
                typeface?.let { FontFamily(it) }
            }
        }.getOrNull()
    }

/**
 * Copies the applied font into app internal storage (`filesDir/fonts/`) with a
 * unique timestamped filename so `StateFlow`, Compose `remember`, and Android's
 * native `Typeface` cache always see a new path when switching fonts.
 * Older files for the same [slot] are deleted so only the active font is kept.
 */
suspend fun copyFontToAppStorage(
    context: Context,
    uri: Uri,
    slot: FontSlot,
    extension: String,
): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
            val safeExt = extension.lowercase(Locale.ROOT).takeIf { it in SUPPORTED_FONT_EXTENSIONS } ?: "ttf"
            val destFile = File(fontsDir, "${slot.fileNamePrefix}_${System.currentTimeMillis()}.$safeExt")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            // Remove previous copied files for this slot only after the new copy succeeds.
            deleteSlotFiles(fontsDir, slot, exclude = destFile)
            destFile.absolutePath
        }.getOrNull()
    }

/** Deletes any copied font file stored for the given [slot]. */
suspend fun clearAppliedFont(
    context: Context,
    slot: FontSlot,
) {
    withContext(Dispatchers.IO) {
        val fontsDir = File(context.filesDir, "fonts")
        if (!fontsDir.exists()) return@withContext
        deleteSlotFiles(fontsDir, slot, exclude = null)
    }
}

private fun deleteSlotFiles(
    fontsDir: File,
    slot: FontSlot,
    exclude: File?,
) {
    val prefix = slot.fileNamePrefix
    fontsDir.listFiles()?.forEach { file ->
        val matchesSlot =
            file.name.startsWith("${prefix}_") ||
                file.name.startsWith("$prefix.")
        if (matchesSlot && file.absolutePath != exclude?.absolutePath) {
            file.delete()
        }
    }
}

/** Human-readable folder path label from an OpenDocumentTree URI. */
fun formatFontsFolderDisplayName(
    context: Context,
    treeUri: Uri,
): String =
    runCatching {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val afterColon = docId.substringAfter(':', docId)
        val cleaned = afterColon.trimStart('/').ifBlank { docId }
        cleaned
    }.getOrDefault(treeUri.lastPathSegment ?: treeUri.toString())
