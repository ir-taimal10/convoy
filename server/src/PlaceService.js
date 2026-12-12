/**
 * PlaceService.js
 *
 * SOLID - Single Responsibility Principle (SRP):
 * Manages global favorite places (Buen comedero, Buen hotel, Buen montallantas,
 * Buen taller, Punto de encuentro) shared across all Convoy rooms and persisted to disk.
 */

const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const VALID_CATEGORIES = new Set([
    'FOOD',
    'HOTEL',
    'TIRE_SHOP',
    'WORKSHOP',
    'MEETING_POINT'
]);

class PlaceService {
    constructor(dataDir) {
        this.dataDir = dataDir;
        this.filePath = path.join(dataDir, 'places.json');
        this.places = this.loadFromDisk();
    }

    loadFromDisk() {
        try {
            if (!fs.existsSync(this.dataDir)) {
                fs.mkdirSync(this.dataDir, { recursive: true });
            }
            if (fs.existsSync(this.filePath)) {
                const raw = fs.readFileSync(this.filePath, 'utf8');
                const parsed = JSON.parse(raw);
                if (Array.isArray(parsed)) return parsed;
            }
        } catch (err) {
            console.warn('[PlaceService] Could not load places.json:', err.message);
        }
        return [];
    }

    saveToDisk() {
        try {
            if (!fs.existsSync(this.dataDir)) {
                fs.mkdirSync(this.dataDir, { recursive: true });
            }
            fs.writeFileSync(this.filePath, JSON.stringify(this.places, null, 2), 'utf8');
        } catch (err) {
            console.error('[PlaceService] Failed saving places.json:', err.message);
        }
    }

    listPlaces() {
        return this.places;
    }

    addPlace({ category, title, note = '', lat, lng, createdBy = 'Conductor' }) {
        const cleanLat = Number(lat);
        const cleanLng = Number(lng);
        if (!Number.isFinite(cleanLat) || !Number.isFinite(cleanLng)) {
            throw new Error('Invalid coordinates');
        }

        const safeCategory = VALID_CATEGORIES.has(String(category).toUpperCase())
            ? String(category).toUpperCase()
            : 'MEETING_POINT';

        const place = {
            placeId: 'plc_' + crypto.randomUUID().slice(0, 8),
            category: safeCategory,
            title: String(title || safeCategory).trim().slice(0, 60),
            note: String(note || '').trim().slice(0, 180),
            lat: cleanLat,
            lng: cleanLng,
            createdBy: String(createdBy || 'Conductor').trim().slice(0, 50),
            createdAt: Date.now()
        };

        this.places.push(place);
        this.saveToDisk();
        console.log(`[PlaceService] (+) ${place.category}: "${place.title}" by ${place.createdBy} @ (${place.lat.toFixed(5)}, ${place.lng.toFixed(5)})`);
        return place;
    }

    getStats() {
        return {
            totalPlaces: this.places.length
        };
    }
}

module.exports = PlaceService;
