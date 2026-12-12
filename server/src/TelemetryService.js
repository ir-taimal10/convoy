/**
 * TelemetryService.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible for peer presence lifecycle and real-time location telemetry propagation.
 * Caches latest known coordinates, provides snapshot synchronization on room join,
 * and broadcasts telemetry updates and disconnects.
 */

class TelemetryService {
    constructor(roomManager, placeService = null, accountingService = null) {
        this.roomManager = roomManager;
        this.placeService = placeService;
        this.accountingService = accountingService;
        this.totalLocationUpdates = 0;
    }

    /**
     * Handle a new peer joining a room.
     * 1. Registers peer in RoomManager (including plate, pin, avatarId).
     * 2. Sends "room_sync" snapshot + global "places_sync" to the joining peer.
     * 3. Broadcasts "peer_joined" with updated room count to the room.
     */
    handleJoin(ws, data) {
        const rawRoom = data.room || 'GENERAL';
        const userId = data.userId;
        const name = data.name || 'Piloto';

        if (!userId) {
            console.warn('[TelemetryService] Join rejected: missing userId');
            return;
        }

        const role = (data.role || '').toUpperCase() === 'CENTRAL' ? 'CENTRAL' : 'DRIVER';
        const { roomId, peerState, snapshot, totalInRoom } = this.roomManager.join(rawRoom, userId, name, ws, {
            plate: data.plate || '',
            pin: data.pin || '',
            avatarId: data.avatarId || 'triangle',
            vehicleType: data.vehicleType || 'Tractomula',
            role
        });

        if (this.accountingService && role !== 'CENTRAL') {
            try {
                this.accountingService.upsertDriver({
                    driverId: userId,
                    name: peerState.name,
                    plate: peerState.plate,
                    pin: peerState.pin,
                    avatarId: peerState.avatarId
                });
            } catch (e) {
                console.error('[TelemetryService] Driver upsert error:', e.message);
            }
        }

        // 1. Send room snapshot + global favorite places + cash summary to joining client
        if (ws.readyState === 1) {
            ws.send(JSON.stringify({
                type: 'room_sync',
                room: roomId,
                myUserId: userId,
                totalInRoom,
                peers: snapshot
            }));

            if (this.placeService) {
                ws.send(JSON.stringify({
                    type: 'places_sync',
                    places: this.placeService.listPlaces()
                }));
            }

            if (this.accountingService && role !== 'CENTRAL') {
                const summary = this.accountingService.getDriverSummary(userId);
                ws.send(JSON.stringify({
                    type: 'cash_sync',
                    driverId: userId,
                    summary
                }));
            }
        }

        // 2. Announce join to other members of the room
        this.roomManager.broadcast(roomId, {
            type: 'peer_joined',
            room: roomId,
            userId: userId,
            name: peerState.name,
            plate: peerState.plate,
            avatarId: peerState.avatarId,
            totalInRoom
        }, ws);

        console.log(`[TelemetryService] Sent snapshot of ${snapshot.length} peers (${totalInRoom} in room [${roomId}]) to ${name} (${userId})`);
    }

    /**
     * Handle incoming real-time GPS coordinate telemetry.
     * Updates in-memory coordinates and broadcasts to all peers in the room.
     */
    handleLocation(ws, data) {
        const roomId = (data.room || 'GENERAL').trim() || 'GENERAL';
        const userId = data.userId;

        if (!userId) return;

        const updatedPeer = this.roomManager.updateLocation(roomId, userId, {
            lat: data.lat,
            lng: data.lng,
            bearing: data.bearing,
            speed: data.speed,
            name: data.name,
            avatarId: data.avatarId,
            plate: data.plate
        });

        if (updatedPeer) {
            this.totalLocationUpdates++;
            const meta = this.roomManager.getClientMeta(ws);
            if (this.accountingService && meta?.role !== 'CENTRAL') {
                try {
                    this.accountingService.upsertDriver({
                        driverId: userId,
                        name: updatedPeer.name,
                        plate: updatedPeer.plate,
                        pin: updatedPeer.pin,
                        avatarId: updatedPeer.avatarId
                    });
                } catch (_) {}
            }
            this.roomManager.broadcast(roomId, {
                type: 'location',
                room: roomId,
                userId: userId,
                name: updatedPeer.name,
                plate: updatedPeer.plate,
                avatarId: updatedPeer.avatarId,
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
                name: left.name,
                totalInRoom: left.totalInRoom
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
