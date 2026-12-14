const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { DatabaseSync } = require('node:sqlite');

class AccountingService {
    constructor(dataDir) {
        this.dataDir = dataDir;
        if (!fs.existsSync(dataDir)) {
            fs.mkdirSync(dataDir, { recursive: true });
        }
        this.dbPath = path.join(dataDir, 'convoy.db');
        this.db = new DatabaseSync(this.dbPath);
        this.initSchema();
    }

    initSchema() {
        this.db.exec(`
            PRAGMA journal_mode = WAL;
            PRAGMA foreign_keys = ON;

            CREATE TABLE IF NOT EXISTS drivers (
                driver_id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                plate TEXT DEFAULT '',
                pin TEXT DEFAULT '',
                avatar_id TEXT DEFAULT 'triangle',
                updated_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS trips (
                trip_id TEXT PRIMARY KEY,
                driver_id TEXT NOT NULL,
                origin TEXT NOT NULL,
                destination TEXT NOT NULL,
                client_name TEXT DEFAULT '',
                freight_total REAL DEFAULT 0,
                advance_amount REAL DEFAULT 0,
                central_transfer_amount REAL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                settlement_diff REAL DEFAULT 0,
                notes TEXT DEFAULT '',
                created_at INTEGER NOT NULL,
                closed_at INTEGER,
                FOREIGN KEY (driver_id) REFERENCES drivers(driver_id)
            );

            CREATE TABLE IF NOT EXISTS movements (
                movement_id TEXT PRIMARY KEY,
                client_temp_id TEXT UNIQUE,
                trip_id TEXT,
                driver_id TEXT NOT NULL,
                type TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'Otros',
                amount REAL NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                receipt_filename TEXT DEFAULT '',
                created_by TEXT NOT NULL DEFAULT 'DRIVER',
                created_at INTEGER NOT NULL,
                FOREIGN KEY (driver_id) REFERENCES drivers(driver_id)
            );

            CREATE INDEX IF NOT EXISTS idx_trips_driver_status ON trips(driver_id, status);
            CREATE INDEX IF NOT EXISTS idx_movements_driver_created ON movements(driver_id, created_at DESC);
            CREATE INDEX IF NOT EXISTS idx_movements_trip_created ON movements(trip_id, created_at DESC);
        `);
        // Remove orphaned web-central records from vehicle fleet table
        this.db.exec(`
            DELETE FROM drivers
            WHERE driver_id LIKE 'central_%'
              AND driver_id NOT IN (SELECT DISTINCT driver_id FROM movements)
              AND driver_id NOT IN (SELECT DISTINCT driver_id FROM trips);
        `);
    }

    newId(prefix) {
        return `${prefix}_${Date.now()}_${crypto.randomBytes(3).toString('hex')}`;
    }

    upsertDriver({ driverId, name, plate = '', pin = '', avatarId = 'triangle' }) {
        if (!driverId) throw new Error('driverId requerido');
        const now = Date.now();
        const existing = this.db.prepare('SELECT * FROM drivers WHERE driver_id = ?').get(driverId);

        const resolvedName = (name && String(name).trim()) || (existing && existing.name) || driverId;
        const resolvedPlate = plate !== undefined && plate !== null && String(plate).trim() !== ''
            ? String(plate).trim().toUpperCase()
            : (existing ? existing.plate : '');
        const resolvedPin = pin !== undefined && pin !== null && String(pin).trim() !== ''
            ? String(pin).trim()
            : (existing ? existing.pin : '');
        const resolvedAvatar = (avatarId && String(avatarId).trim()) || (existing && existing.avatar_id) || 'triangle';

        this.db.prepare(`
            INSERT INTO drivers (driver_id, name, plate, pin, avatar_id, updated_at)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(driver_id) DO UPDATE SET
                name = excluded.name,
                plate = CASE WHEN excluded.plate != '' THEN excluded.plate ELSE drivers.plate END,
                pin = CASE WHEN excluded.pin != '' THEN excluded.pin ELSE drivers.pin END,
                avatar_id = excluded.avatar_id,
                updated_at = excluded.updated_at
        `).run(driverId, resolvedName, resolvedPlate, resolvedPin, resolvedAvatar, now);

        return this.db.prepare('SELECT * FROM drivers WHERE driver_id = ?').get(driverId);
    }

