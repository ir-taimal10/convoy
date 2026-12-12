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
    join(roomId, userId, name, ws, profile = {}) {
        const normalizedRoom = (roomId || 'GENERAL').trim() || 'GENERAL';
        if (!this.rooms.has(normalizedRoom)) {
            this.rooms.set(normalizedRoom, {
                clients: new Set(),
                peers: new Map()
            });
        }

        const room = this.rooms.get(normalizedRoom);
        room.clients.add(ws);

        // Store or update peer presence
        const existingState = room.peers.get(userId) || {};
        const peerState = {
            userId: userId,
            name: name || existingState.name || 'Piloto',
            plate: profile.plate !== undefined ? profile.plate : (existingState.plate || ''),
            pin: profile.pin !== undefined ? profile.pin : (existingState.pin || ''),
            avatarId: profile.avatarId || existingState.avatarId || 'triangle',
            lat: existingState.lat || 0.0,
            lng: existingState.lng || 0.0,
            bearing: existingState.bearing || 0.0,
            speed: existingState.speed || 0,
            vehicleType: profile.vehicleType || existingState.vehicleType || 'Tractomula',
            color: existingState.color || '#00D664',
            lastUpdated: Date.now()
        };
        room.peers.set(userId, peerState);

        // Reverse index
        const role = (profile.role || '').toUpperCase() === 'CENTRAL' ? 'CENTRAL' : 'DRIVER';
        this.clientMetadata.set(ws, { roomId: normalizedRoom, userId, name: peerState.name, role });

        console.log(`[RoomManager] (+) ${peerState.name} (${userId}) joined room [${normalizedRoom}]. Total in room: ${room.clients.size}`);

        return {
            roomId: normalizedRoom,
            peerState,
            snapshot: this.getSnapshot(normalizedRoom, userId),
            totalInRoom: room.peers.size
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
            if (peer.lat !== 0.0 || peer.lng !== 0.0) {
                snapshot.push(peer);
            }
        }
        return snapshot;
    }

    /**
     * Get paginated participants list for a room (includes all joined users, even without GPS fix yet).
     */
    getParticipantsPaginated(roomId, page = 1, limit = 15) {
        const normalizedRoom = (roomId || 'GENERAL').trim() || 'GENERAL';
        const safePage = Math.max(1, parseInt(page, 10) || 1);
        const safeLimit = Math.min(50, Math.max(1, parseInt(limit, 10) || 15));

        if (!this.rooms.has(normalizedRoom)) {
            return {
                room: normalizedRoom,
                page: safePage,
                limit: safeLimit,
                total: 0,
                totalPages: 1,
                participants: []
            };
        }

        const room = this.rooms.get(normalizedRoom);
        const all = Array.from(room.peers.values()).sort((a, b) => a.name.localeCompare(b.name));
        const total = all.length;
        const totalPages = Math.max(1, Math.ceil(total / safeLimit));
        const clampedPage = Math.min(safePage, totalPages);
        const start = (clampedPage - 1) * safeLimit;
        const participants = all.slice(start, start + safeLimit);

        return {
            room: normalizedRoom,
            page: clampedPage,
            limit: safeLimit,
            total,
            totalPages,
            participants
        };
    }

    /**
     * Update a peer's real-time telemetry coordinates and profile attributes.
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
            if (telemetry.avatarId) peer.avatarId = telemetry.avatarId;
            if (telemetry.plate !== undefined) peer.plate = telemetry.plate;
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

            return { roomId, userId, name, totalInRoom: room.peers.size };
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
            if (client !== excludeWs && client.readyState === 1) {
                client.send(payload);
            }
        }
    }

    /**
     * Broadcast a global event (e.g. favorite places) to all connected clients across every room.
     */
    broadcastAll(message, excludeWs = null) {
        const payload = typeof message === 'string' ? message : JSON.stringify(message);
        for (const room of this.rooms.values()) {
            for (const client of room.clients) {
                if (client !== excludeWs && client.readyState === 1) {
                    client.send(payload);
                }
            }
        }
    }

    getClientMeta(ws) {
        return this.clientMetadata.get(ws);
    }

    /**
     * Send an accounting/cash update only to the owning driver and any connected Central monitors.
     */
    sendToDriverAndCentral(driverId, message) {
        const payload = typeof message === 'string' ? message : JSON.stringify(message);
        for (const [client, meta] of this.clientMetadata.entries()) {
            if (client.readyState !== 1) continue;
            if (meta.userId === driverId || meta.role === 'CENTRAL') {
                client.send(payload);
            }
        }
    }

    /**
     * Return a map of currently connected driver IDs -> roomId/lastUpdated.
     */
    getOnlinePeersById() {
        const online = new Map();
        for (const [roomId, room] of this.rooms.entries()) {
            for (const [uid, peer] of room.peers.entries()) {
                online.set(uid, { roomId, ...peer });
            }
        }
        return online;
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
