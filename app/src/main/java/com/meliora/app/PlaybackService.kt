package com.meliora.app

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

class PlaybackService : MediaSessionService() {
    companion object {
        @Volatile var player: Player? = null
    }

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        Yt.init(this)
        val http = androidx.media3.datasource.DefaultHttpDataSource.Factory().setUserAgent(YT_UA).setAllowCrossProtocolRedirects(true)
        val resolving = androidx.media3.datasource.ResolvingDataSource.Factory(
            androidx.media3.datasource.DefaultDataSource.Factory(this, http),
            object : androidx.media3.datasource.ResolvingDataSource.Resolver {
                override fun resolveDataSpec(dataSpec: androidx.media3.datasource.DataSpec): androidx.media3.datasource.DataSpec =
                    if (dataSpec.uri.scheme == "ytm") dataSpec.withUri(android.net.Uri.parse(Yt.streamUrl(dataSpec.uri.schemeSpecificPart))) else dataSpec
            }
        )
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(resolving))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (SleepTimer.endOfSong &&
                    (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                ) { exo.pause(); SleepTimer.clear() }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) SleepTimer.clear()
            }
        })
        player = exo
        session = MediaSession.Builder(this, exo).setCallback(Cb()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        player = null
        SleepTimer.clear()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }

    private class Cb : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val out = mediaItems.map {
                val uri = it.requestMetadata.mediaUri ?: it.localConfiguration?.uri ?: it.mediaId.toLongOrNull()?.let(::songUri)
                if (uri != null) it.buildUpon().setUri(uri).build() else it
            }.toMutableList()
            return Futures.immediateFuture(out)
        }
    }
}
