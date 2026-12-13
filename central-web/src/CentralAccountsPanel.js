import { renderVehicleAvatarSvg } from './ConvoySvgIcons.js';
import { ExpenseTimeChart, CategoryDonutChart } from './charts/DriverExpenseCharts.js';
import { getApiUrl } from './config.js';

/**
 * CentralAccountsPanel.js
 * Administrador de flota, cajas de vehículos, gráficas D3 v7, facturas con foto y Google Sheets.
 */
export class CentralAccountsPanel {
    constructor(showToast) {
        this.showToast = showToast;
        this.isOpen = false;
        this.activeTab = 'fleet';
        this.detailFromFleet = false;
        this.fleet = [];
        this.trips = [];
        this.selectedChartDriverId = '';
        this.movementsPage = { items: [], page: 1, totalPages: 1, total: 0 };
        this.filters = {
            driverId: '',
            type: 'ALL',
            from: '',
            to: '',
            page: 1
        };
    }

    init() {
        this.panelEl = document.getElementById('accounts-panel');
        this.btnToggle = document.getElementById('btn-accounts');
        this.btnBack = document.getElementById('accounts-back');
        this.btnClose = document.getElementById('accounts-close');
        this.btnRefresh = document.getElementById('accounts-refresh');

        if (!this.panelEl || !this.btnToggle) return;

        this.timeChart = new ExpenseTimeChart(document.getElementById('chart-expense-time'));
        this.donutChart = new CategoryDonutChart(
            document.getElementById('chart-category-donut'),
            document.getElementById('chart-category-legend')
        );

        this.btnToggle.addEventListener('click', () => this.toggle());
        this.btnBack?.addEventListener('click', () => this.backToFleetList());
        this.btnClose?.addEventListener('click', () => this.handleCloseClick());
        this.btnRefresh?.addEventListener('click', () => this.refreshAll());

        document.getElementById('tab-btn-fleet')?.addEventListener('click', () => {
            this.detailFromFleet = false;
            this.switchTab('fleet');
        });
        document.getElementById('tab-btn-analytics')?.addEventListener('click', () => {
            this.detailFromFleet = false;
            this.switchTab('analytics');
        });
        document.getElementById('tab-btn-movements')?.addEventListener('click', () => {
            this.detailFromFleet = false;
            this.switchTab('movements');
        });

        document.getElementById('filter-driver')?.addEventListener('change', (e) => {
            this.filters.driverId = e.target.value;
            this.filters.page = 1;
            this.loadMovements();
        });
        document.getElementById('filter-type')?.addEventListener('change', (e) => {
            this.filters.type = e.target.value;
            this.filters.page = 1;
            this.loadMovements();
        });
        document.getElementById('filter-from')?.addEventListener('change', (e) => {
            this.filters.from = e.target.value;
        });
        document.getElementById('filter-to')?.addEventListener('change', (e) => {
            this.filters.to = e.target.value;
        });

        document.getElementById('btn-export-csv')?.addEventListener('click', () => this.downloadCsv());
        document.getElementById('btn-copy-tsv')?.addEventListener('click', () => this.copyTsvForSheets());

        document.getElementById('btn-new-trip-global')?.addEventListener('click', () => this.openTripModal());
        document.getElementById('action-modal-close')?.addEventListener('click', () => this.closeActionModal());
        document.getElementById('receipt-modal-close')?.addEventListener('click', () => this.closeReceiptModal());
        document.getElementById('action-modal')?.addEventListener('click', (e) => {
            if (e.target.id === 'action-modal') this.closeActionModal();
        });
        document.getElementById('receipt-modal')?.addEventListener('click', (e) => {
            if (e.target.id === 'receipt-modal') this.closeReceiptModal();
        });
        window.addEventListener('keydown', (e) => {
            if (e.key !== 'Escape') return;
            if (document.getElementById('receipt-modal')?.classList.contains('visible')) {
                this.closeReceiptModal();
            } else if (document.getElementById('action-modal')?.classList.contains('visible')) {
                this.closeActionModal();
            } else if (this.isOpen) {
                this.handleCloseClick();
            }
        });
    }

    toggle() {
        if (this.isOpen) this.close();
        else this.open();
    }

    open() {
        this.isOpen = true;
        this.detailFromFleet = false;
        this.switchTab('fleet');
        this.panelEl?.classList.add('open');
        this.refreshAll();
    }

