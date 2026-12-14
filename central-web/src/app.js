/**
 * app.js
 * 
 * SOLID - Dependency Inversion & Single Responsibility:
 * Main Application Orchestrator for the Convoy Progressive Web App (Central & Mobile).
 * Binds Network, Audio, Map, and Geolocation services to the UI components.
 */

import './style.css';
import { ConvoyNetworkClient } from './ConvoyNetworkClient.js';
import { ConvoyAudioEngine } from './ConvoyAudioEngine.js';
import { ConvoyMapEngine } from './ConvoyMapEngine.js';
import { ConvoyGeolocationService } from './ConvoyGeolocationService.js';
import { CentralAccountsPanel } from './CentralAccountsPanel.js';
import { renderVehicleAvatarSvg } from './ConvoySvgIcons.js';
import { SERVER_CONFIG, getApiUrl } from './config.js';

class ConvoyApp {
    constructor() {
        // Core Services
        this.network = new ConvoyNetworkClient();
        this.audio = new ConvoyAudioEngine();
        this.map = new ConvoyMapEngine('tactical-map');
        this.geo = new ConvoyGeolocationService();
        this.accounts = new CentralAccountsPanel((msg) => this.showToast(msg));

        // Local state
        this.peers = new Map();
        this.myCoords = null;
        this.heartbeatTimer = null;
        this.deferredInstallPrompt = null;
        this.apkInfo = null;

        // Settings
        this.userName = localStorage.getItem('convoy_user_name') || 'Central Web';
        this.room = localStorage.getItem('convoy_room') || 'GENERAL';
        this.broadcastGps = localStorage.getItem('convoy_broadcast_gps') !== 'false';
    }

    init() {
        console.log('🚀 Initializing Convoy Central PWA...');

        // 1. Initialize Map
        this.map.init();

        // 2. Setup Geolocation Tracking
        this.geo.startTracking((loc) => {
            this.myCoords = loc;
            this.map.updateMyLocation(loc.lat, loc.lng, loc.bearing, this.userName);

            const hudSpeed = document.getElementById('hud-speed');
            const hudCoords = document.getElementById('hud-coords');
            if (hudSpeed) hudSpeed.textContent = `${loc.speed} km/h`;
            if (hudCoords) hudCoords.textContent = `${loc.lat.toFixed(4)}, ${loc.lng.toFixed(4)}`;

            // Broadcast if enabled and connected
            if (this.broadcastGps && this.network.isConnected) {
                this.network.sendLocation(loc.lat, loc.lng, loc.bearing, loc.speed);
            }
        });

        // 3. Connect to WebSocket Server
        this.bindNetworkEvents();
        this.network.connect(null, this.room, null, this.userName);

        // 4. Bind Audio VU Meter & Browser Autoplay Unlock
        this.audio.onVolumeLevelCallback = (level) => {
            const vuBar = document.getElementById('ptt-vu-bar');
            if (vuBar) {
                vuBar.style.width = `${Math.min(100, Math.round(level * 100))}%`;
            }
        };
        this.bindAudioUnlock();

        // 5. Bind User Interface Controls
        this.bindUiEvents();
        this.bindApkDownloadLinks();
        this.refreshApkAvailability();
        this.accounts.init();

        // 6. Register Service Worker for PWA
        this.registerServiceWorker();

        // 7. Start Heartbeat Timer (every 3 seconds)
        this.startHeartbeatLoop();
    }

