package com.meliora.app

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject

data class Song(
    val id: Long, val title: String, val artist: String, val album: String,
    val durationMs: Long, val albumId: Long, val genre: String = "", val added: Long = 0L
) {
    val uri: Uri get() = songUri(id)
    fun item(): MediaItem {
        val yt = id < 0
        if (yt) Yt.keep(id)
        val t = if (yt) Yt.track(id) else null
        val play = if (yt) Uri.parse("ytm:" + (t?.vid ?: "")) else uri
        val art = if (yt) (t?.thumb?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
        else ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(play)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(play).build())
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
                    .setArtworkUri(art)
                    .setExtras(Bundle().apply { putLong("dur", durationMs); putLong("aid", albumId) }).build()
            ).build()
    }
}

/** Local songs live in MediaStore; YouTube Music tracks have negative ids and a "ytthumb" art uri. */
fun songUri(id: Long): Uri =
    if (id < 0) Uri.parse("ytthumb:$id") else ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

fun loadSongs(ctx: Context): List<Song> {
    val out = ArrayList<Song>()
    val proj = mutableListOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.DATE_ADDED
    )
    val hasGenre = Build.VERSION.SDK_INT >= 30
    if (hasGenre) proj.add("genre")
    val sel = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 30000"
    ctx.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj.toTypedArray(), sel, null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
    )?.use { c ->
        while (c.moveToNext()) {
            val artist = c.getString(2)?.takeIf { it != "<unknown>" } ?: "Unknown artist"
            val genre = if (hasGenre) c.getString(7)?.trim().orEmpty() else ""
            out.add(Song(c.getLong(0), c.getString(1) ?: "Untitled", artist, c.getString(3) ?: "Unknown album", c.getLong(4), c.getLong(5), genre, c.getLong(6)))
        }
    }
    return out
}

class Playlist(val id: Long, name: String, ids: List<Long>) {
    var name by mutableStateOf(name)
    val songs = mutableStateListOf<Long>().also { it.addAll(ids) }
}

class Playlists(ctx: Context, store: String = "playlists") {
    val list = mutableStateListOf<Playlist>()
    private val sp = ctx.getSharedPreferences(store, Context.MODE_PRIVATE)

    init {
        runCatching {
            val arr = JSONArray(sp.getString("data", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val s = o.getJSONArray("songs")
                list.add(Playlist(o.getLong("id"), o.getString("name"), (0 until s.length()).map { s.getLong(it) }))
            }
        }
    }

    private fun save() {
        val arr = JSONArray()
        list.forEach { p -> arr.put(JSONObject().put("id", p.id).put("name", p.name).put("songs", JSONArray(p.songs.toList()))) }
        sp.edit().putString("data", arr.toString()).apply()
    }

    fun create(name: String, first: Long? = null): Playlist {
        first?.let { Yt.keep(it) }
        val p = Playlist(System.currentTimeMillis(), name, listOfNotNull(first))
        list.add(p); save(); return p
    }
    fun createWith(name: String, ids: List<Long>): Playlist {
        val p = Playlist(System.currentTimeMillis(), name, ids)
        list.add(p); save(); return p
    }
    fun addMissing(p: Playlist, ids: List<Long>): Int {
        val add = ids.filter { it !in p.songs }
        p.songs.addAll(add); if (add.isNotEmpty()) save(); return add.size
    }
    fun delete(p: Playlist) { list.remove(p); Yt.setSource(p.id, null); save() }
    fun rename(p: Playlist, n: String) { p.name = n; save() }
    fun moveList(i: Int, d: Int) {
        val j = i + d
        if (i in list.indices && j in list.indices) { val t = list[i]; list[i] = list[j]; list[j] = t; save() }
    }
    fun toggle(p: Playlist, id: Long) { Yt.keep(id); if (!p.songs.remove(id)) p.songs.add(id); save() }
    fun removeSong(p: Playlist, id: Long) { p.songs.remove(id); save() }
    fun moveSong(p: Playlist, id: Long, d: Int) {
        val i = p.songs.indexOf(id); val j = i + d
        if (i >= 0 && j in p.songs.indices) { p.songs[i] = p.songs[j]; p.songs[j] = id; save() }
    }
    fun prune(valid: Set<Long>) {
        var changed = false
        list.forEach { p -> if (p.songs.removeAll { it !in valid }) changed = true }
        if (changed) save()
    }
}

class Favs(ctx: Context) {
    val ids = mutableStateListOf<Long>()
    private val sp = ctx.getSharedPreferences("favs", Context.MODE_PRIVATE)
    init {
        runCatching {
            val a = JSONArray(sp.getString("ids", "[]"))
            for (i in 0 until a.length()) ids.add(a.getLong(i))
        }
    }
    fun has(id: Long): Boolean = id in ids
    fun toggle(id: Long) {
        Yt.keep(id)
        if (!ids.remove(id)) ids.add(0, id)
        sp.edit().putString("ids", JSONArray(ids.toList()).toString()).apply()
    }
}

class AppSettings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var npStyle by mutableStateOf(sp.getString("np", "image") ?: "image")
    var iconFollows by mutableStateOf(sp.getBoolean("iconFollows", true))
    var ytMode by mutableStateOf(sp.getBoolean("ytMode", false))

    init { ThemeState.accent = Color(sp.getInt("accent", DEFAULT_ACCENT)); ThemeState.yt = ytMode }

    fun chooseYt(on: Boolean) { ytMode = on; ThemeState.yt = on; sp.edit().putBoolean("ytMode", on).apply() }

    fun chooseStyle(s: String) { npStyle = s; sp.edit().putString("np", s).apply() }
    fun chooseAccent(c: Color) { ThemeState.accent = c; sp.edit().putInt("accent", c.toArgb()).apply() }
    fun chooseIconFollow(on: Boolean) { iconFollows = on; sp.edit().putBoolean("iconFollows", on).apply() }
}
