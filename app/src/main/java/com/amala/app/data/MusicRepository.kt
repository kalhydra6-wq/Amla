package com.amala.app.data

import android.content.Context
import android.provider.MediaStore
import com.amala.app.R
import com.amala.app.model.Song

/** Reads local music metadata only. No audio is copied, uploaded or stored by Amla. */
object MusicRepository {

    fun scan(context: Context): List<Song> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.IS_MUSIC,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 0"
        val songs = mutableListOf<Song>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val albumId = cursor.getLong(albumIdCol)
                    songs.add(
                        Song(
                            id = id,
                            title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                                ?: context.getString(R.string.player_unknown_title),
                            artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                                ?: context.getString(R.string.player_unknown_artist),
                            album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                                ?: context.getString(R.string.player_unknown_album),
                            durationMs = cursor.getLong(durationCol),
                            artworkUri = "content://media/external/audio/albumart/$albumId",
                            mediaUri = "content://media/external/audio/media/$id",
                        ),
                    )
                }
            }
        }
        return songs
    }

    fun albums(songs: List<Song>): List<String> =
        songs.map { it.album }.distinct().sorted()

    fun artists(songs: List<Song>): List<String> =
        songs.map { it.artist }.distinct().sorted()
}
