package com.bandlyrics.app

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.util.UUID

data class Track(val title: String, val artist: String, val duration: Long, val album: String = "") {
    val key: String get() = UUID.nameUUIDFromBytes(listOf(title, artist, duration).joinToString("\u0000").toByteArray()).toString()
}

class Library(context: Context) {
    private val dir = File(context.filesDir, "library-v2").apply { mkdirs() }
    private fun file(key: String) = AtomicFile(File(dir, key + ".json"))
    fun read(track: Track): JSONObject? = synchronized(lock) {
        runCatching { JSONObject(file(track.key).readFully().toString(Charsets.UTF_8)) }.getOrNull()
    }

    fun save(track: Track, words: String, instrumental: Boolean = false) {
        val record = JSONObject().put("title", track.title).put("artist", track.artist)
            .put("duration", track.duration).put("album", track.album).put("text", words).put("instrumental", instrumental)
        synchronized(lock) {
            val target = file(track.key)
            val out = target.startWrite()
            try {
                out.write(record.toString().toByteArray())
                target.finishWrite(out)
            } catch (e: Exception) {
                target.failWrite(out)
                throw e
            }
        }
    }

    fun tracks() = dir.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull {
        runCatching {
            val rec = JSONObject(it.readText())
            Track(rec.getString("title"), rec.getString("artist"), rec.getLong("duration"), rec.optString("album"))
        }.getOrNull()
    }.sortedBy { it.title.lowercase() }

    fun load(track: Track): Lyrics {
        read(track)?.let { return decode(it) }
        val uri = Uri.parse("https://lrclib.net/api/get").buildUpon()
            .appendQueryParameter("track_name", track.title).appendQueryParameter("artist_name", track.artist)
        if (track.duration / 1000 in 1L..3600L) uri.appendQueryParameter("duration", (track.duration / 1000).toString())
        if (track.album.isNotBlank()) uri.appendQueryParameter("album_name", track.album)
        val http = URL(uri.toString()).openConnection() as HttpURLConnection
        try {
            http.connectTimeout = 5000
            http.readTimeout = 6500
            http.setRequestProperty("User-Agent", "BandLyrics/2.0")
            if (http.responseCode == 404) return Lyrics("none")
            val result = JSONObject(http.inputStream.bufferedReader().use { it.readText() })
            val words = listOf("syncedLyrics", "plainLyrics").firstNotNullOfOrNull {
                if (result.isNull(it)) null else result.optString(it).takeIf { value -> Lyrics.parse(value).lines.isNotEmpty() }
            }.orEmpty()
            synchronized(lock) {
                read(track)?.let { return decode(it) }
                if (words.isNotBlank() || result.optBoolean("instrumental")) save(track, words, result.optBoolean("instrumental"))
            }
            return if (result.optBoolean("instrumental")) Lyrics("instrumental") else Lyrics.parse(words)
        } finally { http.disconnect() }
    }
    private fun decode(record: JSONObject) = if (record.optBoolean("instrumental")) Lyrics("instrumental") else Lyrics.parse(record.optString("text"))
    companion object { private val lock = Any() }
}