    bindNetworkEvents() {
        // Connected
        this.network.on('open', ({ room, name }) => {
            const statusEl = document.getElementById('conn-status');
            if (statusEl) {
                statusEl.className = 'status-dot-badge online';
                statusEl.title = `En línea • Sala ${room}`;
            }

            const roomBadge = document.getElementById('room-badge');
            if (roomBadge) roomBadge.textContent = room;
            this.updateAudioState(false, 'Canal listo • Sala ' + room);
            console.log(`[App] Connected to Convoy Room [${room}] as ${name}`);
        });

        // Disconnected
        this.network.on('close', () => {
            const statusEl = document.getElementById('conn-status');
            if (statusEl) {
                statusEl.className = 'status-dot-badge offline';
                statusEl.title = 'Reconectando...';
            }
            this.updateAudioState(false, 'Desconectado del servidor');
        });

        // Room Sync Snapshot (Received when joining room)
        this.network.on('room_sync', (data) => {
            console.log(`[App] Room Sync received: ${data.peers.length} active peers`);
            this.peers.clear();
            for (const peer of data.peers) {
                this.peers.set(peer.userId, peer);
                this.map.updatePeer(peer);
            }
            this.renderPeersList();
        });

        this.network.on('places_sync', (data) => {
            this.map.renderFavoritePlaces(data.places || []);
        });

        this.network.on('place_added', (data) => {
            if (data.place) this.map.addFavoritePlace(data.place);
        });

        this.network.on('cash_updated', (data) => {
            this.accounts.onLiveCashUpdate(data);
        });

        // Peer Joined
        this.network.on('peer_joined', (data) => {
            console.log(`[App] Peer joined room: ${data.name} (${data.userId})`);
            const peer = {
                userId: data.userId,
                name: data.name,
                plate: data.plate || '',
                avatarId: data.avatarId || 'triangle',
                lat: 0,
                lng: 0,
                bearing: 0,
                speed: 0
            };
            this.peers.set(data.userId, peer);
            this.renderPeersList();
            this.showToast(`🚗 ${data.name} entró al convoy`);
        });

        // Peer Location Telemetry
        this.network.on('location', (data) => {
            let peer = this.peers.get(data.userId);
            if (!peer) {
                peer = { userId: data.userId, name: data.name };
                this.peers.set(data.userId, peer);
            }
            peer.lat = data.lat;
            peer.lng = data.lng;
            peer.bearing = data.bearing;
            peer.speed = data.speed;
            peer.name = data.name;
            if (data.avatarId) peer.avatarId = data.avatarId;
            if (data.plate !== undefined) peer.plate = data.plate;
            peer.lastSeen = Date.now();

            this.map.updatePeer(peer);
            this.renderPeersList();
        });

        this.network.on('places_sync', (data) => {
            this.map.renderFavoritePlaces(data.places || []);
        });

        this.network.on('place_added', (data) => {
            if (data.place) this.map.addFavoritePlace(data.place);
        });

        this.network.on('cash_updated', (data) => {
            this.accounts.onLiveCashUpdate(data);
        });

        // Ephemeral Voice Streaming
        this.network.on('voice', (data) => {
            const { userId, name, audio, isEnd, sampleRate } = data;
            if (userId === this.network.userId) return;
            const peer = this.peers.get(userId);

            if (!isEnd) {
                this.updateAudioState(true, `📻 Recibiendo de: ${name}`);
                this.map.setPeerTalking(userId, true);
                if (peer) peer.isTalking = true;
            } else {
                this.updateAudioState(false, 'Canal libre');
                this.map.setPeerTalking(userId, false);
                if (peer) peer.isTalking = false;
            }

            this.renderPeersList();

            // Feed raw PCM into Web Audio playback engine
            this.audio.playIncomingAudio(audio, isEnd, sampleRate || 16000);
        });

        // Peer Left
        this.network.on('peer_left', (data) => {
            console.log(`[App] Peer left room: ${data.name} (${data.userId})`);
            this.peers.delete(data.userId);
            this.map.removePeer(data.userId);
            this.renderPeersList();
            this.showToast(`👋 ${data.name} salió del convoy`);
        });
    }