    ensureDriverExists(driverId, fallbackName) {
        const existing = this.db.prepare('SELECT driver_id FROM drivers WHERE driver_id = ?').get(driverId);
        if (!existing) {
            this.upsertDriver({
                driverId,
                name: fallbackName || driverId,
                plate: driverId.startsWith('plate_') ? driverId.slice(6) : '',
                pin: driverId.startsWith('pin_') ? driverId.slice(4) : ''
            });
        }
    }

    scheduleTrip({
        tripId,
        driverId,
        driverName,
        origin,
        destination,
        clientName = '',
        freightTotal = 0,
        advanceAmount = 0,
        centralTransferAmount,
        status = 'ACTIVE',
        notes = '',
        createdBy = 'DRIVER'
    }) {
        if (!driverId) throw new Error('driverId requerido');
        if (!origin || !destination) throw new Error('Origen y destino son obligatorios');

        this.ensureDriverExists(driverId, driverName);

        const now = Date.now();
        const id = tripId || this.newId('trip');
        const cleanStatus = ['SCHEDULED', 'ACTIVE', 'CLOSED'].includes(String(status).toUpperCase())
            ? String(status).toUpperCase()
            : 'ACTIVE';

        const freight = Math.max(0, Number(freightTotal) || 0);
        const advance = Math.max(0, Number(advanceAmount) || 0);
        const centralTransfer = centralTransferAmount !== undefined && centralTransferAmount !== null && centralTransferAmount !== ''
            ? Math.max(0, Number(centralTransferAmount) || 0)
            : Math.max(0, freight - advance);

        if (cleanStatus === 'ACTIVE') {
            this.db.prepare(`
                UPDATE trips
                SET status = 'CLOSED', closed_at = COALESCE(closed_at, ?)
                WHERE driver_id = ? AND status = 'ACTIVE' AND trip_id != ?
            `).run(now, driverId, id);
        }

        const existing = this.db.prepare('SELECT trip_id FROM trips WHERE trip_id = ?').get(id);
        if (existing) {
            return this.mapTrip(this.db.prepare('SELECT * FROM trips WHERE trip_id = ?').get(id));
        }

        this.db.prepare(`
            INSERT INTO trips (
                trip_id, driver_id, origin, destination, client_name,
                freight_total, advance_amount, central_transfer_amount,
                status, settlement_diff, notes, created_at, closed_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, NULL)
        `).run(
            id,
            driverId,
            String(origin).trim(),
            String(destination).trim(),
            String(clientName || '').trim(),
            freight,
            advance,
            centralTransfer,
            cleanStatus,
            String(notes || '').trim(),
            now
        );

        if (advance > 0) {
            this.recordMovement({
                clientTempId: `adv_${id}`,
                tripId: id,
                driverId,
                driverName,
                type: 'INCOME',
                category: 'Anticipo viaje',
                amount: advance,
                description: `Anticipo viaje: ${String(origin).trim()} → ${String(destination).trim()}`,
                createdBy,
                createdAt: now
            });
        }

        return this.mapTrip(this.db.prepare('SELECT * FROM trips WHERE trip_id = ?').get(id));
    }

    activateTrip(tripId) {
        const trip = this.db.prepare('SELECT * FROM trips WHERE trip_id = ?').get(tripId);
        if (!trip) throw new Error('Viaje no encontrado');
        const now = Date.now();

        this.db.prepare(`
            UPDATE trips
            SET status = 'CLOSED', closed_at = COALESCE(closed_at, ?)
            WHERE driver_id = ? AND status = 'ACTIVE' AND trip_id != ?
        `).run(now, trip.driver_id, tripId);

        this.db.prepare(`
            UPDATE trips SET status = 'ACTIVE', closed_at = NULL WHERE trip_id = ?
        `).run(tripId);

        return this.mapTrip(this.db.prepare('SELECT * FROM trips WHERE trip_id = ?').get(tripId));
    }

