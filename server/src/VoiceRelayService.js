/**
 * VoiceRelayService.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible strictly for low-latency, zero-persistence ephemeral audio routing.
 * Ensures voice packets from Push-to-Talk (PTT) are relayed instantly to room peers
 * with zero disk storage and minimal memory footprint.
 */

class VoiceRelayService {
    constructor(roomManager) {
        this.roomManager = roomManager;
        this.totalPacketsRelayed = 0;
        this.activeSpeakers = new Map(); // Map<roomId, Set<userId>>
    }

    /**
     * Handle incoming ephemeral voice packet.
     * 
     * @param {WebSocket} ws - The sender's WebSocket
     * @param {Object} data - The parsed voice packet
     */
    handleVoicePacket(ws, data) {
        const { room, userId, name, packetId, audio, isEnd } = data;
        if (!room || !userId || (!audio && !isEnd)) {
            return;
        }

        // Track active speaker state
        if (!this.activeSpeakers.has(room)) {
            this.activeSpeakers.set(room, new Set());
        }
        const roomSpeakers = this.activeSpeakers.get(room);

        if (isEnd) {
            roomSpeakers.delete(userId);
        } else {
            roomSpeakers.add(userId);
        }

        // Ephemeral broadcast to all other peers in the room
        this.roomManager.broadcast(room, data, ws);
        this.totalPacketsRelayed++;
    }

    getActiveSpeakers(roomId) {
        if (!this.activeSpeakers.has(roomId)) return [];
        return Array.from(this.activeSpeakers.get(roomId));
    }

    getStats() {
        return {
            totalPacketsRelayed: this.totalPacketsRelayed
        };
    }
}

module.exports = VoiceRelayService;