    backToFleetList() {
        this.detailFromFleet = false;
        this.filters.driverId = '';
        this.filters.page = 1;
        this.populateDriverFilter();
        this.switchTab('fleet');
    }

    handleCloseClick() {
        if (this.detailFromFleet && this.activeTab !== 'fleet') {
            this.backToFleetList();
            return;
        }
        this.close();
    }

    close() {
        this.isOpen = false;
        this.detailFromFleet = false;
        this.filters.driverId = '';
        this.filters.page = 1;
        this.panelEl?.classList.remove('open');
        this.switchTab('fleet');
    }

    switchTab(tab) {
        this.activeTab = tab;
        document.getElementById('tab-btn-fleet')?.classList.toggle('active', tab === 'fleet');
        document.getElementById('tab-btn-analytics')?.classList.toggle('active', tab === 'analytics');
        document.getElementById('tab-btn-movements')?.classList.toggle('active', tab === 'movements');
        document.getElementById('tab-fleet')?.classList.toggle('active', tab === 'fleet');
        document.getElementById('tab-analytics')?.classList.toggle('active', tab === 'analytics');
        document.getElementById('tab-movements')?.classList.toggle('active', tab === 'movements');

        if (this.btnBack) {
            this.btnBack.style.display = tab !== 'fleet' ? 'inline-flex' : 'none';
        }
        if (this.btnClose) {
            this.btnClose.title = (this.detailFromFleet && tab !== 'fleet')
                ? 'Volver a Flota y cajas'
                : 'Cerrar al mapa';
        }

        if (tab === 'movements') {
            this.loadMovements();
        } else if (tab === 'analytics') {
            this.renderAnalyticsDriverPills();
            this.loadAnalytics();
        }
    }

    async refreshAll() {
        await Promise.all([this.loadFleet(), this.loadTrips(), this.loadMovements()]);
        if (this.activeTab === 'analytics') {
            this.renderAnalyticsDriverPills();
            await this.loadAnalytics();
        }
    }

    onLiveCashUpdate() {
        if (this.isOpen) {
            this.refreshAll();
        }
    }

    async loadFleet() {
        try {
            const res = await fetch(getApiUrl('/api/central/fleet'));
            const data = await res.json();
            this.fleet = Array.isArray(data.fleet) ? data.fleet : [];
            this.renderKpis();
            this.renderFleet();
            this.populateDriverFilter();
        } catch (e) {
            console.error('[CentralAccounts] Failed to load fleet', e);
        }
    }

    async loadTrips() {
        try {
            const res = await fetch(getApiUrl('/api/trips'));
            const data = await res.json();
            this.trips = Array.isArray(data.trips) ? data.trips : [];
        } catch (e) {
            console.error('[CentralAccounts] Failed to load trips', e);
        }
    }

    async loadMovements() {
        try {
            const q = new URLSearchParams({
                driverId: this.filters.driverId,
                type: this.filters.type,
                page: String(this.filters.page),
                limit: '10'
            });
            const res = await fetch(getApiUrl(`/api/movements?${q.toString()}`));
            this.movementsPage = await res.json();
            this.renderMovements();
        } catch (e) {
            console.error('[CentralAccounts] Failed to load movements', e);
        }
    }

    renderKpis() {
        const totalCash = this.fleet.reduce((acc, d) => acc + (d.cashOnBoard || 0), 0);
        const totalSpent = this.fleet.reduce((acc, d) => acc + (d.tripSpent || 0), 0);
        const totalMovs = this.fleet.reduce((acc, d) => acc + (d.movementsCount || 0), 0);

        this.setText('kpi-total-cash', this.formatCop(totalCash));
        this.setText('kpi-total-spent', this.formatCop(totalSpent));
        this.setText('kpi-drivers-count', String(this.fleet.length));
        this.setText('kpi-movements-count', String(totalMovs));
    }

    populateDriverFilter() {
        const sel = document.getElementById('filter-driver');
        if (!sel) return;
        const current = this.filters.driverId;
        const options = ['<option value="">Todos los conductores</option>'];
        for (const d of this.fleet) {
            const badge = d.plate || (d.pin ? `PIN ${d.pin}` : d.driverId);
            const selected = d.driverId === current ? 'selected' : '';
            options.push(`<option value="${this.esc(d.driverId)}" ${selected}>${this.esc(d.name)} (${this.esc(badge)})</option>`);
        }
        sel.innerHTML = options.join('');
    }

