/**
 * WebService.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible strictly for serving HTTP assets for the Progressive Web App (PWA)
 * and providing HTTP diagnostic/REST API endpoints.
 */

const fs = require('fs');
const path = require('path');

const MIME_TYPES = {
    '.html': 'text/html; charset=utf-8',
    '.css': 'text/css; charset=utf-8',
    '.js': 'application/javascript; charset=utf-8',
    '.json': 'application/json; charset=utf-8',
    '.png': 'image/png',
    '.jpg': 'image/jpeg',
    '.jpeg': 'image/jpeg',
    '.svg': 'image/svg+xml',
    '.ico': 'image/x-icon',
    '.webmanifest': 'application/manifest+json',
    '.wasm': 'application/wasm'
};

class WebService {
    /**
     * @param {string} publicDir - Absolute path to public web directory
     * @param {Object} apiDelegate - Delegate containing getStats()
     */
    constructor(publicDir, apiDelegate = null) {
        this.publicDir = publicDir;
        this.apiDelegate = apiDelegate;
    }

    /**
     * Handle incoming HTTP requests.
     */
    handleRequest(req, res) {
        // CORS Headers
        res.setHeader('Access-Control-Allow-Origin', '*');
        res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
        res.setHeader('Access-Control-Allow-Headers', 'Content-Type');

        if (req.method === 'OPTIONS') {
            res.writeHead(204);
            res.end();
            return;
        }

        const parsedUrl = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
        let pathname = decodeURIComponent(parsedUrl.pathname);

        // 1. API Status Endpoint
        if (pathname === '/api/stats' || pathname === '/api/status' || (pathname === '/status' && req.headers.accept?.includes('application/json'))) {
            res.writeHead(200, { 'Content-Type': 'application/json' });
            const stats = this.apiDelegate && typeof this.apiDelegate.getStats === 'function' 
                ? this.apiDelegate.getStats() 
                : {};
            res.end(JSON.stringify({
                status: 'online',
                app: 'Convoy Radio & Central PWA',
                stats
            }, null, 2));
            return;
        }

        // 1b. Global Favorite Places API
        if (pathname === '/api/places') {
            if (req.method === 'GET' && this.apiDelegate?.listPlaces) {
                res.writeHead(200, { 'Content-Type': 'application/json' });
                res.end(JSON.stringify({ places: this.apiDelegate.listPlaces() }));
                return;
            }
            if (req.method === 'POST' && this.apiDelegate?.addPlace) {
                this.readJsonBody(req, (err, body) => {
                    if (err) {
                        res.writeHead(400, { 'Content-Type': 'application/json' });
                        res.end(JSON.stringify({ error: err.message }));
                        return;
                    }
                    try {
                        const place = this.apiDelegate.addPlace(body);
                        res.writeHead(201, { 'Content-Type': 'application/json' });
                        res.end(JSON.stringify({ place }));
                    } catch (e) {
                        res.writeHead(400, { 'Content-Type': 'application/json' });
                        res.end(JSON.stringify({ error: e.message }));
                    }
                });
                return;
            }
        }

        // 1c. Paginated Room Participants API: /api/rooms/:roomId/participants?page=1&limit=15
        const participantsMatch = pathname.match(/^\/api\/rooms\/([^/]+)\/participants$/);
        if (participantsMatch && req.method === 'GET' && this.apiDelegate?.getParticipantsPaginated) {
            const roomId = decodeURIComponent(participantsMatch[1]);
            const page = parsedUrl.searchParams.get('page') || 1;
            const limit = parsedUrl.searchParams.get('limit') || 15;
            return this.sendJson(res, 200, this.apiDelegate.getParticipantsPaginated(roomId, page, limit));
        }

        // 1d. Phase 2 Accounting & Receipt APIs
        if (pathname === '/api/receipts' && req.method === 'POST' && this.apiDelegate?.saveReceipt) {
            return this.handleJsonPost(req, res, 201, (body) => this.apiDelegate.saveReceipt(body));
        }

        const receiptMatch = pathname.match(/^\/api\/receipts\/([^/]+)$/);
        if (receiptMatch && req.method === 'GET' && this.apiDelegate?.resolveReceipt) {
            const resolved = this.apiDelegate.resolveReceipt(decodeURIComponent(receiptMatch[1]));
            if (!resolved) {
                res.writeHead(404, { 'Content-Type': 'text/plain' });
                res.end('Receipt Not Found');
                return;
            }
            res.setHeader('Cache-Control', 'public, max-age=86400');
            res.writeHead(200, { 'Content-Type': resolved.contentType });
            fs.createReadStream(resolved.filePath).pipe(res);
            return;
        }

        const summaryMatch = pathname.match(/^\/api\/drivers\/([^/]+)\/summary$/);
        if (summaryMatch && req.method === 'GET' && this.apiDelegate?.getDriverSummary) {
            const driverId = decodeURIComponent(summaryMatch[1]);
            return this.sendJson(res, 200, this.apiDelegate.getDriverSummary(driverId));
        }

        if (pathname === '/api/trips' && req.method === 'GET' && this.apiDelegate?.getTrips) {
            const trips = this.apiDelegate.getTrips({
                driverId: parsedUrl.searchParams.get('driverId') || '',
                status: parsedUrl.searchParams.get('status') || ''
            });
            return this.sendJson(res, 200, { trips });
        }

        if (pathname === '/api/trips' && req.method === 'POST' && this.apiDelegate?.scheduleTrip) {
            return this.handleJsonPost(req, res, 201, (body) => this.apiDelegate.scheduleTrip(body));
        }

        const activateTripMatch = pathname.match(/^\/api\/trips\/([^/]+)\/activate$/);
        if (activateTripMatch && req.method === 'POST' && this.apiDelegate?.activateTrip) {
            const tripId = decodeURIComponent(activateTripMatch[1]);
            return this.handleJsonPost(req, res, 200, () => this.apiDelegate.activateTrip(tripId));
        }

        const closeTripMatch = pathname.match(/^\/api\/trips\/([^/]+)\/close$/);
        if (closeTripMatch && req.method === 'POST' && this.apiDelegate?.closeTrip) {
            const tripId = decodeURIComponent(closeTripMatch[1]);
            return this.handleJsonPost(req, res, 200, (body) => this.apiDelegate.closeTrip(tripId, body));
        }

        if (pathname === '/api/movements' && req.method === 'GET' && this.apiDelegate?.getMovementsPaginated) {
            const result = this.apiDelegate.getMovementsPaginated({
                driverId: parsedUrl.searchParams.get('driverId') || '',
                tripId: parsedUrl.searchParams.get('tripId') || '',
                type: parsedUrl.searchParams.get('type') || 'ALL',
                page: parsedUrl.searchParams.get('page') || 1,
                limit: parsedUrl.searchParams.get('limit') || 10
            });
            return this.sendJson(res, 200, result);
        }

        if (pathname === '/api/movements' && req.method === 'POST' && this.apiDelegate?.recordMovement) {
            return this.handleJsonPost(req, res, 201, (body) => this.apiDelegate.recordMovement(body));
        }

        if (pathname === '/api/central/fleet' && req.method === 'GET' && this.apiDelegate?.getFleetAccounts) {
            return this.sendJson(res, 200, { fleet: this.apiDelegate.getFleetAccounts() });
        }

        if (pathname === '/api/central/analytics' && req.method === 'GET' && this.apiDelegate?.getDriverAnalytics) {
            const analytics = this.apiDelegate.getDriverAnalytics({
                driverId: parsedUrl.searchParams.get('driverId') || '',
                fromDate: parsedUrl.searchParams.get('from') || '',
                toDate: parsedUrl.searchParams.get('to') || ''
            });
            return this.sendJson(res, 200, analytics);
        }

        if (pathname === '/api/central/export' && req.method === 'GET' && this.apiDelegate?.exportGoogleSheets) {
            const protocol = req.headers['x-forwarded-proto'] || 'http';
            const host = req.headers.host || '';
            const baseUrl = host ? `${protocol}://${host}` : '';
            const exported = this.apiDelegate.exportGoogleSheets({
                driverId: parsedUrl.searchParams.get('driverId') || '',
                tripId: parsedUrl.searchParams.get('tripId') || '',
                fromDate: parsedUrl.searchParams.get('from') || '',
                toDate: parsedUrl.searchParams.get('to') || '',
                format: parsedUrl.searchParams.get('format') || 'csv',
                baseUrl
            });
            const isPreview = parsedUrl.searchParams.get('preview') === '1';
            const headers = { 'Content-Type': exported.mimeType };
            if (!isPreview) {
                headers['Content-Disposition'] = `attachment; filename="${exported.filename}"`;
            }
            res.writeHead(200, headers);
            res.end(exported.content);
            return;
        }

        // 2. Normalize file path for PWA
        if (pathname === '/') {
            pathname = '/index.html';
        }

        const safePath = path.normalize(path.join(this.publicDir, pathname));

        // Prevent directory traversal attacks
        if (!safePath.startsWith(this.publicDir)) {
            res.writeHead(403, { 'Content-Type': 'text/plain' });
            res.end('403 Forbidden');
            return;
        }

        // Check if file exists
        fs.stat(safePath, (err, stats) => {
            if (err || !stats.isFile()) {
                // If requesting an SPA route without extension, fallback to index.html
                if (!path.extname(pathname)) {
                    const indexPath = path.join(this.publicDir, 'index.html');
                    return this.serveFile(indexPath, res);
                }
                res.writeHead(404, { 'Content-Type': 'text/plain' });
                res.end('404 Not Found');
                return;
            }

            this.serveFile(safePath, res);
        });
    }