    closeTrip(tripId, { returnCash = false, returnedAmount, notes = '' } = {}) {
        const trip = this.db.prepare('SELECT * FROM trips WHERE trip_id = ?').get(tripId);
        if (!trip) throw new Error('Viaje no encontrado');

        const summaryBefore = this.getDriverSummary(trip.driver_id);
        const now = Date.now();

        let settlementDiff = 0;
        if (returnCash) {
            const amountToReturn = returnedAmount !== undefined && returnedAmount !== null && returnedAmount !== ''
                ? Math.max(0, Number(returnedAmount) || 0)
                : Math.max(0, summaryBefore.cashOnBoard);

            settlementDiff = amountToReturn - summaryBefore.cashOnBoard;
            if (amountToReturn > 0) {
                this.recordMovement({
                    clientTempId: `close_${tripId}_${now}`,
                    tripId,
                    driverId: trip.driver_id,
                    type: 'EXPENSE',
                    category: 'Liquidación Central',
                    amount: amountToReturn,
                    description: `Cierre y entrega de saldo: ${trip.origin} → ${trip.destination}`,
                    createdBy: 'CENTRAL',
                    createdAt: now
                });
            }
        }

        const mergedNotes = [trip.notes, notes ? String(notes).trim() : ''].filter(Boolean).join(' | ');
        this.db.prepare(`
            UPDATE trips
            SET status = 'CLOSED', closed_at = ?, settlement_diff = ?, notes = ?
            WHERE trip_id = ?
        `).run(now, settlementDiff, mergedNotes, tripId);

        return {
            trip: this.mapTrip(this.db.prepare('SELECT * FROM trips WHERE trip_id = ?').get(tripId)),
            summary: this.getDriverSummary(trip.driver_id)
        };
    }

    recordMovement({
        movementId,
        clientTempId,
        tripId,
        driverId,
        driverName,
        type,
        category = 'Otros',
        amount,
        description = '',
        receiptFilename = '',
        createdBy = 'DRIVER',
        createdAt
    }) {
        if (!driverId) throw new Error('driverId requerido');
        const cleanType = String(type || '').toUpperCase();
        if (cleanType !== 'INCOME' && cleanType !== 'EXPENSE') {
            throw new Error('Tipo inválido (INCOME o EXPENSE)');
        }
        const numericAmount = Number(amount);
        if (!Number.isFinite(numericAmount) || numericAmount <= 0) {
            throw new Error('El monto debe ser mayor a 0');
        }

        this.ensureDriverExists(driverId, driverName);

        if (clientTempId) {
            const dup = this.db.prepare('SELECT * FROM movements WHERE client_temp_id = ?').get(String(clientTempId));
            if (dup) {
                return {
                    movement: this.mapMovement(dup),
                    summary: this.getDriverSummary(dup.driver_id),
                    deduplicated: true
                };
            }
        }

        let resolvedTripId = tripId ? String(tripId) : '';
        if (!resolvedTripId) {
            const active = this.db.prepare(`
                SELECT trip_id FROM trips
                WHERE driver_id = ? AND status = 'ACTIVE'
                ORDER BY created_at DESC LIMIT 1
            `).get(driverId);
            if (active) resolvedTripId = active.trip_id;
        }

        const id = movementId || this.newId('mov');
        const ts = Number(createdAt) || Date.now();
        const tempId = clientTempId ? String(clientTempId) : id;
        const cleanCreator = String(createdBy || 'DRIVER').toUpperCase() === 'CENTRAL' ? 'CENTRAL' : 'DRIVER';

        this.db.prepare(`
            INSERT INTO movements (
                movement_id, client_temp_id, trip_id, driver_id, type,
                category, amount, description, receipt_filename, created_by, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        `).run(
            id,
            tempId,
            resolvedTripId || null,
            driverId,
            cleanType,
            String(category || (cleanType === 'INCOME' ? 'Ingreso' : 'Otros')).trim(),
            numericAmount,
            String(description || '').trim(),
            String(receiptFilename || '').trim(),
            cleanCreator,
            ts
        );

        const row = this.db.prepare('SELECT * FROM movements WHERE movement_id = ?').get(id);
        return {
            movement: this.mapMovement(row),
            summary: this.getDriverSummary(driverId),
            deduplicated: false
        };
    }

