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

import { renderPlaceBalloonSvg, renderVehicleAvatarSvg } from './ConvoySvgIcons.js';

export class ConvoyMapEngine {
    constructor(containerId) {
        this.containerId = containerId;
        this.map = null;
        this.myMarker = null;
        this.peerMarkers = new Map(); // Map<userId, { marker, el, peerData }>
        this.placeMarkers = new Map(); // Map<placeId, marker>
        this.rangeRings = [];
        this.isFollowMode = true;
        this.currentCenter = [3.3655, -76.5206]; // Default to current region
        this.peerColors = ['#00E676', '#FFAB00', '#00E5FF', '#E040FB', '#FF5252'];
    }

    init() {
        if (typeof L === 'undefined') {
            console.error('[MapEngine] Leaflet library not loaded');
            return;
        }

        this.map = L.map(this.containerId, {
            center: this.currentCenter,
            zoom: 15,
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

        // Add custom range rings (500m, 1km)
        this.updateRangeRings(this.currentCenter[0], this.currentCenter[1]);

        // Disable follow mode if user drags map manually
        this.map.on('dragstart', () => {
            this.isFollowMode = false;
            window.dispatchEvent(new CustomEvent('follow-mode-changed', { detail: false }));
        });
    }

    setFollowMode(enabled) {
        this.isFollowMode = enabled;
        if (enabled && this.currentCenter) {
            this.map.panTo(this.currentCenter, { animate: true });
        }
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
        }
    }

    removePeer(userId) {
        const entry = this.peerMarkers.get(userId);
        if (entry) {
            this.map.removeLayer(entry.marker);
            this.peerMarkers.delete(userId);
        }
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
        } else if (this.currentCenter) {
            this.map.setView(this.currentCenter, 15);
            this.isFollowMode = true;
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
