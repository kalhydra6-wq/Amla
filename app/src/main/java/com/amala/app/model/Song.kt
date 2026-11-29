package com.amala.app.model

/** A local audio file discovered through MediaStore. Metadata only — audio stays on the device. */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String? = null,
    val mediaUri: String = "content://media/external/audio/media/$id",
)