    getDriverSummary(driverId) {
        if (!driverId) {
            return {
                driverId: '',
                cashOnBoard: 0,
                tripSpent: 0,
                totalIncome: 0,
                totalExpense: 0,
                activeTrip: null
            };
        }

        const totals = this.db.prepare(`
            SELECT
                COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0) AS totalIncome,
                COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS totalExpense
            FROM movements
            WHERE driver_id = ?
        `).get(driverId);

        const activeTripRow = this.db.prepare(`
            SELECT * FROM trips
            WHERE driver_id = ? AND status = 'ACTIVE'
            ORDER BY created_at DESC LIMIT 1
        `).get(driverId);

        let tripSpent = 0;
        if (activeTripRow) {
            const tripTotals = this.db.prepare(`
                SELECT COALESCE(SUM(amount), 0) AS spent
                FROM movements
                WHERE driver_id = ? AND trip_id = ? AND type = 'EXPENSE' AND category != 'Liquidación Central'
            `).get(driverId, activeTripRow.trip_id);
            tripSpent = Number(tripTotals?.spent || 0);
        } else {
            tripSpent = Number(totals?.totalExpense || 0);
        }

        const totalIncome = Number(totals?.totalIncome || 0);
        const totalExpense = Number(totals?.totalExpense || 0);

        return {
            driverId,
            cashOnBoard: totalIncome - totalExpense,
            tripSpent,
            totalIncome,
            totalExpense,
            activeTrip: activeTripRow ? this.mapTrip(activeTripRow) : null
        };
    }

    getTrips({ driverId = '', status = '' } = {}) {
        const clauses = [];
        const params = [];
        if (driverId) {
            clauses.push('t.driver_id = ?');
            params.push(driverId);
        }
        if (status) {
            clauses.push('t.status = ?');
            params.push(String(status).toUpperCase());
        }
        const whereSql = clauses.length ? `WHERE ${clauses.join(' AND ')}` : '';
        const rows = this.db.prepare(`
            SELECT t.*, d.name AS driver_name, d.plate AS driver_plate, d.pin AS driver_pin,
                   COALESCE((SELECT SUM(m.amount) FROM movements m WHERE m.trip_id = t.trip_id AND m.type = 'EXPENSE' AND m.category != 'Liquidación Central'), 0) AS trip_spent
            FROM trips t
            LEFT JOIN drivers d ON d.driver_id = t.driver_id
            ${whereSql}
            ORDER BY CASE t.status WHEN 'ACTIVE' THEN 0 WHEN 'SCHEDULED' THEN 1 ELSE 2 END, t.created_at DESC
        `).all(...params);

        return rows.map((r) => ({
            ...this.mapTrip(r),
            driverName: r.driver_name || r.driver_id,
            driverPlate: r.driver_plate || '',
            driverPin: r.driver_pin || '',
            tripSpent: Number(r.trip_spent || 0)
        }));
    }

