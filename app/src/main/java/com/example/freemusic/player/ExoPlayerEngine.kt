package com.example.freemusic.player

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class ExoPlayerEngine(context: Context) : PlayerEngine {
    private val player = ExoPlayer.Builder(context).build()

    init {
        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    val uri = player.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                    Log.i("FreeMusicPlayback", "isPlaying=$isPlaying uri=$uri")
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    Log.e("FreeMusicPlayback", "error=${error.errorCodeName} message=${error.message}")
                }
            }
        )
    }

    override fun setQueue(uris: List<String>, startIndex: Int, startPositionMs: Long) {
        player.setMediaItems(uris.map { MediaItem.fromUri(it) }, startIndex, startPositionMs)
    }

    override fun prepare() {
        player.prepare()
    }

    override fun play() {
        player.play()
    }

    override fun pause() {
        player.pause()
    }

    override fun release() {
        player.release()
    }
}
