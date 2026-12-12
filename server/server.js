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
const WebService = require('./src/WebService');

const PORT = process.env.PORT || 8090;
const PUBLIC_DIR = path.join(__dirname, 'public');
const DATA_DIR = path.join(__dirname, 'data');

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
const voiceRelayService = new VoiceRelayService(roomManager);
const telemetryService = new TelemetryService(roomManager, placeService);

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
    getParticipantsPaginated: (roomId, page, limit) => roomManager.getParticipantsPaginated(roomId, page, limit)
});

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