    getMovementsPaginated({ driverId = '', tripId = '', type = 'ALL', page = 1, limit = 10 } = {}) {
        const safeLimit = Math.max(1, Math.min(Number(limit) || 10, 100));
        const safePage = Math.max(1, Number(page) || 1);

        const clauses = [];
        const params = [];
        if (driverId) {
            clauses.push('m.driver_id = ?');
            params.push(driverId);
        }
        if (tripId) {
            clauses.push('m.trip_id = ?');
            params.push(tripId);
        }
        const upperType = String(type || 'ALL').toUpperCase();
        if (upperType === 'INCOME' || upperType === 'EXPENSE') {
            clauses.push('m.type = ?');
            params.push(upperType);
        }

        const whereSql = clauses.length ? `WHERE ${clauses.join(' AND ')}` : '';
        const countRow = this.db.prepare(`SELECT COUNT(*) AS cnt FROM movements m ${whereSql}`).get(...params);
        const total = Number(countRow?.cnt || 0);
        const totalPages = Math.max(1, Math.ceil(total / safeLimit));
        const clampedPage = Math.min(safePage, totalPages);
        const offset = (clampedPage - 1) * safeLimit;

        const rows = this.db.prepare(`
            SELECT m.*, d.name AS driver_name, d.plate AS driver_plate, d.pin AS driver_pin,
                   t.origin AS trip_origin, t.destination AS trip_destination
            FROM movements m
            LEFT JOIN drivers d ON d.driver_id = m.driver_id
            LEFT JOIN trips t ON t.trip_id = m.trip_id
            ${whereSql}
            ORDER BY m.created_at DESC, m.rowid DESC
            LIMIT ? OFFSET ?
        `).all(...params, safeLimit, offset);

        return {
            items: rows.map((r) => ({
                ...this.mapMovement(r),
                driverName: r.driver_name || r.driver_id,
                driverPlate: r.driver_plate || '',
                driverPin: r.driver_pin || '',
                tripRoute: r.trip_origin && r.trip_destination ? `${r.trip_origin} → ${r.trip_destination}` : ''
            })),
            page: clampedPage,
            limit: safeLimit,
            total,
            totalPages
        };
    }

    getFleetAccounts() {
        const drivers = this.db.prepare("SELECT * FROM drivers WHERE driver_id NOT LIKE 'central_%' ORDER BY updated_at DESC").all();
        return drivers.map((d) => {
            const summary = this.getDriverSummary(d.driver_id);
            const stats = this.db.prepare(`
                SELECT COUNT(*) AS movementsCount, MAX(created_at) AS lastMovementAt
                FROM movements WHERE driver_id = ?
            `).get(d.driver_id);
            const scheduled = this.db.prepare(`
                SELECT COUNT(*) AS cnt FROM trips WHERE driver_id = ? AND status = 'SCHEDULED'
            `).get(d.driver_id);

            return {
                driverId: d.driver_id,
                name: d.name,
                plate: d.plate || '',
                pin: d.pin || '',
                avatarId: d.avatar_id || 'triangle',
                updatedAt: d.updated_at,
                ...summary,
                movementsCount: Number(stats?.movementsCount || 0),
                lastMovementAt: stats?.lastMovementAt || null,
                scheduledTripsCount: Number(scheduled?.cnt || 0)
            };
        });
    }