    renderFleet() {
        const tbody = document.getElementById('fleet-table-body');
        if (!tbody) return;
        if (!this.fleet.length) {
            tbody.innerHTML = `
                <tr>
                    <td colspan="6" class="empty-cell">
                        Aún no hay tractomulas registradas en caja. Conecta un conductor o programa un viaje.
                    </td>
                </tr>`;
            return;
        }

        tbody.innerHTML = this.fleet.map((d) => {
            const idBadge = d.plate || (d.pin ? `PIN ${d.pin}` : d.driverId);
            const tripLabel = d.activeTrip
                ? `<span class="trip-tag active">${this.esc(d.activeTrip.origin)} → ${this.esc(d.activeTrip.destination)}</span>`
                : `<span class="trip-tag idle">Sin viaje activo</span>`;
            const onlineDot = d.online
                ? '<span class="online-badge on">EN RUTA</span>'
                : '<span class="online-badge off">OFFLINE</span>';

            return `
                <tr>
                    <td>
                        <div class="driver-row-head">
                            <div class="driver-avatar-slot">${renderVehicleAvatarSvg(d.avatarId, 34)}</div>
                            <div class="driver-cell">
                                <strong>${this.esc(d.name)}</strong> ${onlineDot}
                                <div class="sub-id">${this.esc(idBadge)} • ${d.movementsCount} movs</div>
                            </div>
                        </div>
                    </td>
                    <td>${tripLabel}</td>
                    <td class="num-col ${d.cashOnBoard < 0 ? 'neg-val' : 'pos-val'}">${this.formatCop(d.cashOnBoard)}</td>
                    <td class="num-col">${this.formatCop(d.tripSpent)}</td>
                    <td>
                        <div class="row-actions">
                            <button class="mini-btn cyan" data-action="topup" data-driver="${this.esc(d.driverId)}">+ Girar</button>
                            <button class="mini-btn" data-action="trip" data-driver="${this.esc(d.driverId)}">+ Viaje</button>
                            ${d.activeTrip ? `<button class="mini-btn amber" data-action="close-trip" data-trip="${this.esc(d.activeTrip.tripId)}" data-driver="${this.esc(d.driverId)}">Liquidar</button>` : ''}
                            <button class="mini-btn ghost" data-action="charts" data-driver="${this.esc(d.driverId)}">Gráficas</button>
                            <button class="mini-btn ghost" data-action="ledger" data-driver="${this.esc(d.driverId)}">Ver caja</button>
                        </div>
                    </td>
                </tr>
            `;
        }).join('');

        tbody.querySelectorAll('button[data-action]').forEach((btn) => {
            btn.addEventListener('click', () => {
                const action = btn.dataset.action;
                const driverId = btn.dataset.driver;
                const driver = this.fleet.find((x) => x.driverId === driverId);
                if (action === 'topup') this.openTopUpModal(driver);
                else if (action === 'trip') this.openTripModal(driverId);
                else if (action === 'close-trip') this.openCloseTripModal(driver);
                else if (action === 'charts') {
                    this.detailFromFleet = true;
                    this.selectedChartDriverId = driverId;
                    this.switchTab('analytics');
                }
                else if (action === 'ledger') {
                    this.detailFromFleet = true;
                    this.filters.driverId = driverId;
                    this.filters.page = 1;
                    this.populateDriverFilter();
                    this.switchTab('movements');
                }
            });
        });
    }

    renderAnalyticsDriverPills() {
        const container = document.getElementById('analytics-driver-pills');
        if (!container) return;

        const pills = [
            `<button type="button" class="driver-pill ${this.selectedChartDriverId === '' ? 'active' : ''}" data-driver-id="">
                <span>Toda la flota (${this.fleet.length})</span>
            </button>`
        ];

        for (const d of this.fleet) {
            const active = this.selectedChartDriverId === d.driverId ? 'active' : '';
            const badge = d.plate || (d.pin ? `PIN ${d.pin}` : '');
            pills.push(`
                <button type="button" class="driver-pill ${active}" data-driver-id="${this.esc(d.driverId)}">
                    <span class="pill-avatar">${renderVehicleAvatarSvg(d.avatarId, 20)}</span>
                    <span>${this.esc(d.name)}${badge ? ` • ${this.esc(badge)}` : ''}</span>
                </button>
            `);
        }

        container.innerHTML = pills.join('');
        container.querySelectorAll('.driver-pill').forEach((btn) => {
            btn.addEventListener('click', () => {
                this.selectedChartDriverId = btn.dataset.driverId || '';
                this.renderAnalyticsDriverPills();
                this.loadAnalytics();
            });
        });
    }

