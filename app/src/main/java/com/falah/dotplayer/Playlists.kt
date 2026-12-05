package com.falah.dotplayer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

class Playlist(val id: Long, name: String, ids: List<Long>) {
    var name by mutableStateOf(name)
    val songs = mutableStateListOf<Long>().also { it.addAll(ids) }
}

class Playlists(ctx: Context) {
    val list = mutableStateListOf<Playlist>()
    private val sp = ctx.getSharedPreferences("playlists", Context.MODE_PRIVATE)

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
        val p = Playlist(System.currentTimeMillis(), name, listOfNotNull(first))
        list.add(p); save(); return p
    }
    fun delete(p: Playlist) { list.remove(p); save() }
    fun rename(p: Playlist, n: String) { p.name = n; save() }
    fun moveList(i: Int, d: Int) {
        val j = i + d
        if (i in list.indices && j in list.indices) { val t = list[i]; list[i] = list[j]; list[j] = t; save() }
    }
    fun toggle(p: Playlist, id: Long) { if (!p.songs.remove(id)) p.songs.add(id); save() }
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
