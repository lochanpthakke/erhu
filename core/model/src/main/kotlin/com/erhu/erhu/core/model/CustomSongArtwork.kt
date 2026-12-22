package com.erhu.erhu.core.model

data class CustomSongArtwork(
    val songId: Long,
    val filePath: String,
    val mimeType: String,
    val isAnimated: Boolean,
    val updatedAtEpochMs: Long,
)
