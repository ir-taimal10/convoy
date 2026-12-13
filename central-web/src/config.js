/**
 * config.js
 * Punto único de configuración de URLs del servidor para Central Web.
 *
 * Por defecto usa rutas relativas al mismo origen (`''`), por lo que funciona
 * automáticamente en cualquier dominio, IP o puerto sin recompilar.
 * Si el backend corre en otro host/puerto, basta configurar:
 * - Variable Vite: VITE_API_BASE_URL (ej. "https://api.midominio.com")
 * - O en runtime: window.__CONVOY_CONFIG__ = { apiBaseUrl: "...", wsUrl: "..." }
 */

const runtimeConfig = (typeof window !== 'undefined' && window.__CONVOY_CONFIG__) || {};
const envConfig = (typeof import.meta !== 'undefined' && import.meta.env) || {};

export const SERVER_CONFIG = Object.freeze({
    apiBaseUrl: String(runtimeConfig.apiBaseUrl ?? envConfig.VITE_API_BASE_URL ?? '').replace(/\/+$/, ''),
    wsUrl: String(runtimeConfig.wsUrl ?? envConfig.VITE_WS_URL ?? '').trim(),
    devBackendPort: String(runtimeConfig.devBackendPort ?? envConfig.VITE_BACKEND_PORT ?? '8090'),
    apkInfoPath: '/api/app/info',
    apkDownloadPath: '/api/app/convoy.apk'
});

/**
 * Construye una URL HTTP absoluta o relativa al origen actual a partir de un path `/api/...`.
 * @param {string} path
 * @returns {string}
 */
export function getApiUrl(path) {
    if (!path) return SERVER_CONFIG.apiBaseUrl || '/';
    if (/^https?:\/\//i.test(path)) return path;
    const normalizedPath = path.startsWith('/') ? path : `/${path}`;
    return `${SERVER_CONFIG.apiBaseUrl}${normalizedPath}`;
}

/**
 * Resuelve la URL WebSocket sin acoplarse a localhost:8090.
 * @returns {string}
 */
export function getWsServerUrl() {
    if (SERVER_CONFIG.wsUrl) return SERVER_CONFIG.wsUrl;

    if (SERVER_CONFIG.apiBaseUrl) {
        try {
            const parsed = new URL(SERVER_CONFIG.apiBaseUrl, window.location.origin);
            const wsProtocol = parsed.protocol === 'https:' ? 'wss:' : 'ws:';
            return `${wsProtocol}//${parsed.host}`;
        } catch {
            // fallback below
        }
    }

    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    if (window.location.port === '5173') {
        return `${protocol}//${window.location.hostname}:${SERVER_CONFIG.devBackendPort}`;
    }
    return `${protocol}//${window.location.host}`;
}
