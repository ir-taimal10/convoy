/**
 * TelemetryService.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible for peer presence lifecycle and real-time location telemetry propagation.
 * Caches latest known coordinates, provides snapshot synchronization on room join,
 * and broadcasts telemetry updates and disconnects.
 */

class TelemetryService {
    constructor(roomManager) {
        this.roomManager = roomManager;
        this.totalLocationUpdates = 0;
    }

    /**
     * Handle a new peer joining a room.
     * 1. Registers peer in RoomManager.
     * 2. Immediately sends a "room_sync" snapshot to the new peer with existing peers & locations.
     * 3. Broadcasts "peer_joined" to the existing peers in the room.
     */
    handleJoin(ws, data) {
        const roomId = data.room || 'CONVOY-1';
        const userId = data.userId;
        const name = data.name || 'Piloto';

        if (!userId) {
            console.warn('[TelemetryService] Join rejected: missing userId');
            return;
        }

        const { peerState, snapshot } = this.roomManager.join(roomId, userId, name, ws);

        // 1. Send room snapshot to the joining client so existing cars appear immediately
        const syncMessage = JSON.stringify({
            type: 'room_sync',
            room: roomId,
            myUserId: userId,
            peers: snapshot
        });
        if (ws.readyState === 1) { // 1 = OPEN
            ws.send(syncMessage);
        }

        // 2. Announce join to other members of the room
        this.roomManager.broadcast(roomId, {
            type: 'peer_joined',
            room: roomId,
            userId: userId,
            name: peerState.name
        }, ws);

        console.log(`[TelemetryService] Sent snapshot of ${snapshot.length} existing peers to ${name} (${userId})`);
    }

    /**
     * Handle incoming real-time GPS coordinate telemetry.
     * Updates in-memory coordinates and broadcasts to all peers in the room.
     */
    handleLocation(ws, data) {
        const roomId = data.room || 'CONVOY-1';
        const userId = data.userId;

        if (!userId) return;

        const updatedPeer = this.roomManager.updateLocation(roomId, userId, {
            lat: data.lat,
            lng: data.lng,
            bearing: data.bearing,
            speed: data.speed,
            name: data.name
        });

        if (updatedPeer) {
            this.totalLocationUpdates++;
            // Broadcast location update to all other peers in the room
            this.roomManager.broadcast(roomId, {
                type: 'location',
                room: roomId,
                userId: userId,
                name: updatedPeer.name,
                lat: updatedPeer.lat,
                lng: updatedPeer.lng,
                bearing: updatedPeer.bearing,
                speed: updatedPeer.speed
            }, ws);
        }
    }

    /**
     * Handle client disconnection.
     * Removes peer from RoomManager and notifies remaining peers.
     */
    handleDisconnect(ws) {
        const left = this.roomManager.leave(ws);
        if (left) {
            this.roomManager.broadcast(left.roomId, {
                type: 'peer_left',
                room: left.roomId,
                userId: left.userId,
                name: left.name
            });
        }
    }

    getStats() {
        return {
            totalLocationUpdates: this.totalLocationUpdates
        };
    }
}

module.exports = TelemetryService;
