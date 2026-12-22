package com.example.hardware

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

class AlarmAudioPlayer(private val context: Context) {
    @Volatile
    private var playing = false
    private var workerThread: Thread? = null

    fun startSiren() {
        if (playing) return
        playing = true
        workerThread = thread(start = true, isDaemon = true, name = "AuraAlarmSiren") {
            val sampleRate = 22050
            val bufferSamples = sampleRate / 2
            val pcm = ShortArray(bufferSamples)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            track?.play()
            var cycle = 0
            while (playing) {
                val freq = if (cycle % 2 == 0) 980.0 else 1380.0
                for (i in pcm.indices) {
                    val angle = 2.0 * PI * i * freq / sampleRate
                    pcm[i] = (sin(angle) * Short.MAX_VALUE * 0.85).toInt().toShort()
                }
                track?.write(pcm, 0, pcm.size)
                triggerVibrationPulse()
                cycle++
            }
            runCatching {
                track?.stop()
                track?.release()
            }
        }
    }

    fun stopSiren() {
        playing = false
        workerThread = null
    }

    private fun triggerVibrationPulse() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(320, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(320)
            }
        }
    }
}
