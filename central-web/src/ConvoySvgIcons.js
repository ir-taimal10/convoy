/**
 * ConvoySvgIcons.js
 * Íconos vectoriales oficiales de Convoy sincronizados 1:1 con Android (ConvoyMapArtwork.kt).
 */

export function getVehicleAvatarColor(avatarId = 'triangle') {
    const id = String(avatarId || 'triangle').toLowerCase();
    if (id === 'truck_red' || id === 'classic_red' || id === 'mula_roja') return '#FE5F55';
    if (id === 'truck_cyan' || id === 'waze_cyan' || id === 'mula_cian') return '#33CCFF';
    if (id === 'truck_dark' || id === 'night_amber' || id === 'mula_nocturna') return '#FECA14';
    if (id === 'truck_orange' || id === 'heavy_orange' || id === 'mula_naranja') return '#F08000';
    return '#00D664';
}

export function renderVehicleAvatarSvg(avatarId = 'triangle', size = 34, isSelf = false) {
    const id = String(avatarId || 'triangle').toLowerCase();

    if (id === 'truck_red' || id === 'classic_red' || id === 'mula_roja') {
        return `<svg viewBox="-20 -38 40 72" width="${size}" height="${size}">
            <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#CBD5E1" stroke="#1E293B" stroke-width="2.2"/>
            <rect x="-11" y="-32" width="22" height="25" rx="6" fill="#FE5F55" stroke="#1E293B" stroke-width="2.2"/>
            <rect x="-7" y="-26" width="14" height="6" rx="2" fill="#1E293B"/>
            <circle cx="-6" cy="-32" r="2" fill="#FECA14"/>
            <circle cx="6" cy="-32" r="2" fill="#FECA14"/>
        </svg>`;
    }

    if (id === 'truck_cyan' || id === 'waze_cyan' || id === 'mula_cian') {
        return `<svg viewBox="-20 -38 40 72" width="${size}" height="${size}">
            <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#F8FAFC" stroke="#1E293B" stroke-width="2.2"/>
            <line x1="0" y1="-2" x2="0" y2="26" stroke="#33CCFF" stroke-width="2"/>
            <rect x="-11" y="-32" width="22" height="25" rx="6" fill="#33CCFF" stroke="#1E293B" stroke-width="2.2"/>
            <rect x="-7" y="-26" width="14" height="6" rx="2" fill="#1E293B"/>
            <circle cx="-6" cy="-32" r="2" fill="#FFFFFF"/>
            <circle cx="6" cy="-32" r="2" fill="#FFFFFF"/>
        </svg>`;
    }

    if (id === 'truck_dark' || id === 'night_amber' || id === 'mula_nocturna') {
        return `<svg viewBox="-20 -38 40 72" width="${size}" height="${size}">
            <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#334155" stroke="#FECA14" stroke-width="2"/>
            <rect x="-11" y="-32" width="22" height="25" rx="6" fill="#22262D" stroke="#FECA14" stroke-width="2.2"/>
            <rect x="-7" y="-26" width="14" height="6" rx="2" fill="#33CCFF" opacity="0.65"/>
            <circle cx="-6" cy="-32" r="2" fill="#FECA14"/>
            <circle cx="6" cy="-32" r="2" fill="#FECA14"/>
        </svg>`;
    }

    if (id === 'truck_orange' || id === 'heavy_orange' || id === 'mula_naranja') {
        return `<svg viewBox="-20 -38 40 72" width="${size}" height="${size}">
            <rect x="-12" y="-4" width="24" height="32" rx="3" fill="#FDE68A" stroke="#1E293B" stroke-width="2.2"/>
            <rect x="-11" y="-32" width="22" height="25" rx="6" fill="#F08000" stroke="#1E293B" stroke-width="2.2"/>
            <rect x="-7" y="-26" width="14" height="6" rx="2" fill="#1E293B"/>
            <circle cx="-6" cy="-32" r="2" fill="#FFFFFF"/>
            <circle cx="6" cy="-32" r="2" fill="#FFFFFF"/>
        </svg>`;
    }

    const accent = isSelf ? '#33CCFF' : '#00D664';
    return `<svg viewBox="-28 -28 56 56" width="${size}" height="${size}">
        <circle r="24" fill="${accent}" opacity="0.22"/>
        <circle r="17" fill="#202124" stroke="${accent}" stroke-width="2.5"/>
        <polygon points="0,-10 9,9 0,5 -9,9" fill="${accent}"/>
    </svg>`;
}

export function renderPlaceBalloonSvg(category = 'MEETING_POINT', size = 38) {
    const key = String(category || 'MEETING_POINT').toUpperCase();
    const map = {
        FOOD: {
            color: '#FECA14',
            label: 'Buen comedero',
            inner: '<path d="M21 18 V27 M24 18 V27 M21 27 C21 30 24 30 24 27 M22.5 30 V37 M32 18 V37 M32 18 C36 18 36 27 32 27" stroke="#1E293B" stroke-width="2.4" stroke-linecap="round" fill="none"/>'
        },
        HOTEL: {
            color: '#9D4EDD',
            label: 'Buen hotel',
            inner: '<path d="M17 33 V22 M17 28 H39 V33 M21 25 A2.5 2.5 0 1 0 26 25 A2.5 2.5 0 1 0 21 25 M27 28 V24 H36 C38 24 39 25.5 39 28" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" fill="none"/>'
        },
        TIRE_SHOP: {
            color: '#33CCFF',
            label: 'Buen montallantas',
            inner: '<circle cx="28" cy="27" r="9" fill="none" stroke="#1E293B" stroke-width="4"/><circle cx="28" cy="27" r="3" fill="#1E293B"/>'
        },
        WORKSHOP: {
            color: '#F08000',
            label: 'Buen taller',
            inner: '<path d="M33 19 C30 19 28 21 28 24 L20 32 A2.5 2.5 0 0 0 23.5 35.5 L31.5 27.5 C34.5 27.5 36.5 25.5 36.5 22.5 L33.5 24 L31.5 22 Z" fill="#FFFFFF"/>'
        },
        MEETING_POINT: {
            color: '#00D664',
            label: 'Punto de encuentro',
            inner: '<path d="M21 36 V18 L36 22 L21 27" stroke="#1E293B" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" fill="#FFFFFF"/>'
        }
    };

    const aliasMap = {
        BUEN_COMEDERO: 'FOOD',
        BUEN_HOTEL: 'HOTEL',
        BUEN_MONTALLANTAS: 'TIRE_SHOP',
        BUEN_TALLER: 'WORKSHOP',
        PUNTO_ENCUENTRO: 'MEETING_POINT'
    };

    const resolvedKey = map[key] ? key : (aliasMap[key] || 'MEETING_POINT');
    const meta = map[resolvedKey];

    return {
        label: meta.label,
        color: meta.color,
        svg: `<svg viewBox="0 0 56 74" width="${size}" height="${Math.round(size * 1.32)}">
            <path d="M28 2 C13 2 2 13 2 28 C2 46 28 72 28 72 C28 72 54 46 54 28 C54 13 43 2 28 2 Z" fill="#FFFFFF" stroke="#1E293B" stroke-width="2.5"/>
            <circle cx="28" cy="27" r="18" fill="${meta.color}"/>
            ${meta.inner}
        </svg>`
    };
}