    bindUiEvents() {
        const pttBtn = document.getElementById('ptt-button');

        // Pointer / Touch events for Push-to-Talk (Phone & Desktop compatible)
        const startPtt = async (e) => {
            e.preventDefault();
            if (this.audio.isTransmitting) return;

            pttBtn.classList.add('transmitting');
            const pttLbl = document.getElementById('ptt-label');
            if (pttLbl) pttLbl.textContent = 'TRANSMITIENDO...';
            this.updateAudioState(true, 'Transmitiendo voz al convoy');

            try {
                await this.audio.startTransmission((base64Chunk, isEnd) => {
                    this.network.sendVoicePacket(
                        Date.now().toString(),
                        16000,
                        base64Chunk,
                        isEnd
                    );
                });
            } catch (err) {
                pttBtn.classList.remove('transmitting');
                if (pttLbl) pttLbl.textContent = 'MANTÉN PRESIONADO PARA HABLAR';
                if (err.message === 'SECURE_CONTEXT_REQUIRED' || !window.isSecureContext) {
                    this.updateAudioState(false, 'Requiere HTTPS para usar micrófono');
                    this.showToast('🔒 Los navegadores exigen conexión segura HTTPS para activar el micrófono');
                } else {
                    this.updateAudioState(false, 'Permiso de micrófono requerido');
                    this.showToast('⚠️ Activa el permiso de micrófono en tu navegador');
                }
            }
        };

        const stopPtt = (e) => {
            e.preventDefault();
            if (!this.audio.isTransmitting) return;

            this.audio.stopTransmission();
            pttBtn.classList.remove('transmitting');
            const pttLbl = document.getElementById('ptt-label');
            if (pttLbl) pttLbl.textContent = 'MANTÉN PRESIONADO PARA HABLAR';
            this.updateAudioState(false, 'Canal libre');
        };

        pttBtn.addEventListener('mousedown', startPtt);
        window.addEventListener('mouseup', stopPtt);

        pttBtn.addEventListener('touchstart', startPtt, { passive: false });
        window.addEventListener('touchend', stopPtt);
        window.addEventListener('touchcancel', stopPtt);

        // Keyboard Spacebar PTT shortcut for Central Desktop mode
        let spacePressed = false;
        window.addEventListener('keydown', (e) => {
            if (e.code === 'Space' && !spacePressed && e.target.tagName !== 'INPUT') {
                spacePressed = true;
                startPtt(e);
            }
        });
        window.addEventListener('keyup', (e) => {
            if (e.code === 'Space' && spacePressed && e.target.tagName !== 'INPUT') {
                spacePressed = false;
                stopPtt(e);
            }
        });

        // Map Control Buttons
        const btnRecenter = document.getElementById('btn-recenter');
        const updateRecenterButtonIcon = (nextPreset) => {
            if (!btnRecenter || !nextPreset) return;
            const icons = {
                local: `<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2">
                    <circle cx="12" cy="12" r="10"/>
                    <circle cx="12" cy="12" r="3"/>
                    <line x1="12" y1="2" x2="12" y2="4"/>
                    <line x1="12" y1="20" x2="12" y2="22"/>
                    <line x1="2" y1="12" x2="4" y2="12"/>
                    <line x1="20" y1="12" x2="22" y2="12"/>
                </svg>`,
                city: `<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M3 21h18"/>
                    <path d="M5 21V9h4v12"/>
                    <path d="M9 21V4l3-2 3 2v17"/>
                    <path d="M15 21v-8h4v8"/>
                </svg>`,
                country: `<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <circle cx="12" cy="12" r="9"/>
                    <path d="M3.6 9h16.8"/>
                    <path d="M3.6 15h16.8"/>
                    <path d="M12 3a13.5 13.5 0 0 0 0 18"/>
                    <path d="M12 3a13.5 13.5 0 0 1 0 18"/>
                </svg>`
            };
            btnRecenter.innerHTML = icons[nextPreset.key] || icons.city;
            const title = nextPreset.actionLabel || nextPreset.label;
            btnRecenter.title = title;
            btnRecenter.setAttribute('aria-label', title);
        };

        updateRecenterButtonIcon(this.map.getNextZoomPreset());

        btnRecenter?.addEventListener('click', () => {
            const { active, next } = this.map.cycleRecenterOrZoom();
            updateRecenterButtonIcon(next);
            this.showToast(active.label);
        });

        window.addEventListener('follow-mode-changed', () => {
            updateRecenterButtonIcon(this.map.getNextZoomPreset());
        });

        document.getElementById('btn-fit-convoy').addEventListener('click', () => {
            this.map.fitAllVehicles();
        });

        document.getElementById('btn-toggle-layer').addEventListener('click', () => {
            const style = this.map.toggleMapStyle();
            this.showToast(style === 'satellite' ? '🛰️ Vista Satelital Activa' : '🗺️ Mapa Táctico Oscuro Activo');
        });

        // Drawer toggle (Drivers List)
        const drawerToggle = document.getElementById('drawer-toggle');
        const drawer = document.getElementById('convoy-drawer');
        drawerToggle.addEventListener('click', () => {
            drawer.classList.toggle('open');
        });

        // Settings Modal
        const settingsModal = document.getElementById('settings-modal');
        document.getElementById('btn-settings').addEventListener('click', () => {
            document.getElementById('input-name').value = this.userName;
            document.getElementById('input-room').value = this.room;
            document.getElementById('input-gps').checked = this.broadcastGps;
            settingsModal.classList.add('visible');
        });

        document.getElementById('modal-close').addEventListener('click', () => {
            settingsModal.classList.remove('visible');
        });

        document.getElementById('form-settings').addEventListener('submit', (e) => {
            e.preventDefault();
            const newName = document.getElementById('input-name').value.trim() || 'Central Web';
            const newRoom = document.getElementById('input-room').value.trim() || 'GENERAL';
            const newGps = document.getElementById('input-gps').checked;

            this.userName = newName;
            this.room = newRoom;
            this.broadcastGps = newGps;

            localStorage.setItem('convoy_user_name', newName);
            localStorage.setItem('convoy_room', newRoom);
            localStorage.setItem('convoy_broadcast_gps', newGps);

            settingsModal.classList.remove('visible');
            this.showToast('Configuración guardada. Reconectando...');

            this.network.connect(null, this.room, null, this.userName);
        });

        // PWA Install Prompt (Android Chrome & iOS Safari)
        const isStandalone = window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone;
        const installBtn = document.getElementById('btn-pwa-install');
        const isIos = /iphone|ipad|ipod/.test(window.navigator.userAgent.toLowerCase());

        if (!isStandalone && installBtn) {
            window.addEventListener('beforeinstallprompt', (e) => {
                e.preventDefault();
                this.deferredInstallPrompt = e;
                installBtn.style.display = 'flex';
                installBtn.onclick = async () => {
                    this.deferredInstallPrompt.prompt();
                    const { outcome } = await this.deferredInstallPrompt.userChoice;
                    console.log('[PWA] User response to install:', outcome);
                    installBtn.style.display = 'none';
                    this.deferredInstallPrompt = null;
                };
            });

            if (isIos) {
                installBtn.style.display = 'flex';
                installBtn.onclick = () => {
                    this.showToast('📱 En Safari: toca el botón Compartir y elige "Agregar a la pantalla de inicio"');
                };
            }
        }
    }

