package com.island.phone.service

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import java.io.File

// 试听和收到消息时播放铃声。都放到主线程里做，避免多个声音叠在一起
object RingtonePlayer {
    private const val MAX_MS = 10_000L
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var systemTone: Ringtone? = null
    private val stopTask = Runnable { release() }

    fun preview(context: Context, file: File) = play(context, file, forNotification = false)

    fun notifyTone(context: Context, file: File) = play(context, file, forNotification = true)

    fun previewSystemDefault(context: Context) {
        val app = context.applicationContext
        handler.post {
            release()
            val tone = runCatching {
                RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            }.getOrNull() ?: return@post
            systemTone = tone
            runCatching { tone.play() }
            handler.postDelayed(stopTask, MAX_MS)
        }
    }

    fun stop() {
        handler.post { release() }
    }

    private fun play(context: Context, file: File, forNotification: Boolean) {
        val app = context.applicationContext
        handler.post {
            release()
            if (!file.exists()) return@post
            if (forNotification && isMuted(app)) return@post
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(
                            if (forNotification) AudioAttributes.USAGE_NOTIFICATION else AudioAttributes.USAGE_MEDIA,
                        )
                        .setContentType(
                            if (forNotification) {
                                AudioAttributes.CONTENT_TYPE_SONIFICATION
                            } else {
                                AudioAttributes.CONTENT_TYPE_MUSIC
                            },
                        )
                        .build(),
                )
                mp.setDataSource(file.path)
                mp.setOnPreparedListener { prepared ->
                    if (player === prepared) {
                        prepared.start()
                        handler.postDelayed(stopTask, MAX_MS)
                    }
                }
                mp.setOnCompletionListener { done ->
                    if (player === done) release()
                }
                mp.setOnErrorListener { failed, _, _ ->
                    if (player === failed) release() else runCatching { failed.release() }
                    true
                }
                player = mp
                mp.prepareAsync()
            } catch (e: Exception) {
                if (player === mp) player = null
                runCatching { mp.release() }
            }
        }
    }

    private fun release() {
        handler.removeCallbacks(stopTask)
        player?.let { mp ->
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        player = null
        systemTone?.let { runCatching { it.stop() } }
        systemTone = null
    }

    // 手机静音、震动或开了勿扰时，收到消息不出声
    private fun isMuted(context: Context): Boolean {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
        val manager = context.getSystemService(NotificationManager::class.java)
        val filter = manager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }
}
