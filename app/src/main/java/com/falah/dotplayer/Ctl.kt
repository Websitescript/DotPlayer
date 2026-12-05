package com.falah.dotplayer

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

class Ctl(ctx: Context) : Player.Listener {
    private var c: MediaController? = null
    var item by mutableStateOf<MediaItem?>(null)
    var playing by mutableStateOf(false)
    var pos by mutableLongStateOf(0L)
    var dur by mutableLongStateOf(0L)
    var angle by mutableFloatStateOf(0f)
    var shuffle by mutableStateOf(false)
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)

    private val f = MediaController.Builder(ctx, SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))).buildAsync()

    init {
        f.addListener({
            val mc = f.get()
            c = mc
            mc.addListener(this)
            sync()
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun sync() {
        val p = c ?: return
        item = p.currentMediaItem
        playing = p.isPlaying
        dur = p.duration.coerceAtLeast(0)
        pos = p.currentPosition
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
    }

    override fun onEvents(player: Player, events: Player.Events) = sync()

    fun tick() { c?.let { pos = it.currentPosition; dur = it.duration.coerceAtLeast(0) } }

    fun play(list: List<Song>, index: Int, shuf: Boolean? = null) {
        c?.run {
            if (shuf != null) shuffleModeEnabled = shuf
            setMediaItems(list.map { it.item() }, index, 0L); prepare(); play()
        }
    }
    fun toggle() { c?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { c?.seekToNext() }
    fun prev() { c?.let { if (it.currentPosition > 3000) it.seekTo(0) else it.seekToPrevious() } }
    fun seek(ms: Long) { c?.seekTo(ms); pos = ms }
    fun toggleShuffle() { c?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        c?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    fun release() { MediaController.releaseFuture(f) }
}