    async loadAnalytics() {
        try {
            const q = new URLSearchParams();
            if (this.selectedChartDriverId) q.set('driverId', this.selectedChartDriverId);
            const res = await fetch(getApiUrl(`/api/central/analytics?${q.toString()}`));
            const analytics = await res.json();

            const driverName = analytics.driver?.name || 'Toda la flota';
            this.setText('analytics-time-sub', `${driverName} • Serie temporal (D3 v7)`);
            this.setText('analytics-time-badge', this.formatCop(analytics.totals?.totalExpense || 0));
            this.setText('analytics-donut-sub', `Distribución por categoría • ${driverName}`);
            this.setText('analytics-donut-badge', `${analytics.totals?.expenseCount || 0} gastos`);

            this.timeChart?.update(analytics);
            this.donutChart?.update(analytics);
        } catch (e) {
            console.error('[CentralAccounts] Failed to load analytics', e);
        }
    }

    renderMovements() {
        const tbody = document.getElementById('movements-table-body');
        if (!tbody) return;
        const { items = [], page = 1, totalPages = 1, total = 0 } = this.movementsPage;

        this.setText('movements-page-info', `Página ${page} de ${totalPages} (${total} registros)`);

        if (!items.length) {
            tbody.innerHTML = '<tr><td colspan="7" class="empty-cell">No hay movimientos para este filtro.</td></tr>';
            this.renderPagination(page, totalPages);
            return;
        }

        tbody.innerHTML = items.map((m) => {
            const isIncome = m.type === 'INCOME';
            const idBadge = m.driverPlate || (m.driverPin ? `PIN ${m.driverPin}` : m.driverId);
            const receiptCell = m.receiptUrl
                ? `<button class="mini-btn cyan" data-receipt="${this.esc(m.receiptUrl)}" data-title="${this.esc(m.category)} - ${this.formatCop(m.amount)}">Ver factura</button>`
                : '<span class="muted-txt">Sin foto</span>';

            return `
                <tr>
                    <td class="nowrap">${this.formatDate(m.createdAt)}</td>
                    <td>
                        <strong>${this.esc(m.driverName || m.driverId)}</strong>
                        <div class="sub-id">${this.esc(idBadge)}</div>
                    </td>
                    <td>${this.esc(m.tripRoute || 'General')}</td>
                    <td><span class="type-pill ${isIncome ? 'inc' : 'exp'}">${isIncome ? 'INGRESO' : 'GASTO'}</span></td>
                    <td>
                        <strong>${this.esc(m.category)}</strong>
                        <div class="sub-id">${this.esc(m.description)}</div>
                    </td>
                    <td class="num-col ${isIncome ? 'pos-val' : 'warn-val'}">${isIncome ? '+' : '-'}${this.formatCop(m.amount)}</td>
                    <td>${receiptCell}</td>
                </tr>
            `;
        }).join('');

        tbody.querySelectorAll('button[data-receipt]').forEach((btn) => {
            btn.addEventListener('click', () => {
                this.openReceiptModal(btn.dataset.receipt, btn.dataset.title);
            });
        });

        this.renderPagination(page, totalPages);
    }

    renderPagination(page, totalPages) {
        const container = document.getElementById('movements-pagination');
        if (!container) return;
        container.innerHTML = `
            <button id="mov-prev-btn" class="mini-btn" ${page <= 1 ? 'disabled' : ''}>◀ Anterior</button>
            <span class="page-lbl">${page} / ${totalPages}</span>
            <button id="mov-next-btn" class="mini-btn" ${page >= totalPages ? 'disabled' : ''}>Siguiente ▶</button>
        `;
        document.getElementById('mov-prev-btn')?.addEventListener('click', () => {
            if (this.filters.page > 1) {
                this.filters.page -= 1;
                this.loadMovements();
            }
        });
        document.getElementById('mov-next-btn')?.addEventListener('click', () => {
            if (this.filters.page < totalPages) {
                this.filters.page += 1;
                this.loadMovements();
            }
        });
    }

