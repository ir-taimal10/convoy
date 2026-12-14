const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const MAX_BYTES = 8 * 1024 * 1024; // 8 MB max per invoice photo
const SAFE_FILENAME_RE = /^[a-zA-Z0-9._-]+$/;
const ALLOWED_MIME_EXT = {
    'image/jpeg': 'jpg',
    'image/jpg': 'jpg',
    'image/png': 'png',
    'image/webp': 'webp'
};

class ReceiptStorage {
    constructor(dataDir) {
        this.receiptsDir = path.join(dataDir, 'receipts');
        this.ensureDir();
    }

    ensureDir() {
        if (!fs.existsSync(this.receiptsDir)) {
            fs.mkdirSync(this.receiptsDir, { recursive: true });
        }
    }

    /**
     * Saves a base64-encoded image (with or without data URL prefix) to disk.
     * @param {string} base64Data
     * @param {string} [mimeType]
     * @returns {{ filename: string, size: number, mimeType: string }}
     */
    saveBase64Image(base64Data, mimeType = 'image/jpeg') {
        if (!base64Data || typeof base64Data !== 'string') {
            throw new Error('Imagen vacía o inválida');
        }

        let cleanBase64 = base64Data.trim();
        let detectedMime = String(mimeType || 'image/jpeg').toLowerCase();

        const dataUrlMatch = cleanBase64.match(/^data:(image\/[a-zA-Z0-9.+-]+);base64,(.*)$/s);
        if (dataUrlMatch) {
            detectedMime = dataUrlMatch[1].toLowerCase();
            cleanBase64 = dataUrlMatch[2];
        }

        const ext = ALLOWED_MIME_EXT[detectedMime] || 'jpg';
        const buffer = Buffer.from(cleanBase64, 'base64');

        if (!buffer || buffer.length === 0) {
            throw new Error('No se pudo decodificar la imagen');
        }
        if (buffer.length > MAX_BYTES) {
            throw new Error('La imagen supera el límite de 8 MB');
        }

        const rand = crypto.randomBytes(4).toString('hex');
        const filename = `rcpt_${Date.now()}_${rand}.${ext}`;
        const filePath = path.join(this.receiptsDir, filename);

        this.ensureDir();
        fs.writeFileSync(filePath, buffer);

        return {
            filename,
            size: buffer.length,
            mimeType: detectedMime
        };
    }

    /**
     * Resolves a safe absolute path for an existing receipt file, or null if invalid/missing.
     * @param {string} filename
     * @returns {{ filePath: string, contentType: string } | null}
     */
    resolveReceipt(filename) {
        if (!filename || typeof filename !== 'string') return null;
        const clean = path.basename(filename);
        if (!SAFE_FILENAME_RE.test(clean) || clean !== filename) return null;

        const filePath = path.join(this.receiptsDir, clean);
        if (!fs.existsSync(filePath)) return null;

        const ext = path.extname(clean).toLowerCase();
        const contentType = ext === '.png'
            ? 'image/png'
            : ext === '.webp'
                ? 'image/webp'
                : 'image/jpeg';

        return { filePath, contentType };
    }
}

module.exports = ReceiptStorage;
