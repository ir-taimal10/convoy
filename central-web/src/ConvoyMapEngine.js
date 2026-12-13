/**
 * ConvoyMapEngine.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible strictly for map visualization:
 * 1. Initializing and managing the Leaflet dark tactical automotive map.
 * 2. Rendering the central vehicle/user pin with heading orientation.
 * 3. Rendering and interpolating convoy peers with custom vehicle chevrons, speed, and talking waves.
 * 4. Handling map controls (auto-centering, follow mode, zoom).
 */

import { getVehicleAvatarColor, renderPlaceBalloonSvg, renderVehicleAvatarSvg } from './ConvoySvgIcons.js';

export const MAP_ZOOM_PRESETS = [
    { key: 'local', zoom: 17, label: 'Zoom local', actionLabel: 'Centrar en zona local' },
    { key: 'city', zoom: 13, label: 'Zoom ciudad (20 km)', actionLabel: 'Ver ciudad completa' },
    { key: 'country', zoom: 7.5, label: 'Zoom país', actionLabel: 'Ver mapa del país' }
];

export class ConvoyMapEngine {
    constructor(containerId) {
        this.containerId = containerId;
        this.map = null;
        this.myMarker = null;
        this.peerMarkers = new Map(); // Map<userId, { marker, el, peerData }>
        this.placeMarkers = new Map(); // Map<placeId, marker>
        this.rangeRings = [];
        this.isFollowMode = true;
        this.zoomPresetIndex = 2; // Central Web starts in country-wide view
        this.currentCenter = [3.3655, -76.5206]; // Default to current region
        this.peerColors = ['#00D664', '#FECA14', '#33CCFF', '#9D4EDD', '#F08000'];
    }

