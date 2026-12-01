package com.convoy.auto.ptt

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.convoy.auto.network.ConvoyRealtimeHub
import java.util.UUID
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
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val isRecording = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private val mainHandler = Handler(Looper.getMainLooper())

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
                        requestCarAudioFocus()
                        SoundEffects.playPttStartChirp()
                        onPeerVoiceActiveListener?.invoke(peer.name, true)
                    } else {
                        SoundEffects.playRogerBeep()
                        onPeerVoiceActiveListener?.invoke(peer.name, false)
                        abandonCarAudioFocus()
                    }
                }
            }

            override fun onIncomingAudioPacket(packet: PttAudioPacket) {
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

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                CHANNEL_CONFIG_IN,
                AUDIO_FORMAT,
                minBufferSize * 2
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

            isRecording.set(true)
            hub.isMyMicActive = true
            audioRecord?.startRecording()
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                "TX_START",
                "AudioRecord started. Rate=$SAMPLE_RATE, bufferSize=${minBufferSize * 2}"
            )

            onPttStateChangeListener?.invoke(true, "Transmitiendo a convoy...")

            recordThread = Thread {
                val buffer = ByteArray(minBufferSize)
                var packetCount = 0
                while (isRecording.get()) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        packetCount++
                        val chunk = ByteArray(read)
                        System.arraycopy(buffer, 0, chunk, 0, read)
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
                                "Sent chunk #$packetCount ($read bytes)"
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

        // Send Roger Beep to indicate mic released
        SoundEffects.playRogerBeep()
        abandonCarAudioFocus()

        onPttStateChangeListener?.invoke(false, "Canal libre")
    }

    fun isTransmitting(): Boolean = isRecording.get()

    /**
     * Plays incoming ephemeral audio chunks immediately via AudioTrack and drops them.
     */
    private fun playEphemeralAudioPacket(packet: PttAudioPacket) {
        Thread {
            try {
                val audioTrack = AudioTrack.Builder()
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
                    .setBufferSizeInBytes(packet.audioData.size)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(packet.audioData, 0, packet.audioData.size)
                audioTrack.play()
                // Let play finish, then discard from memory
                Thread.sleep(150)
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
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
