/**
 * Convoy Auto - Real-Time Multi-User WebSocket Relay Server
 * 
 * SOLID Architecture:
 * - RoomManager: In-memory presence, room membership, and telemetry cache.
 * - VoiceRelayService: Low-latency, zero-persistence ephemeral voice streaming.
 * - TelemetryService: Presence lifecycle, room snapshots, and location propagation.
 */

const { WebSocketServer } = require('ws');
const http = require('http');
const path = require('path');
const RoomManager = require('./src/RoomManager');
const VoiceRelayService = require('./src/VoiceRelayService');
const TelemetryService = require('./src/TelemetryService');
const PlaceService = require('./src/PlaceService');
const AccountingService = require('./src/AccountingService');
const ReceiptStorage = require('./src/ReceiptStorage');
const WebService = require('./src/WebService');

const PORT = process.env.PORT || 8090;
const PUBLIC_DIR = path.join(__dirname, 'public');
const DATA_DIR = path.join(__dirname, 'data');
const ASSETS_DIR = path.join(__dirname, 'assets');

// Format all console logs with local timestamp
const originalLog = console.log;
const originalErr = console.error;
const originalWarn = console.warn;
const getTimestamp = () => new Date().toISOString().replace('T', ' ').substring(0, 23);

console.log = (...args) => originalLog(`[${getTimestamp()}]`, ...args);
console.error = (...args) => originalErr(`[${getTimestamp()}]`, ...args);
console.warn = (...args) => originalWarn(`[${getTimestamp()}]`, ...args);

// Initialize Core Services (Dependency Injection - SOLID)
const roomManager = new RoomManager();
const placeService = new PlaceService(DATA_DIR);
const receiptStorage = new ReceiptStorage(DATA_DIR);
const accountingService = new AccountingService(DATA_DIR);
const voiceRelayService = new VoiceRelayService(roomManager);
const telemetryService = new TelemetryService(roomManager, placeService, accountingService);

function notifyCashUpdate(driverId, extra = {}) {
    if (!driverId) return;
    const summary = accountingService.getDriverSummary(driverId);
    roomManager.sendToDriverAndCentral(driverId, {
        type: 'cash_updated',
        driverId,
        summary,
        ...extra
    });
}

// Web Service for Progressive Web App (PWA) and Diagnostics
const webService = new WebService(PUBLIC_DIR, {
    getStats: () => ({
        ...roomManager.getStats(),
        ...voiceRelayService.getStats(),
        ...telemetryService.getStats(),
        ...placeService.getStats(),
        connectedSockets: wss.clients.size
    }),
    listPlaces: () => placeService.listPlaces(),
    addPlace: (payload) => {
        const place = placeService.addPlace(payload);
        roomManager.broadcastAll({ type: 'place_added', place });
        return place;
    },
    getParticipantsPaginated: (roomId, page, limit) => roomManager.getParticipantsPaginated(roomId, page, limit),

    // Phase 2 Accounting & Receipt APIs
    saveReceipt: (payload) => {
        const saved = receiptStorage.saveBase64Image(payload.base64Data, payload.mimeType);
        return {
            receiptFilename: saved.filename,
            receiptUrl: `/api/receipts/${saved.filename}`,
            size: saved.size
        };
    },
    resolveReceipt: (filename) => receiptStorage.resolveReceipt(filename),
    getDriverSummary: (driverId) => accountingService.getDriverSummary(driverId),
    getTrips: (filters) => accountingService.getTrips(filters),
    scheduleTrip: (payload) => {
        const trip = accountingService.scheduleTrip(payload);
        notifyCashUpdate(trip.driverId, { trip });
        return { trip, summary: accountingService.getDriverSummary(trip.driverId) };
    },
    activateTrip: (tripId) => {
        const trip = accountingService.activateTrip(tripId);
        notifyCashUpdate(trip.driverId, { trip });
        return { trip, summary: accountingService.getDriverSummary(trip.driverId) };
    },
    closeTrip: (tripId, body) => {
        const result = accountingService.closeTrip(tripId, body);
        notifyCashUpdate(result.trip.driverId, { trip: result.trip });
        return result;
    },
    getMovementsPaginated: (filters) => accountingService.getMovementsPaginated(filters),
    recordMovement: (payload) => {
        let receiptFilename = payload.receiptFilename || '';
        if (!receiptFilename && payload.receiptBase64) {
            const saved = receiptStorage.saveBase64Image(payload.receiptBase64, payload.receiptMimeType);
            receiptFilename = saved.filename;
        }
        const result = accountingService.recordMovement({ ...payload, receiptFilename });
        if (!result.deduplicated) {
            notifyCashUpdate(result.movement.driverId, { movement: result.movement });
        }
        return result;
    },
    getFleetAccounts: () => {
        const accounts = accountingService.getFleetAccounts();
        const onlinePeers = roomManager.getOnlinePeersById();
        return accounts.map((acc) => {
            const peer = onlinePeers.get(acc.driverId);
            return {
                ...acc,
                online: Boolean(peer),
                room: peer ? peer.roomId : '',
                lat: peer ? peer.lat : 0,
                lng: peer ? peer.lng : 0,
                speed: peer ? peer.speed : 0
            };
        });
    },
    getDriverAnalytics: (filters) => accountingService.getDriverAnalytics(filters),
    exportGoogleSheets: (filters) => accountingService.exportGoogleSheets(filters)
}, { assetsDir: ASSETS_DIR });

// HTTP Server
const server = http.createServer((req, res) => {
    webService.handleRequest(req, res);
});

// WebSocket Server
const wss = new WebSocketServer({ server });

wss.on('connection', (ws) => {
    ws.on('message', (raw) => {
        try {
            const data = JSON.parse(raw.toString());

            switch (data.type) {
                case 'join':
                    telemetryService.handleJoin(ws, data);
                    break;

                case 'location':
                    telemetryService.handleLocation(ws, data);
                    break;

                case 'voice':
                    voiceRelayService.handleVoicePacket(ws, data);
                    break;

                case 'add_place': {
                    const place = placeService.addPlace(data);
                    roomManager.broadcastAll({ type: 'place_added', place });
                    break;
                }

                case 'ping':
                    ws.send(JSON.stringify({ type: 'pong', timestamp: Date.now() }));
                    break;

                default:
                    console.warn(`[Server] Unknown message type: ${data.type}`);
            }
        } catch (e) {
            console.error('[Server] Error handling message:', e.message);
        }
    });

    ws.on('close', () => {
        telemetryService.handleDisconnect(ws);
    });

    ws.on('error', (err) => {
        console.error('[Server] WebSocket error:', err.message);
    });
});

server.listen(PORT, '0.0.0.0', () => {
    console.log(`=======================================================`);
    console.log(`🚀 Convoy Auto WebSocket Relay Server started`);
    console.log(`📡 Listening on: http://0.0.0.0:${PORT}`);
    console.log(`📻 Ephemeral Voice Relay: ACTIVE (In-Memory, Zero-Disk)`);
    console.log(`📍 Presence & Telemetry: ACTIVE (In-Memory Caching)`);
    console.log(`=======================================================`);
});
