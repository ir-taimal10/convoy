package com.convoy.auto.ptt

/**
 * Ephemeral voice message packet.
 * Data is played once and immediately discarded from memory (true ephemeral PTT).
 */
data class PttAudioPacket(
    val packetId: String,
    val senderId: String,
    val senderName: String,
    val timestamp: Long,
    val sampleRate: Int = 16000,
    val audioData: ByteArray,
    val isEndOfTransmission: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as PttAudioPacket
        return packetId == other.packetId
    }

    override fun hashCode(): Int {
        return packetId.hashCode()
    }
}