    getDriverAnalytics({ driverId = '', fromDate = '', toDate = '' } = {}) {
        const clauses = ["m.category != 'Liquidación Central'"];
        const params = [];

        if (driverId) {
            clauses.push('m.driver_id = ?');
            params.push(driverId);
        }
        const fromMs = fromDate ? Date.parse(fromDate) : null;
        const toMs = toDate ? Date.parse(toDate) + 86399999 : null;
        if (fromMs && !Number.isNaN(fromMs)) {
            clauses.push('m.created_at >= ?');
            params.push(fromMs);
        }
        if (toMs && !Number.isNaN(toMs)) {
            clauses.push('m.created_at <= ?');
            params.push(toMs);
        }

        const whereSql = clauses.length ? `WHERE ${clauses.join(' AND ')}` : '';
        const rows = this.db.prepare(`
            SELECT m.*, d.name AS driver_name, d.plate AS driver_plate, d.pin AS driver_pin, d.avatar_id AS driver_avatar
            FROM movements m
            LEFT JOIN drivers d ON d.driver_id = m.driver_id
            ${whereSql}
            ORDER BY m.created_at ASC, m.rowid ASC
        `).all(...params);

        let driver = null;
        if (driverId) {
            const d = this.db.prepare('SELECT * FROM drivers WHERE driver_id = ?').get(driverId);
            if (d) {
                driver = {
                    driverId: d.driver_id,
                    name: d.name,
                    plate: d.plate || '',
                    pin: d.pin || '',
                    avatarId: d.avatar_id || 'triangle'
                };
            }
        }

        let totalIncome = 0;
        let totalExpense = 0;
        let expenseCount = 0;
        const categoryMap = new Map();
        const dailyMap = new Map();

        for (const r of rows) {
            const amount = Number(r.amount || 0);
            if (r.type === 'INCOME') {
                totalIncome += amount;
                continue;
            }
            if (r.type !== 'EXPENSE') continue;

            totalExpense += amount;
            expenseCount++;

            const cat = r.category || 'Otros';
            const catEntry = categoryMap.get(cat) || { category: cat, total: 0, count: 0 };
            catEntry.total += amount;
            catEntry.count += 1;
            categoryMap.set(cat, catEntry);

            const dt = new Date(Number(r.created_at));
            const dateKey = `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, '0')}-${String(dt.getDate()).padStart(2, '0')}`;
            const dayMidMs = new Date(dt.getFullYear(), dt.getMonth(), dt.getDate(), 12, 0, 0).getTime();
            const bucket = dailyMap.get(dateKey) || {
                dateKey,
                timestamp: dayMidMs,
                totalExpense: 0,
                count: 0,
                items: []
            };
            bucket.totalExpense += amount;
            bucket.count += 1;
            bucket.items.push({
                movementId: r.movement_id,
                category: cat,
                amount,
                description: r.description || '',
                driverName: r.driver_name || r.driver_id,
                createdAt: Number(r.created_at)
            });
            dailyMap.set(dateKey, bucket);
        }

        const categories = Array.from(categoryMap.values())
            .sort((a, b) => b.total - a.total)
            .map((c) => ({
                ...c,
                share: totalExpense > 0 ? c.total / totalExpense : 0
            }));

        const dailySeries = Array.from(dailyMap.values()).sort((a, b) => a.timestamp - b.timestamp);
        const avgDailyExpense = dailySeries.length > 0
            ? dailySeries.reduce((sum, d) => sum + d.totalExpense, 0) / dailySeries.length
            : 0;

        // Expected corridor band around moving average (+/- 35%, min floor) for out-of-band D3 anomaly rendering
        const timeSeries = dailySeries.map((d, idx) => {
            const windowStart = Math.max(0, idx - 2);
            const slice = dailySeries.slice(windowStart, idx + 1);
            const baseline = slice.reduce((acc, item) => acc + item.totalExpense, 0) / slice.length;
            const ref = idx === 0 ? avgDailyExpense : baseline;
            return {
                ...d,
                expectedLower: Math.max(0, Math.round(ref * 0.55)),
                expectedUpper: Math.round(Math.max(ref * 1.35, avgDailyExpense * 1.25))
            };
        });

        const expenses = rows
            .filter((r) => r.type === 'EXPENSE')
            .map((r) => ({
                movementId: r.movement_id,
                driverId: r.driver_id,
                driverName: r.driver_name || r.driver_id,
                category: r.category || 'Otros',
                amount: Number(r.amount || 0),
                description: r.description || '',
                createdAt: Number(r.created_at)
            }));

        return {
            driver,
            totals: {
                totalExpense,
                totalIncome,
                expenseCount,
                categoriesCount: categories.length,
                avgDailyExpense
            },
            categories,
            timeSeries,
            expenses
        };
    }

