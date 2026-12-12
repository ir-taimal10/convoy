/**
 * ConvoyGeolocationService.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible strictly for location tracking:
 * 1. Wrapping navigator.geolocation with high-accuracy GPS tracking.
 * 2. Computing heading and speed if omitted by the device.
 * 3. Providing fallback central coordinates if GPS is unavailable or disabled.
 */

export class ConvoyGeolocationService {
    constructor() {
        this.watchId = null;
        this.isTracking = false;
        this.lastLat = null;
        this.lastLng = null;
        this.lastTime = null;
        this.currentBearing = 0;
        this.currentSpeed = 0;
        this.onLocationCallback = null;

        // Default Central coordinates (Colombia / default)
        this.fallbackLocation = {
            lat: 3.3655,
            lng: -76.5206,
            bearing: 0,
            speed: 0
        };
    }

    startTracking(onLocation) {
        this.onLocationCallback = onLocation;

        if (!navigator.geolocation) {
            console.warn('[GeolocationService] Geolocation not supported by browser. Using fallback.');
            this.emitLocation(this.fallbackLocation);
            return;
        }

        this.isTracking = true;

        // Get immediate single position
        navigator.geolocation.getCurrentPosition(
            (pos) => this.handlePosition(pos),
            (err) => {
                console.warn('[GeolocationService] Error getting initial position:', err.message);
                this.emitLocation(this.fallbackLocation);
            },
            { enableHighAccuracy: true, timeout: 5000, maximumAge: 0 }
        );

        // Continuous watch
        this.watchId = navigator.geolocation.watchPosition(
            (pos) => this.handlePosition(pos),
            (err) => console.warn('[GeolocationService] Watch position warning:', err.message),
            { enableHighAccuracy: true, maximumAge: 1000 }
        );
    }

    stopTracking() {
        if (this.watchId !== null) {
            navigator.geolocation.clearWatch(this.watchId);
            this.watchId = null;
        }
        this.isTracking = false;
    }

    handlePosition(pos) {
        const coords = pos.coords;
        const now = Date.now();
        let speed = coords.speed !== null && !isNaN(coords.speed) ? Math.round(coords.speed * 3.6) : 0;
        let bearing = coords.heading !== null && !isNaN(coords.heading) ? coords.heading : this.currentBearing;

        // Calculate bearing and speed manually if moving and not provided
        if (this.lastLat !== null && this.lastLng !== null && this.lastTime !== null) {
            const dt = (now - this.lastTime) / 1000;
            const distM = this.haversineDistance(this.lastLat, this.lastLng, coords.latitude, coords.longitude);

            if (distM > 2 && dt > 0) {
                bearing = this.calculateBearing(this.lastLat, this.lastLng, coords.latitude, coords.longitude);
                if (speed === 0) {
                    speed = Math.round((distM / dt) * 3.6);
                }
            }
        }

        this.lastLat = coords.latitude;
        this.lastLng = coords.longitude;
        this.lastTime = now;
        this.currentBearing = bearing;
        this.currentSpeed = speed;

        this.emitLocation({
            lat: coords.latitude,
            lng: coords.longitude,
            bearing: this.currentBearing,
            speed: this.currentSpeed
        });
    }

    emitLocation(loc) {
        if (this.onLocationCallback) {
            this.onLocationCallback(loc);
        }
    }

    calculateBearing(lat1, lon1, lat2, lon2) {
        const toRad = deg => (deg * Math.PI) / 180;
        const toDeg = rad => (rad * 180) / Math.PI;

        const dLon = toRad(lon2 - lon1);
        const y = Math.sin(dLon) * Math.cos(toRad(lat2));
        const x = Math.cos(toRad(lat1)) * Math.sin(toRad(lat2)) -
                  Math.sin(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.cos(dLon);

        let brng = toDeg(Math.atan2(y, x));
        return (brng + 360) % 360;
    }

    haversineDistance(lat1, lon1, lat2, lon2) {
        const R = 6371e3;
        const toRad = deg => (deg * Math.PI) / 180;
        const φ1 = toRad(lat1);
        const φ2 = toRad(lat2);
        const Δφ = toRad(lat2 - lat1);
        const Δλ = toRad(lon2 - lon1);

        const a = Math.sin(Δφ / 2) * Math.sin(Δφ / 2) +
                  Math.cos(φ1) * Math.cos(φ2) *
                  Math.sin(Δλ / 2) * Math.sin(Δλ / 2);
        const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }
}