    async refreshApkAvailability() {
        const links = document.querySelectorAll('[data-apk-download]');
        if (!links.length) return null;

        const defaultDownloadUrl = getApiUrl(SERVER_CONFIG.apkDownloadPath);
        for (const link of links) {
            link.setAttribute('href', defaultDownloadUrl);
        }

        try {
            const res = await fetch(getApiUrl(SERVER_CONFIG.apkInfoPath), { cache: 'no-store' });
            if (!res.ok) return null;
            const contentType = res.headers.get('content-type') || '';
            if (!contentType.includes('application/json')) {
                return { serverOutdated: true };
            }
            const info = await res.json();
            this.apkInfo = info;

            const downloadUrl = getApiUrl(info.downloadUrl || SERVER_CONFIG.apkDownloadPath);
            const sizeMb = info.size ? `${(info.size / (1024 * 1024)).toFixed(1)} MB` : '';
            const titleText = info.available
                ? `Descargar la app Convoy${sizeMb ? ` (${sizeMb})` : ''}`
                : 'Descargar la app Convoy (APK pendiente de compilar)';

            for (const link of links) {
                link.setAttribute('href', downloadUrl);
                link.setAttribute('title', titleText);
                link.setAttribute('aria-label', titleText);
                link.classList.toggle('unavailable', !info.available);
            }
            return info;
        } catch (err) {
            console.warn('[APK] Could not fetch APK metadata:', err);
            return null;
        }
    }

    bindApkDownloadLinks() {
        const links = document.querySelectorAll('[data-apk-download]');
        const fallbackUrl = getApiUrl(SERVER_CONFIG.apkDownloadPath);
        for (const link of links) {
            link.setAttribute('href', fallbackUrl);
            link.addEventListener('click', async (e) => {
                if (this.apkInfo?.available) {
                    return;
                }
                e.preventDefault();
                const latest = await this.refreshApkAvailability();
                if (latest?.available) {
                    window.location.assign(getApiUrl(latest.downloadUrl || SERVER_CONFIG.apkDownloadPath));
                } else if (latest?.serverOutdated) {
                    this.showToast('⚠️ Reinicia el servidor Node (node service-api/server.js) para activar la descarga del APK');
                } else {
                    this.showToast('⚠️ APK no disponible aún. Compila con cd mobile-app && ./gradlew assembleMobileDebug');
                }
            });
        }
    }

    startHeartbeatLoop() {
        this.heartbeatTimer = setInterval(() => {
            if (this.broadcastGps && this.network.isConnected && this.myCoords) {
                this.network.sendLocation(
                    this.myCoords.lat,
                    this.myCoords.lng,
                    this.myCoords.bearing,
                    this.myCoords.speed
                );
            }
        }, 3000);
    }

