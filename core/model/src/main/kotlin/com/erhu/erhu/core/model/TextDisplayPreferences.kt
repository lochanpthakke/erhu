package com.erhu.erhu.core.model

data class TextDisplayPreferences(
    val songTitles: Boolean = true,
    val albumTitles: Boolean = true,
    val artists: Boolean = true,
)

enum class MetadataTextField { SONG_TITLE, ALBUM_TITLE, ARTIST }