    exportGoogleSheets({ driverId = '', tripId = '', fromDate = '', toDate = '', format = 'csv', baseUrl = '' } = {}) {
        const rows = this.db.prepare(`
            SELECT m.*, d.name AS driver_name, d.plate AS driver_plate, d.pin AS driver_pin,
                   t.origin AS trip_origin, t.destination AS trip_destination
            FROM movements m
            LEFT JOIN drivers d ON d.driver_id = m.driver_id
            LEFT JOIN trips t ON t.trip_id = m.trip_id
            ORDER BY m.driver_id ASC, m.created_at ASC, m.rowid ASC
        `).all();

        const runningBalance = new Map();
        const enriched = rows.map((r) => {
            const prev = runningBalance.get(r.driver_id) || 0;
            const delta = r.type === 'INCOME' ? Number(r.amount) : -Number(r.amount);
            const next = prev + delta;
            runningBalance.set(r.driver_id, next);
            return { ...r, runningCashOnBoard: next };
        });

        const fromMs = fromDate ? Date.parse(fromDate) : null;
        const toMs = toDate ? Date.parse(toDate) + 86399999 : null;

        const filtered = enriched.filter((r) => {
            if (driverId && r.driver_id !== driverId) return false;
            if (tripId && r.trip_id !== tripId) return false;
            if (fromMs && !Number.isNaN(fromMs) && r.created_at < fromMs) return false;
            if (toMs && !Number.isNaN(toMs) && r.created_at > toMs) return false;
            return true;
        });

        filtered.sort((a, b) => b.created_at - a.created_at);

        const isTsv = String(format).toLowerCase() === 'tsv';
        const sep = isTsv ? '\t' : ',';
        const escapeCell = (val) => {
            const s = String(val ?? '');
            if (isTsv) return s.replace(/[\t\r\n]+/g, ' ');
            if (/[",\r\n]/.test(s)) return `"${s.replace(/"/g, '""')}"`;
            return s;
        };

        const headers = [
            'Fecha',
            'Conductor',
            'Placa/PIN',
            'Viaje',
            'Tipo',
            'Categoría',
            'Descripción',
            'Monto COP',
            'Dinero a bordo acumulado',
            'Soporte Factura URL'
        ];

        const lines = [headers.map(escapeCell).join(sep)];
        const cleanBase = baseUrl ? baseUrl.replace(/\/$/, '') : '';

        for (const r of filtered) {
            const isoDate = new Date(r.created_at).toISOString().replace('T', ' ').slice(0, 19);
            const idBadge = r.driver_plate || (r.driver_pin ? `PIN ${r.driver_pin}` : r.driver_id);
            const route = r.trip_origin && r.trip_destination ? `${r.trip_origin} -> ${r.trip_destination}` : 'Sin viaje';
            const tipo = r.type === 'INCOME' ? 'INGRESO' : 'GASTO';
            const receiptUrl = r.receipt_filename
                ? (cleanBase ? `${cleanBase}/api/receipts/${r.receipt_filename}` : `/api/receipts/${r.receipt_filename}`)
                : '';

            lines.push([
                isoDate,
                r.driver_name || r.driver_id,
                idBadge,
                route,
                tipo,
                r.category,
                r.description,
                Math.round(Number(r.amount)),
                Math.round(Number(r.runningCashOnBoard)),
                receiptUrl
            ].map(escapeCell).join(sep));
        }

        const content = (isTsv ? '' : '\uFEFF') + lines.join('\r\n');
        return {
            content,
            rowCount: filtered.length,
            mimeType: isTsv ? 'text/tab-separated-values; charset=utf-8' : 'text/csv; charset=utf-8',
            filename: `convoy_reporte_${new Date().toISOString().slice(0, 10)}.${isTsv ? 'tsv' : 'csv'}`
        };
    }

    mapTrip(r) {
        return {
            tripId: r.trip_id,
            driverId: r.driver_id,
            origin: r.origin,
            destination: r.destination,
            clientName: r.client_name || '',
            freightTotal: Number(r.freight_total || 0),
            advanceAmount: Number(r.advance_amount || 0),
            centralTransferAmount: Number(r.central_transfer_amount || 0),
            status: r.status,
            settlementDiff: Number(r.settlement_diff || 0),
            notes: r.notes || '',
            createdAt: r.created_at,
            closedAt: r.closed_at || null
        };
    }

    mapMovement(r) {
        return {
            movementId: r.movement_id,
            clientTempId: r.client_temp_id,
            tripId: r.trip_id || '',
            driverId: r.driver_id,
            type: r.type,
            category: r.category,
            amount: Number(r.amount),
            description: r.description || '',
            receiptFilename: r.receipt_filename || '',
            receiptUrl: r.receipt_filename ? `/api/receipts/${r.receipt_filename}` : '',
            createdBy: r.created_by,
            createdAt: r.created_at
        };
    }
}

module.exports = AccountingService;