    bindAudioUnlock() {
        const badge = document.getElementById('audio-state-badge');
        const btnAudio = document.getElementById('btn-audio-toggle');

        const refreshAudioBtn = () => {
            if (!btnAudio) return;
            if (this.audio.isMuted) {
                btnAudio.classList.add('muted');
                btnAudio.classList.remove('needs-unlock');
                btnAudio.title = 'Radio silenciada (clic para activar)';
            } else if (this.audio.isSuspended()) {
                btnAudio.classList.add('needs-unlock');
                btnAudio.classList.remove('muted');
                btnAudio.title = 'Toca para activar audio del navegador';
            } else {
                btnAudio.classList.remove('muted', 'needs-unlock');
                btnAudio.title = 'Audio activo (clic para silenciar)';
            }
        };

        this.audio.onAudioBlockedCallback = () => {
            refreshAudioBtn();
            this.updateAudioState(false, '🔇 Toca aquí para activar el sonido de la radio');
            badge?.classList.add('blocked');
        };

        this.audio.onAudioUnlockedCallback = () => {
            refreshAudioBtn();
            badge?.classList.remove('blocked');
            if (!this.audio.isMuted) {
                this.updateAudioState(false, `Audio activo • Sala ${this.room}`);
            }
        };

        const unlockOnce = async () => {
            const ok = await this.audio.unlock();
            refreshAudioBtn();
            if (ok) {
                window.removeEventListener('pointerdown', unlockOnce);
                window.removeEventListener('keydown', unlockOnce);
            }
        };

        window.addEventListener('pointerdown', unlockOnce, { passive: true });
        window.addEventListener('keydown', unlockOnce, { passive: true });

        badge?.addEventListener('click', () => {
            this.audio.unlock().then(() => {
                if (this.audio.isMuted) this.audio.setMuted(false);
                refreshAudioBtn();
            });
        });

        btnAudio?.addEventListener('click', async () => {
            if (this.audio.isSuspended()) {
                await this.audio.unlock();
                this.audio.setMuted(false);
                this.showToast('🔊 Audio de radio activado');
            } else {
                this.audio.setMuted(!this.audio.isMuted);
                this.showToast(this.audio.isMuted ? '🔇 Radio silenciada en Central' : '🔊 Radio activa en Central');
            }
            refreshAudioBtn();
        });

        refreshAudioBtn();
    }

    updateAudioState(isActive, message) {
        const audioBadge = document.getElementById('audio-state-badge');
        const audioMsg = document.getElementById('audio-state-text');
        if (!audioBadge || !audioMsg) return;

        if (isActive) {
            audioBadge.classList.add('active');
        } else {
            audioBadge.classList.remove('active');
        }
        audioMsg.textContent = message;
    }

    renderPeersList() {
        const container = document.getElementById('peers-list-content');
        const countBadge = document.getElementById('convoy-count');
        const total = this.peers.size;

        countBadge.textContent = String(total);

        if (total === 0) {
            container.innerHTML = `
                <div class="empty-peers">
                    <div class="radar-scan-icon"></div>
                    <p>Sin vehículos en ruta</p>
                </div>
            `;
            return;
        }

        let html = '';
        for (const peer of this.peers.values()) {
            const speed = peer.speed || 0;
            const isTalking = peer.isTalking;
            const dist = this.myCoords && peer.lat && peer.lng ? 
                (this.geo.haversineDistance(this.myCoords.lat, this.myCoords.lng, peer.lat, peer.lng) / 1000).toFixed(1) + ' km' : 
                '-- km';

            html += `
                <div class="peer-card ${isTalking ? 'talking' : ''}">
                    <div class="peer-header">
                        <div class="peer-avatar" style="transform: rotate(${peer.bearing || 0}deg)">
                            ${renderVehicleAvatarSvg(peer.avatarId, 30)}
                        </div>
                        <div class="peer-info">
                            <span class="peer-name">${peer.name}</span>
                            <span class="peer-dist">📍 ${dist}</span>
                        </div>
                        <div class="peer-speed">${speed} <small>km/h</small></div>
                    </div>
                    ${isTalking ? '<div class="talking-wave-bar"><span></span><span></span><span></span></div>' : ''}
                </div>
            `;
        }
        container.innerHTML = html;
    }

    showToast(message) {
        const toast = document.getElementById('app-toast');
        if (!toast) return;
        toast.textContent = message;
        toast.classList.add('visible');
        setTimeout(() => toast.classList.remove('visible'), 3200);
    }

    registerServiceWorker() {
        if ('serviceWorker' in navigator) {
            window.addEventListener('load', () => {
                navigator.serviceWorker.register('/sw.js')
                    .then(reg => console.log('[SW] ServiceWorker registered:', reg.scope))
                    .catch(err => console.warn('[SW] ServiceWorker registration failed:', err));
            });
        }
    }
}

// Start app on DOM ready
document.addEventListener('DOMContentLoaded', () => {
    window.app = new ConvoyApp();
    window.app.init();
});
