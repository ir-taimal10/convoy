package com.convoy.auto.ptt

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.sin

/**
 * Procedural walkie-talkie / CB Radio sound effects synthesized in real time.
 * Provides authentic auditory cues for car driving safety.
 */
object SoundEffects {

    private const val SAMPLE_RATE = 16000

    /**
     * Plays a high-pitch double beep when PTT transmission begins.
     */
    fun playPttStartChirp() {
        Thread {
            try {
                val durationMs = 60
                val tone = generateTone(1200.0, durationMs, 0.6)
                playPcm(tone)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }

    /**
     * Plays a classic "Roger Beep" when PTT transmission is released.
     */
    fun playRogerBeep() {
        Thread {
            try {
                val durationMs = 80
                val tone1 = generateTone(1000.0, durationMs, 0.5)
                val silence = ByteArray((SAMPLE_RATE * 0.02).toInt() * 2)
                val tone2 = generateTone(1400.0, durationMs, 0.5)

                val combined = ByteArray(tone1.size + silence.size + tone2.size)
                System.arraycopy(tone1, 0, combined, 0, tone1.size)
                System.arraycopy(silence, 0, combined, tone1.size, silence.size)
                System.arraycopy(tone2, 0, combined, tone1.size + silence.size, tone2.size)

                playPcm(combined)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }

    private fun generateTone(freqHz: Double, durationMs: Int, volume: Double): ByteArray {
        val numSamples = (durationMs * SAMPLE_RATE) / 1000
        val fadeSamples = minOf(numSamples / 4, (5 * SAMPLE_RATE) / 1000) // 5ms anti-click envelope
        val buffer = ByteArray(numSamples * 2)
        for (i in 0 until numSamples) {
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > numSamples - fadeSamples -> (numSamples - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val angle = 2.0 * Math.PI * i / (SAMPLE_RATE / freqHz)
            val sample = (sin(angle) * 32767 * volume * env).toInt().toShort()
            buffer[2 * i] = (sample.toInt() and 0x00FF).toByte()
            buffer[2 * i + 1] = ((sample.toInt() and 0xFF00) shr 8).toByte()
        }
        return buffer
    }

    private fun playPcm(data: ByteArray) {
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(data.size)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack.write(data, 0, data.size)
        audioTrack.play()
        Thread.sleep(250)
        audioTrack.stop()
        audioTrack.release()
    }
}
