/**
 * RoomManager.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible solely for room state, peer presence, and in-memory telemetry caching.
 */
class RoomManager {
    constructor() {
        // Map<roomId, { clients: Set<WebSocket>, peers: Map<userId, PeerState> }>
        this.rooms = new Map();
        // Reverse lookup: Map<WebSocket, { roomId, userId, name }>
        this.clientMetadata = new Map();
    }

    /**
     * Register a client into a room and return the snapshot of existing peers.
     */
    join(roomId, userId, name, ws) {
        if (!this.rooms.has(roomId)) {
            this.rooms.set(roomId, {
                clients: new Set(),
                peers: new Map()
            });
        }

        const room = this.rooms.get(roomId);
        room.clients.add(ws);

        // Store or update peer presence
        const existingState = room.peers.get(userId) || {};
        const peerState = {
            userId: userId,
            name: name || existingState.name || 'Piloto',
            lat: existingState.lat || 0.0,
            lng: existingState.lng || 0.0,
            bearing: existingState.bearing || 0.0,
            speed: existingState.speed || 0,
            vehicleType: existingState.vehicleType || 'Vehículo',
            color: existingState.color || '#00E676',
            lastUpdated: Date.now()
        };
        room.peers.set(userId, peerState);

        // Reverse index
        this.clientMetadata.set(ws, { roomId, userId, name: peerState.name });

        console.log(`[RoomManager] (+) ${peerState.name} (${userId}) joined room [${roomId}]. Total in room: ${room.clients.size}`);

        return {
            peerState,
            snapshot: this.getSnapshot(roomId, userId)
        };
    }

    /**
     * Get a snapshot of all active peers in a room, optionally excluding the requester.
     */
    getSnapshot(roomId, excludeUserId = null) {
        if (!this.rooms.has(roomId)) return [];
        const room = this.rooms.get(roomId);
        const snapshot = [];

        for (const [uid, peer] of room.peers.entries()) {
            if (excludeUserId && uid === excludeUserId) continue;
            // Only include peers with valid coordinates
            if (peer.lat !== 0.0 || peer.lng !== 0.0) {
                snapshot.push(peer);
            }
        }
        return snapshot;
    }

    /**
     * Update a peer's real-time telemetry coordinates.
     */
    updateLocation(roomId, userId, telemetry) {
        if (!this.rooms.has(roomId)) return null;
        const room = this.rooms.get(roomId);
        const peer = room.peers.get(userId);

        if (peer) {
            peer.lat = telemetry.lat;
            peer.lng = telemetry.lng;
            peer.bearing = telemetry.bearing !== undefined ? telemetry.bearing : peer.bearing;
            peer.speed = telemetry.speed !== undefined ? telemetry.speed : peer.speed;
            if (telemetry.name) peer.name = telemetry.name;
            peer.lastUpdated = Date.now();
            return peer;
        }
        return null;
    }

    /**
     * Handle client disconnection and notify remaining peers.
     */
    leave(ws) {
        const meta = this.clientMetadata.get(ws);
        if (!meta) return null;

        const { roomId, userId, name } = meta;
        this.clientMetadata.delete(ws);

        if (this.rooms.has(roomId)) {
            const room = this.rooms.get(roomId);
            room.clients.delete(ws);
            room.peers.delete(userId);

            console.log(`[RoomManager] (-) ${name} (${userId}) left room [${roomId}]. Remaining: ${room.clients.size}`);

            if (room.clients.size === 0) {
                this.rooms.delete(roomId);
                console.log(`[RoomManager] Room [${roomId}] deleted (empty)`);
            }

            return { roomId, userId, name };
        }

        return null;
    }

    /**
     * Broadcast a message to all open clients in a room.
     */
    broadcast(roomId, message, excludeWs = null) {
        if (!this.rooms.has(roomId)) return;
        const room = this.rooms.get(roomId);
        const payload = typeof message === 'string' ? message : JSON.stringify(message);

        for (const client of room.clients) {
            if (client !== excludeWs && client.readyState === 1) { // 1 = WebSocket.OPEN
                client.send(payload);
            }
        }
    }

    getClientMeta(ws) {
        return this.clientMetadata.get(ws);
    }

    getStats() {
        let totalPeers = 0;
        for (const room of this.rooms.values()) {
            totalPeers += room.clients.size;
        }
        return {
            totalRooms: this.rooms.size,
            totalConnected: totalPeers
        };
    }
}

module.exports = RoomManager;
