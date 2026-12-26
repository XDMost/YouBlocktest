package com.most.youblock

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/**
 * Проигрыватель игровых звуков на ExoPlayer (тот же движок, что и в предпросмотре звуков),
 * работающий на главном потоке Android без ограничений и асинхронных сбоев libGDX SoundPool.
 */
class SoundEffectPlayer(
    private val context: Context,
    private val onError: (String?) -> Unit = {}
) {
    private class Entry(val path: String, val player: ExoPlayer)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val active = ArrayList<Entry>()
    private val lastStartMs = HashMap<String, Long>()
    private val audioAttrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    fun play(filePath: String, volume: Float) {
        val clampedVol = volume.coerceIn(0f, 1f)
        runOnMain {
            val file = File(filePath)
            if (!file.exists() || file.length() <= 0L) {
                val msg = "Файл не найден: ${file.name}"
                Log.e(TAG, msg)
                onError(msg)
                return@runOnMain
            }

            val now = SystemClock.elapsedRealtime()
            val prevMs = lastStartMs[filePath] ?: 0L
            if (now - prevMs < DUPLICATE_THROTTLE_MS && active.any { it.path == filePath }) {
                return@runOnMain
            }
            lastStartMs[filePath] = now

            while (active.size >= MAX_CONCURRENT) {
                val oldest = active.removeAt(0)
                releaseSafe(oldest.player)
            }

            try {
                val player = ExoPlayer.Builder(context.applicationContext)
                    .setAudioAttributes(audioAttrs, false)
                    .build()
                val entry = Entry(filePath, player)
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            onError(null)
                        } else if (playbackState == Player.STATE_ENDED) {
                            removeAndRelease(entry)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val msg = "Ошибка звука (${file.name}): ${error.errorCodeName}"
                        Log.e(TAG, msg, error)
                        onError(msg)
                        removeAndRelease(entry)
                    }
                })
                player.volume = clampedVol
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                active.add(entry)
                player.prepare()
                player.playWhenReady = true
                player.play()
            } catch (e: Exception) {
                val msg = "Ошибка запуска (${file.name}): ${e.message ?: e.javaClass.simpleName}"
                Log.e(TAG, msg, e)
                onError(msg)
            }
        }
    }

    fun setVolume(volume: Float) {
        val clampedVol = volume.coerceIn(0f, 1f)
        runOnMain {
            for (entry in active) {
                try {
                    entry.player.volume = clampedVol
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopAll() {
        runOnMain {
            val copy = active.toList()
            active.clear()
            lastStartMs.clear()
            for (entry in copy) {
                releaseSafe(entry.player)
            }
        }
    }

    fun dispose() {
        stopAll()
        onError(null)
    }

    private fun removeAndRelease(entry: Entry) {
        if (!active.remove(entry)) return
        releaseSafe(entry.player)
    }

    private fun releaseSafe(player: ExoPlayer) {
        try {
            player.stop()
        } catch (_: Exception) {
        }
        try {
            player.release()
        } catch (_: Exception) {
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val TAG = "YouBlockAudio"
        private const val MAX_CONCURRENT = 8
        private const val DUPLICATE_THROTTLE_MS = 100L
    }
}
