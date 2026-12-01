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
        res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');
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
                app: 'Convoy Auto & Central PWA',
                stats
            }, null, 2));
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
}

module.exports = WebService;
