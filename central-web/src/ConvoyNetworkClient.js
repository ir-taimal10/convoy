/**
 * ConvoyNetworkClient.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible strictly for managing WebSocket lifecycle, automatic reconnection,
 * protocol message serialization, and dispatching typed convoy events.
 */

export class ConvoyNetworkClient {
    constructor() {
        this.ws = null;
        this.isConnected = false;
        this.serverUrl = null;
        this.room = 'GENERAL';
        this.userId = null;
        this.name = 'Central Web';
        this.reconnectTimer = null;

        // Event Listeners (Event-Driven Architecture)
        this.listeners = {
            open: [],
            close: [],
            room_sync: [],
            places_sync: [],
            place_added: [],
            cash_updated: [],
            location: [],
            voice: [],
            peer_joined: [],
            peer_left: []
        };
    }

    on(event, callback) {
        if (this.listeners[event]) {
            this.listeners[event].push(callback);
        }
    }

    emit(event, data) {
        if (this.listeners[event]) {
            for (const cb of this.listeners[event]) {
                try {
                    cb(data);
                } catch (e) {
                    console.error(`[NetworkClient] Error in listener for ${event}:`, e);
                }
            }
        }
    }

    connect(serverUrl, room = 'GENERAL', userId = null, name = 'Central Web') {
        this.disconnect();

        this.serverUrl = serverUrl || this.getDefaultServerUrl();
        this.room = room;
        this.userId = userId || this.getOrCreateUserId();
        this.name = name;

        console.log(`[NetworkClient] Connecting to ${this.serverUrl} [Room: ${this.room}] as ${this.name} (${this.userId})`);

        try {
            this.ws = new WebSocket(this.serverUrl);

            this.ws.onopen = () => {
                this.isConnected = true;
                console.log(`[NetworkClient] Connected! Sending join packet...`);
                
                // Send join packet with CENTRAL role so accounting updates push live
                this.send({
                    type: 'join',
                    room: this.room,
                    userId: this.userId,
                    name: this.name,
                    role: 'CENTRAL',
                    avatarId: 'triangle'
                });

                this.emit('open', { room: this.room, userId: this.userId, name: this.name });
            };

            this.ws.onmessage = (event) => {
                try {
                    const data = JSON.parse(event.data);
                    if (data.type && this.listeners[data.type]) {
                        this.emit(data.type, data);
                    }
                } catch (e) {
                    console.error('[NetworkClient] Message parsing error:', e);
                }
            };

            this.ws.onclose = () => {
                this.isConnected = false;
                this.emit('close');
                this.scheduleReconnect();
            };

            this.ws.onerror = (err) => {
                console.warn('[NetworkClient] WebSocket error');
                this.ws?.close();
            };
        } catch (e) {
            console.error('[NetworkClient] Connection failed:', e);
            this.scheduleReconnect();
        }
    }

    disconnect() {
        if (this.reconnectTimer) {
            clearTimeout(this.reconnectTimer);
            this.reconnectTimer = null;
        }
        if (this.ws) {
            this.ws.onclose = null;
            this.ws.close();
            this.ws = null;
        }
        this.isConnected = false;
    }

    scheduleReconnect() {
        if (this.reconnectTimer) return;
        this.reconnectTimer = setTimeout(() => {
            this.reconnectTimer = null;
            console.log('[NetworkClient] Attempting auto-reconnect...');
            this.connect(this.serverUrl, this.room, this.userId, this.name);
        }, 4000);
    }

    send(data) {
        if (this.ws && this.ws.readyState === WebSocket.OPEN) {
            this.ws.send(JSON.stringify(data));
            return true;
        }
        return false;
    }

    sendLocation(lat, lng, bearing = 0, speed = 0) {
        return this.send({
            type: 'location',
            room: this.room,
            userId: this.userId,
            name: this.name,
            lat,
            lng,
            bearing,
            speed
        });
    }

    sendVoicePacket(packetId, sampleRate, base64Audio, isEnd = false) {
        return this.send({
            type: 'voice',
            room: this.room,
            userId: this.userId,
            name: this.name,
            packetId,
            sampleRate,
            audio: base64Audio,
            isEnd
        });
    }

    getDefaultServerUrl() {
        const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        if (window.location.port === '5173') {
            return `${protocol}//${window.location.hostname}:8090`;
        }
        return `${protocol}//${window.location.host || '127.0.0.1:8090'}`;
    }

    getOrCreateUserId() {
        let id = localStorage.getItem('convoy_user_id');
        if (!id) {
            id = 'central_' + Math.random().toString(36).substring(2, 8);
            localStorage.setItem('convoy_user_id', id);
        }
        return id;
    }
}
