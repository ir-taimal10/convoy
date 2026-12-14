package com.convoy.auto.ptt

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.convoy.auto.network.ConvoyRealtimeHub
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class PttAudioManager(
    private val context: Context,
    private val hub: ConvoyRealtimeHub
) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG_IN = AudioFormat.CHANNEL_IN_MONO
        const val CHANNEL_CONFIG_OUT = AudioFormat.CHANNEL_OUT_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val TX_FRAME_BYTES = 2048 // 1024 samples = 64ms @ 16kHz 16-bit mono
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val isRecording = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var automaticGainControl: AutomaticGainControl? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val playbackQueue = LinkedBlockingQueue<PttAudioPacket>()
    private val isPlaybackWorkerRunning = AtomicBoolean(false)
    @Volatile
    private var playbackThread: Thread? = null

    private var audioFocusRequest: AudioFocusRequest? = null

    // Callbacks
    var onPttStateChangeListener: ((isRecording: Boolean, statusMessage: String) -> Unit)? = null
    var onPeerVoiceActiveListener: ((peerName: String, isActive: Boolean) -> Unit)? = null

    init {
        hub.addListener(object : ConvoyRealtimeHub.HubListener {
            override fun onPeersUpdated(peers: List<com.convoy.auto.network.ConvoyPeer>) {}

            override fun onPeerTransmissionStateChanged(
                peer: com.convoy.auto.network.ConvoyPeer,
                isTalking: Boolean
            ) {
                mainHandler.post {
                    if (isTalking) {
                        if (!hub.isAudioMuted) {
                            requestCarAudioFocus()
                            SoundEffects.playPttStartChirp()
                        }
                        onPeerVoiceActiveListener?.invoke(peer.name, true)
                    } else {
                        if (!hub.isAudioMuted) {
                            SoundEffects.playRogerBeep()
                        }
                        onPeerVoiceActiveListener?.invoke(peer.name, false)
                        abandonCarAudioFocus()
                    }
                }
            }

            override fun onIncomingAudioPacket(packet: PttAudioPacket) {
                if (hub.isAudioMuted) return
                playEphemeralAudioPacket(packet)
            }

            override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {}
        })
    }

    /**
     * Start Push-to-Talk voice transmission.
     */
    @Synchronized
    fun startPttTransmission(): Boolean {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
            "TX_REQUEST",
            "startPttTransmission requested"
        )
        if (isRecording.get()) {
            com.convoy.auto.diagnostic.ConvoyLogger.w(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "ALREADY_RECORDING",
                "Mic already active, ignoring start request"
            )
            return true
        }

        requestCarAudioFocus()
        SoundEffects.playPttStartChirp()

        val minBufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            CHANNEL_CONFIG_IN,
            AUDIO_FORMAT
        )
        val recordBufferSize = maxOf(minBufferSize * 4, TX_FRAME_BYTES * 4)

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                CHANNEL_CONFIG_IN,
                AUDIO_FORMAT,
                recordBufferSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                com.convoy.auto.diagnostic.ConvoyLogger.e(
                    com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                    "RECORD_INIT_FAIL",
                    "AudioRecord state != STATE_INITIALIZED (state=${audioRecord?.state})"
                )
                abandonCarAudioFocus()
                return false
            }

            attachVoiceEffects(audioRecord!!.audioSessionId)

            isRecording.set(true)
            hub.isMyMicActive = true
            audioRecord?.startRecording()
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "TX_START",
                "AudioRecord started. Rate=$SAMPLE_RATE, bufferSize=$recordBufferSize"
            )

            onPttStateChangeListener?.invoke(true, "Transmitiendo a convoy...")

            recordThread = Thread {
                // Brief settle so the local start chirp does not leak into the first captured chunk
                try {
                    Thread.sleep(90)
                } catch (_: InterruptedException) {}

                val buffer = ByteArray(TX_FRAME_BYTES)
                var packetCount = 0
                while (isRecording.get()) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    val alignedRead = read - (read % 2)
                    if (alignedRead > 0) {
                        packetCount++
                        val chunk = ByteArray(alignedRead)
                        System.arraycopy(buffer, 0, chunk, 0, alignedRead)
                        val packet = PttAudioPacket(
                            packetId = UUID.randomUUID().toString(),
                            senderId = hub.myUserId,
                            senderName = hub.myUserName,
                            timestamp = System.currentTimeMillis(),
                            sampleRate = SAMPLE_RATE,
                            audioData = chunk
                        )
                        hub.broadcastAudioPacket(packet)
                        if (packetCount % 20 == 1) {
                            com.convoy.auto.diagnostic.ConvoyLogger.d(
                                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                                "TX_CHUNK",
                                "Sent chunk #$packetCount ($alignedRead bytes)"
                            )
                        }
                    }
                }
                com.convoy.auto.diagnostic.ConvoyLogger.i(
                    com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                    "TX_LOOP_END",
                    "Recording loop completed. Total chunks sent: $packetCount"
                )
            }.apply {
                name = "PttAudioRecordThread"
                start()
            }

            return true
        } catch (e: SecurityException) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "PERM_ERROR",
                "RECORD_AUDIO permission missing or denied", e
            )
            abandonCarAudioFocus()
            return false
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "RECORD_EXCEPTION",
                "Unexpected error during AudioRecord startup", e
            )
            abandonCarAudioFocus()
            return false
        }
    }

    /**
     * Stop Push-to-Talk voice transmission.
     */
    @Synchronized
    fun stopPttTransmission() {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
            "TX_STOP_REQ",
            "stopPttTransmission requested"
        )
        if (!isRecording.get()) return

        isRecording.set(false)
        hub.isMyMicActive = false

        try {
            releaseVoiceEffects()
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
            recordThread = null
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "TX_RELEASED",
                "AudioRecord stopped and hardware released"
            )
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "STOP_ERR",
                "Error releasing AudioRecord", e
            )
        }

        // Notify peers that voice transmission ended so they can play Roger Beep & clear state
        hub.broadcastAudioPacket(
            PttAudioPacket(
                packetId = UUID.randomUUID().toString(),
                senderId = hub.myUserId,
                senderName = hub.myUserName,
                timestamp = System.currentTimeMillis(),
                sampleRate = SAMPLE_RATE,
                audioData = ByteArray(0),
                isEndOfTransmission = true
            )
        )

        // Send Roger Beep to indicate mic released
        SoundEffects.playRogerBeep()
        abandonCarAudioFocus()

        onPttStateChangeListener?.invoke(false, "Canal libre")
    }

    fun isTransmitting(): Boolean = isRecording.get()

    /**
     * Stops active PTT transmission/playback and releases audio resources immediately.
     */
    fun stopAll() {
        if (isRecording.get()) {
            stopPttTransmission()
        }
        playbackQueue.clear()
        playbackThread?.interrupt()
        playbackThread = null
        mainHandler.removeCallbacksAndMessages(null)
        abandonCarAudioFocus()
    }

    private fun attachVoiceEffects(sessionId: Int) {
        try {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
            if (AutomaticGainControl.isAvailable()) {
                // Disable AGC so road/engine noise isn't amplified during speech pauses
                automaticGainControl = AutomaticGainControl.create(sessionId)?.apply { enabled = false }
            }
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "AUDIO_FX",
                "Effects attached: NS=${noiseSuppressor?.enabled}, AEC=${echoCanceler?.enabled}, AGC=${automaticGainControl?.enabled}"
            )
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.w(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "AUDIO_FX_ERR",
                "Could not attach hardware audio effects: ${e.message}"
            )
        }
    }

    private fun releaseVoiceEffects() {
        try { noiseSuppressor?.release() } catch (_: Exception) {}
        try { echoCanceler?.release() } catch (_: Exception) {}
        try { automaticGainControl?.release() } catch (_: Exception) {}
        noiseSuppressor = null
        echoCanceler = null
        automaticGainControl = null
    }

    /**
     * Enqueues incoming ephemeral audio chunks into a single sequential MODE_STREAM AudioTrack
     * to prevent thread overlap, jitter gaps, and static clicks.
     */
    private fun playEphemeralAudioPacket(packet: PttAudioPacket) {
        playbackQueue.offer(packet)
        ensurePlaybackWorkerRunning()
    }

    private fun ensurePlaybackWorkerRunning() {
        if (!isPlaybackWorkerRunning.compareAndSet(false, true)) return

        Thread {
            var track: AudioTrack? = null
            var currentSampleRate = 0

            fun releaseTrack() {
                try {
                    track?.pause()
                    track?.flush()
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {}
                track = null
                currentSampleRate = 0
            }

            try {
                while (true) {
                    val packet = playbackQueue.poll(500, TimeUnit.MILLISECONDS)
                    if (packet == null) {
                        releaseTrack()
                        if (playbackQueue.isEmpty()) break
                        continue
                    }

                    if (packet.audioData.isNotEmpty()) {
                        if (track == null || currentSampleRate != packet.sampleRate) {
                            releaseTrack()
                            val minOut = AudioTrack.getMinBufferSize(
                                packet.sampleRate,
                                CHANNEL_CONFIG_OUT,
                                AUDIO_FORMAT
                            )
                            val bufferSize = maxOf(minOut * 4, 16384)
                            track = AudioTrack.Builder()
                                .setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build()
                                )
                                .setAudioFormat(
                                    AudioFormat.Builder()
                                        .setEncoding(AUDIO_FORMAT)
                                        .setSampleRate(packet.sampleRate)
                                        .setChannelMask(CHANNEL_CONFIG_OUT)
                                        .build()
                                )
                                .setBufferSizeInBytes(bufferSize)
                                .setTransferMode(AudioTrack.MODE_STREAM)
                                .build()
                            track?.play()
                            currentSampleRate = packet.sampleRate
                        }

                        track?.write(packet.audioData, 0, packet.audioData.size)
                    }

                    if (packet.isEndOfTransmission) {
                        // Drain queued audio briefly before releasing track
                        try { Thread.sleep(120) } catch (_: InterruptedException) {}
                        releaseTrack()
                    }
                }
            } catch (_: InterruptedException) {
                releaseTrack()
            } catch (e: Exception) {
                e.printStackTrace()
                releaseTrack()
            } finally {
                playbackThread = null
                isPlaybackWorkerRunning.set(false)
                if (playbackQueue.isNotEmpty()) {
                    ensurePlaybackWorkerRunning()
                }
            }
        }.apply {
            name = "PttAudioPlaybackThread"
            isDaemon = true
            playbackThread = this
            start()
        }
    }

    private fun requestCarAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { /* handle ducking */ }
                .build()

            audioFocusRequest?.let { audioManager.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_NOTIFICATION,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonCarAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }
}
