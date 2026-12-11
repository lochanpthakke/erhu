package com.erhu.erhu.core.common.storage

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/** A completed download belongs to a stable remote track, independent of MediaStore's local id. */
object SmbDownloadedFiles {
    data class Copy(val uri: String, val mediaUri: String?, val path: String?)

    private fun store(context: Context) = context.getSharedPreferences("smb-downloaded-files", Context.MODE_PRIVATE)

    fun record(context: Context, remoteUri: String, copy: Copy) {
        val json = JSONObject().put("uri", copy.uri).put("media", copy.mediaUri).put("path", copy.path)
        check(store(context).edit().putString(remoteUri, json.toString()).commit()) { "Could not record downloaded file" }
    }

    fun entries(context: Context): Map<String, Copy> =
        store(context).all.mapNotNull { (key, value) ->
            val json = runCatching { JSONObject(value as String) }.getOrNull() ?: return@mapNotNull null
            key to Copy(json.getString("uri"), json.optString("media").takeIf { it.isNotBlank() },
                json.optString("path").takeIf { it.isNotBlank() })
        }.toMap()

    fun available(context: Context, remoteUri: String): Uri? {
        val json = store(context).getString(remoteUri, null) ?: return null
        val entry = runCatching { JSONObject(json) }.getOrNull() ?: return null
        return listOf(entry.optString("media"), entry.optString("uri"))
            .filter { it.isNotBlank() }.distinct().firstNotNullOfOrNull { value ->
                val uri = Uri.parse(value)
                val readable = runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize != 0L } == true
                }.getOrDefault(false)
                uri.takeIf { readable }
            }
    }
}

