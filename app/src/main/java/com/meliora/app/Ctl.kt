package com.meliora.app

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import org.json.JSONArray
import org.json.JSONObject

class Ctl(ctx: Context) : Player.Listener {
    private var c: MediaController? = null
    private val sp = ctx.getSharedPreferences("player", Context.MODE_PRIVATE)
    private var ticks = 0
    var item by mutableStateOf<MediaItem?>(null)
    var queue by mutableStateOf<List<MediaItem>>(emptyList())
    var index by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var pos by mutableLongStateOf(0L)
    var dur by mutableLongStateOf(0L)
    var angle by mutableFloatStateOf(0f)
    var shuffle by mutableStateOf(sp.getBoolean("shuffle", false))
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    var plays by mutableStateOf(loadPlays())
    var autoRandom by mutableStateOf(sp.getBoolean("autoRandom", true))
    var library: List<Song> = emptyList()

    private val f = MediaController.Builder(ctx, SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))).buildAsync()

    init {
        f.addListener({
            val mc = f.get()
            c = mc
            if (mc.mediaItemCount == 0) restore(mc)
            mc.addListener(this)
            refreshQueue()
            sync()
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun loadPlays(): Map<Long, Int> = runCatching {
        val o = JSONObject(sp.getString("plays", "{}") ?: "{}")
        o.keys().asSequence().associate { it.toLong() to o.getInt(it) }
    }.getOrDefault(emptyMap())

    private fun restore(p: Player) {
        runCatching {
            val arr = JSONArray(sp.getString("queue", "[]"))
            if (arr.length() == 0) return
            val items = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Song(o.getLong("id"), o.getString("title"), o.getString("artist"), o.getString("album"), o.getLong("dur"), o.getLong("aid")).item()
            }
            val idx = sp.getInt("index", 0).coerceIn(0, items.size - 1)
            p.repeatMode = sp.getInt("repeat", Player.REPEAT_MODE_OFF)
            p.setMediaItems(items, idx, sp.getLong("pos", 0L))
            p.prepare()
        }
    }

    private fun refreshQueue() {
        val p = c ?: return
        queue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
    }

    private fun saveQueue() {
        val arr = JSONArray()
        queue.forEach { m ->
            val md = m.mediaMetadata
            val ex = md.extras
            arr.put(
                JSONObject().put("id", m.mediaId.toLongOrNull() ?: 0L).put("title", md.title?.toString() ?: "")
                    .put("artist", md.artist?.toString() ?: "").put("album", md.albumTitle?.toString() ?: "")
                    .put("dur", ex?.getLong("dur") ?: 0L).put("aid", ex?.getLong("aid") ?: 0L)
            )
        }
        sp.edit().putString("queue", arr.toString()).apply()
    }

    fun saveState() {
        val p = c ?: return
        if (p.mediaItemCount == 0) return
        sp.edit().putInt("index", p.currentMediaItemIndex).putLong("pos", p.currentPosition).putInt("repeat", p.repeatMode).apply()
    }

    private fun sync() {
        val p = c ?: return
        item = p.currentMediaItem
        index = p.currentMediaItemIndex
        playing = p.isPlaying
        dur = p.duration.coerceAtLeast(0)
        pos = p.currentPosition
        repeat = p.repeatMode
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.toLongOrNull() ?: return
        val m = plays.toMutableMap()
        m[id] = (m[id] ?: 0) + 1
        plays = m
        sp.edit().putString("plays", JSONObject(m.mapKeys { it.key.toString() }).toString()).apply()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED)) { refreshQueue(); saveQueue() }
        ensureNext()
        sync()
        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_REPEAT_MODE_CHANGED
            )
        ) saveState()
    }

    fun tick() {
        c?.let { pos = it.currentPosition; dur = it.duration.coerceAtLeast(0) }
        if (++ticks % 20 == 0) saveState()
    }

    private fun applyShuffle(on: Boolean) { shuffle = on; sp.edit().putBoolean("shuffle", on).apply() }

    fun play(list: List<Song>, index: Int, shuf: Boolean? = null) {
        if (list.isEmpty()) return
        val on = shuf ?: shuffle
        applyShuffle(on)
        val i = index.coerceIn(0, list.size - 1)
        val ordered = if (on) listOf(list[i]) + list.filterIndexed { k, _ -> k != i }.shuffled() else list
        val start = if (on) 0 else i
        c?.run { setMediaItems(ordered.map { it.item() }, start, 0L); prepare(); play() }
    }

    fun playNext(songs: List<Song>) {
        val p = c ?: return
        if (songs.isEmpty()) return
        if (p.mediaItemCount == 0) { play(songs, 0, false); return }
        p.addMediaItems(p.currentMediaItemIndex + 1, songs.map { it.item() })
    }

    fun addToQueue(songs: List<Song>) {
        val p = c ?: return
        if (songs.isEmpty()) return
        if (p.mediaItemCount == 0) { play(songs, 0, false); return }
        p.addMediaItems(songs.map { it.item() })
    }

    fun jump(i: Int) { c?.run { seekToDefaultPosition(i); prepare(); play() } }
    fun removeAt(i: Int) { c?.removeMediaItem(i) }
    fun moveInQueue(i: Int, d: Int) { c?.let { val j = i + d; if (i in 0 until it.mediaItemCount && j in 0 until it.mediaItemCount) it.moveMediaItem(i, j) } }
    fun clearUpcoming() { c?.let { val cur = it.currentMediaItemIndex; if (it.mediaItemCount > cur + 1) it.removeMediaItems(cur + 1, it.mediaItemCount) } }

    fun toggle() { c?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { c?.seekToNext() }
    fun prev() { c?.let { if (it.currentPosition > 3000) it.seekTo(0) else it.seekToPrevious() } }
    fun seek(ms: Long) { c?.seekTo(ms); pos = ms; saveState() }

    fun toggleShuffle() {
        val on = !shuffle
        applyShuffle(on)
        if (on) {
            c?.let { p ->
                val cur = p.currentMediaItemIndex
                val n = p.mediaItemCount
                if (n - cur > 2) {
                    val up = (cur + 1 until n).map { p.getMediaItemAt(it) }.shuffled()
                    p.replaceMediaItems(cur + 1, n, up)
                }
            }
        }
    }

    fun cycleRepeat() {
        c?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    /** When repeat is off and the queue is on its last song, keep the music going with a random song from the library. */
    private fun ensureNext() {
        val p = c ?: return
        if (!autoRandom || p.repeatMode != Player.REPEAT_MODE_OFF || p.mediaItemCount == 0 || library.isEmpty()) return
        if (p.playbackState == Player.STATE_ENDED) {
            if (p.currentMediaItemIndex >= p.mediaItemCount - 1) addRandom(p)
            if (p.currentMediaItemIndex < p.mediaItemCount - 1) { p.seekToNext(); p.play() }
            return
        }
        if (p.currentMediaItemIndex >= p.mediaItemCount - 1) addRandom(p)
    }

    private fun addRandom(p: Player) {
        val cur = p.currentMediaItem?.mediaId
        val recent = (maxOf(0, p.mediaItemCount - 25) until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }.toSet()
        val pool = library.filter { it.id.toString() !in recent }.ifEmpty { library.filter { it.id.toString() != cur } }
        val pick = pool.randomOrNull() ?: library.randomOrNull() ?: return
        if (p.currentMediaItemIndex > 60) p.removeMediaItems(0, p.currentMediaItemIndex - 10)
        p.addMediaItem(pick.item())
    }

    fun changeAutoRandom(on: Boolean) {
        autoRandom = on
        sp.edit().putBoolean("autoRandom", on).apply()
        if (on) ensureNext()
    }

    /** Stops playback and removes the current song and queue, so the mini player and notification go away. */
    fun closeSong() {
        SleepTimer.clear()
        c?.run { pause(); stop(); clearMediaItems() }
        item = null; queue = emptyList(); playing = false; pos = 0L; dur = 0L
        sp.edit().putString("queue", "[]").putInt("index", 0).putLong("pos", 0L).apply()
    }

    fun release() { MediaController.releaseFuture(f) }
}