    buildExportUrl(format) {
        const q = new URLSearchParams({ format });
        if (this.filters.driverId) q.set('driverId', this.filters.driverId);
        if (this.filters.from) q.set('from', this.filters.from);
        if (this.filters.to) q.set('to', this.filters.to);
        return getApiUrl(`/api/central/export?${q.toString()}`);
    }

    downloadCsv() {
        window.location.href = this.buildExportUrl('csv');
        this.showToast('📥 Descargando reporte CSV para Google Sheets...');
    }

    async copyTsvForSheets() {
        try {
            const res = await fetch(`${this.buildExportUrl('tsv')}&preview=1`);
            const text = await res.text();
            await navigator.clipboard.writeText(text);
            this.showToast('📋 Tabla TSV copiada: pega directamente (Ctrl+V) en Google Sheets');
        } catch (e) {
            this.showToast('⚠️ No se pudo copiar automáticamente; usa Descargar CSV');
        }
    }

    openTopUpModal(driver) {
        if (!driver) return;
        this.showActionModal(
            `Girar dinero a ${driver.name}`,
            `
            <p class="modal-note">Caja actual: <strong>${this.formatCop(driver.cashOnBoard)}</strong></p>
            <div class="form-group">
                <label>Monto del giro (COP)</label>
                <input type="number" id="act-topup-amount" required min="1000" step="1000" placeholder="ej. 1500000">
            </div>
            <div class="form-group">
                <label>Nota / Referencia bancaria</label>
                <input type="text" id="act-topup-desc" placeholder="ej. Giro Nequi / Bancolombia para combustible">
            </div>
            <div class="modal-actions">
                <button type="submit" class="btn-primary">Confirmar giro</button>
            </div>
            `,
            async () => {
                const amount = Number(document.getElementById('act-topup-amount').value);
                const description = document.getElementById('act-topup-desc').value.trim() || 'Giro de Central';
                await this.postJson(getApiUrl('/api/movements'), {
                    driverId: driver.driverId,
                    driverName: driver.name,
                    type: 'INCOME',
                    category: 'Giro Central',
                    amount,
                    description,
                    createdBy: 'CENTRAL'
                });
                this.showToast(`💸 Giro de ${this.formatCop(amount)} enviado a ${driver.name}`);
            }
        );
    }

    openTripModal(preselectedDriverId = '') {
        const driverOptions = this.fleet.map((d) => {
            const sel = d.driverId === preselectedDriverId ? 'selected' : '';
            const badge = d.plate || d.pin || d.driverId;
            return `<option value="${this.esc(d.driverId)}" ${sel}>${this.esc(d.name)} (${this.esc(badge)})</option>`;
        }).join('');

        this.showActionModal(
            'Programar / Iniciar viaje',
            `
            <div class="form-group">
                <label>Conductor / Vehículo</label>
                ${driverOptions
                    ? `<select id="act-trip-driver">${driverOptions}</select>`
                    : `<input type="text" id="act-trip-driver" required placeholder="plate_WXY123 o pin_4521">`
                }
            </div>
            <div class="form-grid-2">
                <div class="form-group">
                    <label>Origen</label>
                    <input type="text" id="act-trip-origin" required placeholder="Bogotá">
                </div>
                <div class="form-group">
                    <label>Destino</label>
                    <input type="text" id="act-trip-dest" required placeholder="Buenaventura">
                </div>
            </div>
            <div class="form-group">
                <label>Cliente</label>
                <input type="text" id="act-trip-client" placeholder="Nombre del cliente">
            </div>
            <div class="form-grid-2">
                <div class="form-group">
                    <label>Valor total del flete (COP)</label>
                    <input type="number" id="act-trip-freight" min="0" step="1000" value="0">
                </div>
                <div class="form-group">
                    <label>Anticipo al conductor (COP)</label>
                    <input type="number" id="act-trip-advance" min="0" step="1000" value="0">
                </div>
            </div>
            <div class="form-group">
                <label>Estado</label>
                <select id="act-trip-status">
                    <option value="ACTIVE">Iniciar viaje ahora</option>
                    <option value="SCHEDULED">Dejar programado</option>
                </select>
            </div>
            <div class="modal-actions">
                <button type="submit" class="btn-primary">Guardar viaje</button>
            </div>
            `,
            async () => {
                const driverId = document.getElementById('act-trip-driver').value.trim();
                const driver = this.fleet.find((x) => x.driverId === driverId);
                await this.postJson(getApiUrl('/api/trips'), {
                    driverId,
                    driverName: driver?.name || driverId,
                    origin: document.getElementById('act-trip-origin').value.trim(),
                    destination: document.getElementById('act-trip-dest').value.trim(),
                    clientName: document.getElementById('act-trip-client').value.trim(),
                    freightTotal: Number(document.getElementById('act-trip-freight').value) || 0,
                    advanceAmount: Number(document.getElementById('act-trip-advance').value) || 0,
                    status: document.getElementById('act-trip-status').value,
                    createdBy: 'CENTRAL'
                });
                this.showToast('🚛 Viaje programado y sincronizado');
            }
        );
    }