    serveFile(filePath, res) {
        const ext = path.extname(filePath).toLowerCase();
        const contentType = MIME_TYPES[ext] || 'application/octet-stream';

        // Cache-control: ensure fresh code during live development
        res.setHeader('Cache-Control', 'no-cache, must-revalidate');

        res.writeHead(200, { 'Content-Type': contentType });
        const stream = fs.createReadStream(filePath);
        stream.on('error', () => {
            if (!res.headersSent) {
                res.writeHead(500, { 'Content-Type': 'text/plain' });
                res.end('500 Internal Server Error');
            }
        });
        stream.pipe(res);
    }

    sendJson(res, statusCode, data) {
        res.writeHead(statusCode, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify(data));
    }

    handleJsonPost(req, res, successStatus, handler) {
        this.readJsonBody(req, (err, body) => {
            if (err) {
                return this.sendJson(res, 400, { error: err.message });
            }
            try {
                const result = handler(body || {});
                this.sendJson(res, successStatus, result);
            } catch (e) {
                this.sendJson(res, 400, { error: e.message });
            }
        });
    }

    readJsonBody(req, callback) {
        const chunks = [];
        let totalBytes = 0;
        const maxBytes = 10 * 1024 * 1024; // 10 MB max for JSON + base64 invoice photo
        let aborted = false;

        req.on('data', (chunk) => {
            if (aborted) return;
            totalBytes += chunk.length;
            if (totalBytes > maxBytes) {
                aborted = true;
                req.destroy();
                callback(new Error('Payload too large'));
                return;
            }
            chunks.push(chunk);
        });
        req.on('end', () => {
            if (aborted) return;
            try {
                const raw = Buffer.concat(chunks).toString('utf8');
                callback(null, raw ? JSON.parse(raw) : {});
            } catch (e) {
                callback(new Error('Invalid JSON'));
            }
        });
        req.on('error', (err) => {
            if (!aborted) callback(err);
        });
    }
}

module.exports = WebService;