    init() {
        if (typeof L === 'undefined') {
            console.error('[MapEngine] Leaflet library not loaded');
            return;
        }

        this.map = L.map(this.containerId, {
            center: this.currentCenter,
            zoom: MAP_ZOOM_PRESETS[this.zoomPresetIndex].zoom,
            minZoom: 4,
            maxZoom: 19,
            zoomSnap: 0.25,
            zoomControl: false,
            attributionControl: false
        });

        // 1. Tactical OpenStreetMap Dark Edition (Zero API Key, High Resolution)
        this.osmDarkLayer = L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            subdomains: ['a', 'b', 'c'],
            className: 'tactical-osm-tiles',
            attribution: '© OpenStreetMap contributors'
        }).addTo(this.map);

        // 2. High-Res Satellite Layer (Zero API Key)
        this.satelliteLayer = L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', {
            maxZoom: 19,
            attribution: '© Esri World Imagery'
        });

        this.currentLayerType = 'dark';
        this.edgeLayerEl = document.getElementById('edge-radar-layer');

        // Add custom range rings (500m, 1km)
        this.updateRangeRings(this.currentCenter[0], this.currentCenter[1]);

        // Disable follow mode if user drags map manually
        this.map.on('dragstart', () => {
            this.isFollowMode = false;
            window.dispatchEvent(new CustomEvent('follow-mode-changed', { detail: false }));
        });

        this.map.on('move zoomend resize', () => {
            this.renderEdgeIndicators();
        });
    }

    getActiveZoomPreset() {
        return MAP_ZOOM_PRESETS[this.zoomPresetIndex] || MAP_ZOOM_PRESETS[0];
    }

    getNextZoomPreset() {
        if (!this.isFollowMode) return MAP_ZOOM_PRESETS[0];
        const nextIdx = (this.zoomPresetIndex + 1) % MAP_ZOOM_PRESETS.length;
        return MAP_ZOOM_PRESETS[nextIdx] || MAP_ZOOM_PRESETS[0];
    }

    setFollowMode(enabled) {
        this.isFollowMode = enabled;
        if (enabled && this.currentCenter) {
            this.map.panTo(this.currentCenter, { animate: true });
        }
    }

    cycleRecenterOrZoom() {
        if (!this.map) return { active: MAP_ZOOM_PRESETS[0], next: MAP_ZOOM_PRESETS[1] };
        if (!this.isFollowMode) {
            this.zoomPresetIndex = 0;
            this.isFollowMode = true;
        } else {
            this.zoomPresetIndex = (this.zoomPresetIndex + 1) % MAP_ZOOM_PRESETS.length;
        }
        const preset = this.getActiveZoomPreset();
        if (this.currentCenter) {
            this.map.setView(this.currentCenter, preset.zoom, { animate: true });
        } else {
            this.map.setZoom(preset.zoom, { animate: true });
        }
        window.dispatchEvent(new CustomEvent('follow-mode-changed', { detail: true }));
        this.renderEdgeIndicators();
        return { active: preset, next: this.getNextZoomPreset() };
    }

    focusOnLocation(lat, lng) {
        if (!this.map) return;
        this.isFollowMode = false;
        this.zoomPresetIndex = 0;
        this.map.setView([lat, lng], MAP_ZOOM_PRESETS[0].zoom, { animate: true });
        window.dispatchEvent(new CustomEvent('follow-mode-changed', { detail: false }));
        this.renderEdgeIndicators();
    }

    renderFavoritePlaces(places = []) {
        if (!this.map) return;
        for (const marker of this.placeMarkers.values()) {
            this.map.removeLayer(marker);
        }
        this.placeMarkers.clear();
        for (const place of places) {
            this.addFavoritePlace(place);
        }
    }

    addFavoritePlace(place) {
        if (!this.map || !place || !place.placeId) return;
        if (this.placeMarkers.has(place.placeId)) return;

        const balloon = renderPlaceBalloonSvg(place.category, 38);
        const icon = L.divIcon({
            className: 'convoy-place-pin',
            html: `<div title="${place.title || balloon.label}" style="display:flex;align-items:center;justify-content:center;">${balloon.svg}</div>`,
            iconSize: [38, 50],
            iconAnchor: [19, 48]
        });
        const marker = L.marker([place.lat, place.lng], { icon }).addTo(this.map);
        marker.bindPopup(`<b>${place.title}</b><br>${balloon.label}<br>${place.note || ''}<br><small>Por ${place.createdBy || 'Conductor'}</small>`);
        this.placeMarkers.set(place.placeId, marker);
    }

    toggleMapStyle() {
        if (this.currentLayerType === 'dark') {
            this.map.removeLayer(this.osmDarkLayer);
            this.satelliteLayer.addTo(this.map);
            this.currentLayerType = 'satellite';
            return 'satellite';
        } else {
            this.map.removeLayer(this.satelliteLayer);
            this.osmDarkLayer.addTo(this.map);
            this.currentLayerType = 'dark';
            return 'dark';
        }
    }

    updateMyLocation(lat, lng, bearing = 0, name = 'Central') {
        this.currentCenter = [lat, lng];

        if (!this.myMarker) {
            const icon = L.divIcon({
                className: 'custom-vehicle-marker my-vehicle',
                html: `
                    <div class="vehicle-wrap" title="${name}" style="transform: rotate(${bearing}deg)">
                        <div class="heading-cone"></div>
                        ${renderVehicleAvatarSvg('triangle', 44, true)}
                    </div>
                `,
                iconSize: [48, 48],
                iconAnchor: [24, 24]
            });
            this.myMarker = L.marker([lat, lng], { icon, zIndexOffset: 400 }).addTo(this.map);
        } else {
            this.myMarker.setLatLng([lat, lng]);
            const wrap = this.myMarker.getElement()?.querySelector('.vehicle-wrap');
            if (wrap) {
                wrap.style.transform = `rotate(${bearing}deg)`;
            }
        }

        this.updateRangeRings(lat, lng);

        if (this.isFollowMode) {
            this.map.panTo([lat, lng], { animate: true, duration: 0.5 });
        }
    }

    updatePeer(peer) {
        const { userId, name, lat, lng, bearing = 0, speed = 0, isTalking = false } = peer;
        if (!lat || !lng || (lat === 0 && lng === 0)) return;

        let entry = this.peerMarkers.get(userId);
        const color = peer.color || this.getPeerColor(userId);

        if (!entry) {
            const icon = L.divIcon({
                className: `custom-vehicle-marker peer-vehicle peer-${userId}`,
                html: this.createPeerIconHtml(name, bearing, speed, color, isTalking, peer.avatarId, peer.plate),
                iconSize: [48, 48],
                iconAnchor: [24, 24]
            });
            const marker = L.marker([lat, lng], { icon, zIndexOffset: isTalking ? 900 : 600 }).addTo(this.map);
            entry = { marker, peerData: { ...peer } };
            this.peerMarkers.set(userId, entry);
        } else {
            const avatarChanged = peer.avatarId && peer.avatarId !== entry.peerData?.avatarId;
            entry.marker.setLatLng([lat, lng]);
            entry.marker.setZIndexOffset(isTalking ? 900 : 600);
            entry.peerData = { ...peer };

            const el = entry.marker.getElement();
            if (avatarChanged) {
                entry.marker.setIcon(L.divIcon({
                    className: `custom-vehicle-marker peer-vehicle peer-${userId}`,
                    html: this.createPeerIconHtml(name, bearing, speed, color, isTalking, peer.avatarId, peer.plate),
                    iconSize: [48, 48],
                    iconAnchor: [24, 24]
                }));
            } else if (el) {
                const wrap = el.querySelector('.vehicle-wrap');
                if (wrap) wrap.style.transform = `rotate(${bearing}deg)`;

                const speedEl = el.querySelector('.badge-speed');
                if (speedEl) {
                    speedEl.textContent = this.formatPeerSubtext(speed, peer.plate, isTalking);
                }

                if (isTalking) {
                    el.classList.add('is-talking');
                } else {
                    el.classList.remove('is-talking');
                }
            }
        }
        this.renderEdgeIndicators();
    }

    setPeerTalking(userId, isTalking) {
        const entry = this.peerMarkers.get(userId);
        if (entry) {
            entry.peerData.isTalking = isTalking;
            entry.marker.setZIndexOffset(isTalking ? 900 : 600);
            const el = entry.marker.getElement();
            if (el) {
                if (isTalking) {
                    el.classList.add('is-talking');
                } else {
                    el.classList.remove('is-talking');
                }
                const speedEl = el.querySelector('.badge-speed');
                if (speedEl) {
                    speedEl.textContent = this.formatPeerSubtext(entry.peerData.speed || 0, entry.peerData.plate, isTalking);
                }
            }
            this.renderEdgeIndicators();
        }
    }

    removePeer(userId) {
        const entry = this.peerMarkers.get(userId);
        if (entry) {
            this.map.removeLayer(entry.marker);
            this.peerMarkers.delete(userId);
            this.renderEdgeIndicators();
        }
    }

    renderEdgeIndicators() {
        if (!this.map || !this.edgeLayerEl) return;
        const size = this.map.getSize();
        if (!size || size.x <= 0 || size.y <= 0) return;

        const w = size.x;
        const h = size.y;
        const originX = w / 2;
        const originY = h / 2;
        const boundsLeft = 4;
        const boundsTop = 6;
        const boundsRight = w - 4;
        const boundsBottom = h - 6;
        const halfLen = 19;

        const frag = document.createDocumentFragment();
        for (const entry of this.peerMarkers.values()) {
            const { peerData } = entry;
            if (!peerData || !peerData.lat || !peerData.lng) continue;

            const pt = this.map.latLngToContainerPoint([peerData.lat, peerData.lng]);
            if (pt.x >= 0 && pt.x <= w && pt.y >= 0 && pt.y <= h) continue;

            const dx = pt.x - originX;
            const dy = pt.y - originY;
            if (dx === 0 && dy === 0) continue;

            const tx = dx > 0 ? (boundsRight - originX) / dx : dx < 0 ? (boundsLeft - originX) / dx : Infinity;
            const ty = dy > 0 ? (boundsBottom - originY) / dy : dy < 0 ? (boundsTop - originY) / dy : Infinity;
            const t = Math.min(tx, ty);
            if (!Number.isFinite(t) || t <= 0) continue;

            const hitX = originX + dx * t;
            const hitY = originY + dy * t;
            const color = peerData.isTalking ? '#FE5F55' : getVehicleAvatarColor(peerData.avatarId);

            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = `edge-radar-pill ${peerData.isTalking ? 'talking' : ''}`;
            btn.style.backgroundColor = color;
            btn.style.boxShadow = `0 0 10px ${color}`;

            if (tx <= ty) {
                const side = dx < 0 ? 'left' : 'right';
                btn.classList.add(side);
                const cy = Math.max(boundsTop + halfLen, Math.min(boundsBottom - halfLen, hitY));
                btn.style.top = `${cy}px`;
                btn.style[side] = '3px';
            } else {
                const side = dy < 0 ? 'top' : 'bottom';
                btn.classList.add(side);
                const cx = Math.max(boundsLeft + halfLen, Math.min(boundsRight - halfLen, hitX));
                btn.style.left = `${cx}px`;
                btn.style[side] = '3px';
            }

            const centerLatLng = this.map.getCenter();
            const distKm = (this.map.distance(centerLatLng, [peerData.lat, peerData.lng]) / 1000).toFixed(1);
            const label = `${peerData.name} • ${distKm} km`;
            btn.title = label;
            btn.setAttribute('aria-label', label);
            btn.addEventListener('click', () => this.focusOnLocation(peerData.lat, peerData.lng));
            frag.appendChild(btn);
        }

        this.edgeLayerEl.replaceChildren(frag);
    }

    fitAllVehicles() {
        const points = [];
        if (this.currentCenter) points.push(this.currentCenter);

        for (const entry of this.peerMarkers.values()) {
            const latLng = entry.marker.getLatLng();
            points.push([latLng.lat, latLng.lng]);
        }

        if (points.length > 1) {
            this.map.fitBounds(L.latLngBounds(points), { padding: [50, 50], maxZoom: 16 });
            this.isFollowMode = false;
            window.dispatchEvent(new CustomEvent('follow-mode-changed', { detail: false }));
        } else if (this.currentCenter) {
            this.zoomPresetIndex = 2;
            this.map.setView(this.currentCenter, MAP_ZOOM_PRESETS[2].zoom);
            this.isFollowMode = true;
            window.dispatchEvent(new CustomEvent('follow-mode-changed', { detail: true }));
        }
    }

    updateRangeRings(lat, lng) {
        // Clear previous rings
        this.rangeRings.forEach(r => this.map.removeLayer(r));
        this.rangeRings = [];

        const ring500 = L.circle([lat, lng], {
            radius: 500,
            color: '#33CCFF',
            opacity: 0.14,
            weight: 1.5,
            fill: false
        }).addTo(this.map);

        const ring1000 = L.circle([lat, lng], {
            radius: 1000,
            color: '#33CCFF',
            opacity: 0.08,
            weight: 1.5,
            fill: false
        }).addTo(this.map);

        this.rangeRings.push(ring500, ring1000);
    }

    formatPeerSubtext(speed = 0, plate = '', isTalking = false) {
        if (isTalking) return 'HABLANDO (PTT)';
        return plate ? `${plate} • ${speed} km/h` : `${speed} km/h`;
    }

    createPeerIconHtml(name, bearing, speed, color, isTalking, avatarId = 'triangle', plate = '') {
        const subtext = this.formatPeerSubtext(speed, plate, isTalking);
        return `
            <div class="talk-wave-ring wave-1"></div>
            <div class="talk-wave-ring wave-2"></div>
            <div class="vehicle-wrap" style="transform: rotate(${bearing}deg); display:flex; align-items:center; justify-content:center;">
                ${renderVehicleAvatarSvg(avatarId, 40)}
            </div>
            <div class="vehicle-badge">
                <span class="badge-dot" style="background: ${isTalking ? '#FE5F55' : color}"></span>
                <div class="badge-text-stack">
                    <span class="badge-name">${name}</span>
                    <span class="badge-speed">${subtext}</span>
                </div>
            </div>
        `;
    }

    getPeerColor(userId) {
        let hash = 0;
        for (let i = 0; i < userId.length; i++) {
            hash = userId.charCodeAt(i) + ((hash << 5) - hash);
        }
        const index = Math.abs(hash) % this.peerColors.length;
        return this.peerColors[index];
    }
}