    openCloseTripModal(driver) {
        if (!driver || !driver.activeTrip) return;
        const trip = driver.activeTrip;
        this.showActionModal(
            `Liquidar viaje: ${trip.origin} → ${trip.destination}`,
            `
            <p class="modal-note">
                Conductor: <strong>${this.esc(driver.name)}</strong><br>
                Dinero a bordo actual: <strong>${this.formatCop(driver.cashOnBoard)}</strong><br>
                Gastado en este viaje: <strong>${this.formatCop(driver.tripSpent)}</strong>
            </p>
            <div class="form-group checkbox-group">
                <label>
                    <input type="checkbox" id="act-close-return">
                    <span>Conductor entrega el saldo restante a Central</span>
                </label>
            </div>
            <div class="form-group">
                <label>Efectivo recibido por Central (si entrega saldo)</label>
                <input type="number" id="act-close-amount" min="0" step="1000" value="${Math.max(0, Math.round(driver.cashOnBoard))}">
            </div>
            <div class="form-group">
                <label>Observaciones de cierre</label>
                <input type="text" id="act-close-notes" placeholder="Todo cuadrado con facturas">
            </div>
            <div class="modal-actions">
                <button type="submit" class="btn-primary">Cerrar y liquidar viaje</button>
            </div>
            `,
            async () => {
                const returnCash = document.getElementById('act-close-return').checked;
                const returnedAmount = Number(document.getElementById('act-close-amount').value) || 0;
                const notes = document.getElementById('act-close-notes').value.trim();
                await this.postJson(getApiUrl(`/api/trips/${encodeURIComponent(trip.tripId)}/close`), {
                    returnCash,
                    returnedAmount,
                    notes
                });
                this.showToast('✅ Viaje cerrado y liquidado');
            }
        );
    }

    showActionModal(title, formHtml, onSubmit) {
        const modal = document.getElementById('action-modal');
        const titleEl = document.getElementById('action-modal-title');
        const formEl = document.getElementById('action-modal-form');
        if (!modal || !titleEl || !formEl) return;

        titleEl.textContent = title;
        formEl.innerHTML = formHtml;
        modal.classList.add('visible');

        formEl.onsubmit = async (e) => {
            e.preventDefault();
            try {
                await onSubmit();
                this.closeActionModal();
                await this.refreshAll();
            } catch (err) {
                this.showToast(`⚠️ ${err.message}`);
            }
        };
    }

    closeActionModal() {
        document.getElementById('action-modal')?.classList.remove('visible');
    }

    openReceiptModal(url, title) {
        const resolvedUrl = getApiUrl(url);
        const modal = document.getElementById('receipt-modal');
        const img = document.getElementById('receipt-modal-img');
        const ttl = document.getElementById('receipt-modal-title');
        const dl = document.getElementById('receipt-modal-download');
        if (!modal || !img) return;
        if (ttl) ttl.textContent = title || 'Soporte de Factura';
        img.src = resolvedUrl;
        if (dl) dl.href = resolvedUrl;
        modal.classList.add('visible');
    }

    closeReceiptModal() {
        document.getElementById('receipt-modal')?.classList.remove('visible');
    }

    async postJson(url, payload) {
        const res = await fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await res.json();
        if (!res.ok) throw new Error(data.error || 'Error en servidor');
        return data;
    }

    setText(id, val) {
        const el = document.getElementById(id);
        if (el) el.textContent = val;
    }

    formatCop(amount) {
        const n = Math.round(Number(amount) || 0);
        const abs = Math.abs(n).toLocaleString('es-CO');
        return n < 0 ? `-$${abs}` : `$${abs}`;
    }

    formatDate(ms) {
        return new Date(Number(ms)).toLocaleString('es-CO', {
            month: 'short',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        });
    }

    esc(s) {
        return String(s ?? '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }
}
