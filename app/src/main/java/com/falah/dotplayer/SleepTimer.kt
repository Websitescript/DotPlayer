package com.falah.dotplayer

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object SleepTimer {
    var until by mutableLongStateOf(0L)      // elapsedRealtime when playback stops, 0 = off
    var endOfSong by mutableStateOf(false)
    private val h = Handler(Looper.getMainLooper())
    private val fire = Runnable { PlaybackService.player?.pause(); clear() }

    val active: Boolean get() = until > 0L || endOfSong

    fun set(minutes: Int) {
        clear()
        until = SystemClock.elapsedRealtime() + minutes * 60_000L
        h.postDelayed(fire, minutes * 60_000L)
    }
    fun setEnd() { clear(); endOfSong = true }
    fun clear() { h.removeCallbacks(fire); until = 0L; endOfSong = false }
}
