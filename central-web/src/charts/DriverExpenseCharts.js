import * as d3 from 'd3';
import 'd3-transition';

// Prevent Rollup/Vite from tree-shaking d3-transition's Selection.prototype.transition side effect
const _keepTransition = d3.transition;

const CATEGORY_COLORS = {
    'Combustible': '#F08000',
    'Peaje': '#33CCFF',
    'Alimentación': '#FECA14',
    'Alojamiento': '#9D4EDD',
    'Mantenimiento': '#00D664',
    'Otros': '#7C93B0'
};
const FALLBACK_COLORS = ['#9D4EDD', '#FECA14', '#33CCFF', '#00D664', '#F08000', '#FE5F55'];

export function getCategoryColor(category, index = 0) {
    return CATEGORY_COLORS[category] || FALLBACK_COLORS[index % FALLBACK_COLORS.length];
}

function formatCop(amount) {
    const n = Math.round(Number(amount) || 0);
    const abs = Math.abs(n).toLocaleString('es-CO');
    return n < 0 ? `-$${abs}` : `$${abs}`;
}

function formatCopShort(amount) {
    const n = Number(amount) || 0;
    if (Math.abs(n) >= 1_000_000) {
        return `$${(n / 1_000_000).toFixed(1).replace('.0', '')}M`;
    }
    if (Math.abs(n) >= 1_000) {
        return `$${Math.round(n / 1_000)}k`;
    }
    return `$${Math.round(n)}`;
}

/**
 * Gráfica D3 v7 del gasto respecto al tiempo:
 * Combina barras diarias interactivas, corredor esperado y curva suave con resaltado
 * fuera de banda (clipPath evenodd) + crosshair interactivo.
 */
export class ExpenseTimeChart {
    constructor(containerEl) {
        this.containerEl = containerEl;
        this.data = null;
        this.resizeObserver = new ResizeObserver(() => this.render(false));
        if (this.containerEl) {
            this.resizeObserver.observe(this.containerEl);
        }
    }

    update(analytics) {
        this.data = analytics;
        this.render(true);
    }

    destroy() {
        this.resizeObserver.disconnect();
    }

    buildPlotSeries() {
        const timeSeries = this.data?.timeSeries || [];
        const expenses = this.data?.expenses || [];

        // Si hay gastos de varios días, grafica serie diaria; si es un solo día, grafica por hora/evento
        if (timeSeries.length >= 2) {
            return {
                mode: 'daily',
                points: timeSeries.map((d) => ({
                    ts: d.timestamp,
                    value: d.totalExpense,
                    lower: d.expectedLower,
                    upper: d.expectedUpper,
                    label: new Date(d.timestamp).toLocaleDateString('es-CO', { day: '2-digit', month: 'short' }),
                    subtitle: `${d.count} ${d.count === 1 ? 'gasto' : 'gastos'}`,
                    detail: d.items?.slice(0, 2).map((x) => `${x.category}: ${formatCop(x.amount)}`).join(' • ') || ''
                }))
            };
        }

        if (expenses.length > 0) {
            const avg = expenses.reduce((s, e) => s + e.amount, 0) / expenses.length;
            return {
                mode: 'intraday',
                points: expenses.map((e) => ({
                    ts: e.createdAt,
                    value: e.amount,
                    lower: Math.round(avg * 0.55),
                    upper: Math.round(avg * 1.35),
                    label: new Date(e.createdAt).toLocaleTimeString('es-CO', { hour: '2-digit', minute: '2-digit' }),
                    subtitle: `${e.category} • ${e.driverName}`,
                    detail: e.description || e.category
                }))
            };
        }

        return { mode: 'empty', points: [] };
    }

    render(animate = true) {
        if (!this.containerEl) return;
        this.containerEl.innerHTML = '';

        const { mode, points } = this.buildPlotSeries();
        if (!points.length) {
            this.containerEl.innerHTML = `
                <div class="chart-empty-state">
                    <span>Sin gastos registrados para este filtro</span>
                    <small>Los gastos de ruta aparecerán aquí en tiempo real</small>
                </div>`;
            return;
        }

        const bounds = this.containerEl.getBoundingClientRect();
        const width = Math.max(320, bounds.width || 560);
        const height = Math.max(220, bounds.height || 240);
        const margin = { top: 16, right: 18, bottom: 32, left: 60 };
        const innerW = width - margin.left - margin.right;
        const innerH = height - margin.top - margin.bottom;

        const svg = d3.select(this.containerEl)
            .append('svg')
            .attr('viewBox', `0 0 ${width} ${height}`)
            .attr('class', 'd3-time-svg');

        const tooltip = d3.select(this.containerEl)
            .append('div')
            .attr('class', 'd3-tooltip');

        const xKeys = points.map((_, idx) => String(idx));
        const xScale = d3.scalePoint()
            .domain(xKeys)
            .range([margin.left + 12, width - margin.right - 12])
            .padding(0.2);

        const maxVal = d3.max(points, (p) => Math.max(p.value, p.upper || 0)) || 100000;
        const yScale = d3.scaleLinear()
            .domain([0, maxVal * 1.18])
            .nice()
            .range([height - margin.bottom, margin.top]);

        // Y-axis & grid
        const yAxis = d3.axisLeft(yScale)
            .ticks(5)
            .tickSize(-innerW)
            .tickFormat((v) => formatCopShort(v));

        svg.append('g')
            .attr('class', 'd3-y-axis')
            .attr('transform', `translate(${margin.left},0)`)
            .call(yAxis)
            .call((g) => g.select('.domain').remove())
            .call((g) => g.selectAll('.tick line').attr('stroke', 'rgba(255,255,255,0.07)'))
            .call((g) => g.selectAll('.tick text').attr('fill', '#9CA3AF').attr('font-size', 11));

        // X-axis (avoid overlapping the penultimate tick with the final label)
        const step = Math.max(1, Math.ceil(points.length / 6));
        const minGapToEnd = Math.max(2, Math.ceil(step * 0.6));
        const tickIndices = points
            .map((_, i) => i)
            .filter((i) => (i % step === 0 && (points.length - 1 - i) >= minGapToEnd) || i === points.length - 1);
        const xAxis = d3.axisBottom(xScale)
            .tickValues(tickIndices.map(String))
            .tickFormat((k) => points[Number(k)]?.label || '')
            .tickSize(0);

        svg.append('g')
            .attr('class', 'd3-x-axis')
            .attr('transform', `translate(0,${height - margin.bottom + 4})`)
            .call(xAxis)
            .call((g) => g.select('.domain').attr('stroke', '#2E3440'))
            .call((g) => g.selectAll('.tick text').attr('fill', '#9CA3AF').attr('font-size', 11));

        // Expected corridor area (when 2+ points)
        const area = d3.area()
            .x((_, i) => xScale(String(i)))
            .y0((d) => yScale(d.lower))
            .y1((d) => yScale(d.upper))
            .curve(d3.curveMonotoneX);

        if (points.length >= 2) {
            svg.append('path')
                .datum(points)
                .attr('d', area)
                .attr('fill', 'rgba(145, 145, 150, 0.24)');

            // ClipPath evenodd for out-of-band highlights
            const clipId = `outside-band-${Math.random().toString(36).slice(2, 7)}`;
            svg.append('defs')
                .append('clipPath')
                .attr('id', clipId)
                .attr('clipPathUnits', 'userSpaceOnUse')
                .append('path')
                .attr('d', `M0,0H${width}V${height}H0Z ${area(points)}`)
                .attr('fill-rule', 'evenodd')
                .attr('clip-rule', 'evenodd');

            this._outsideClipId = clipId;
        } else {
            this._outsideClipId = null;
        }

        // Subtle interactive bars behind the solid line
        const barW = Math.min(22, Math.max(8, (innerW / Math.max(points.length, 2)) * 0.34));
        const bars = svg.append('g')
            .selectAll('rect.d3-bar')
            .data(points.map((p, i) => ({ ...p, index: i })))
            .join('rect')
            .attr('class', 'd3-bar')
            .attr('x', (d) => xScale(String(d.index)) - barW / 2)
            .attr('width', barW)
            .attr('rx', 5)
            .attr('fill', (d) => (d.value > d.upper ? 'rgba(254, 95, 85, 0.22)' : 'rgba(51, 204, 255, 0.14)'))
            .attr('y', animate ? height - margin.bottom : (d) => yScale(d.value))
            .attr('height', animate ? 0 : (d) => Math.max(2, (height - margin.bottom) - yScale(d.value)));

        if (animate && typeof bars.transition === 'function' && _keepTransition) {
            bars.transition()
                .duration(480)
                .ease(d3.easeCubicOut)
                .attr('y', (d) => yScale(d.value))
                .attr('height', (d) => Math.max(2, (height - margin.bottom) - yScale(d.value)));
        } else {
            bars.attr('y', (d) => yScale(d.value))
                .attr('height', (d) => Math.max(2, (height - margin.bottom) - yScale(d.value)));
        }

        // Smooth trend line + anomaly layer
        if (points.length >= 2) {
            const lineGen = d3.line()
                .x((_, i) => xScale(String(i)))
                .y((d) => yScale(d.value))
                .curve(d3.curveMonotoneX);

            svg.append('path')
                .datum(points)
                .attr('fill', 'none')
                .attr('stroke', '#33CCFF')
                .attr('stroke-width', 2.8)
                .attr('stroke-linecap', 'round')
                .attr('d', lineGen);

            if (this._outsideClipId) {
                svg.append('path')
                    .datum(points)
                    .attr('fill', 'none')
                    .attr('stroke', '#FE5F55')
                    .attr('stroke-width', 3)
                    .attr('stroke-linecap', 'round')
                    .attr('clip-path', `url(#${this._outsideClipId})`)
                    .attr('d', lineGen);
            }
        }

        // Crosshair line + active dot
        const crosshair = svg.append('line')
            .attr('class', 'd3-crosshair')
            .attr('y1', margin.top)
            .attr('y2', height - margin.bottom)
            .attr('stroke', '#33CCFF')
            .attr('stroke-dasharray', '4,4')
            .attr('stroke-width', 1.2)
            .style('opacity', 0);

        const dots = svg.append('g')
            .selectAll('circle.d3-dot')
            .data(points.map((p, i) => ({ ...p, index: i })))
            .join('circle')
            .attr('class', 'd3-dot')
            .attr('cx', (d) => xScale(String(d.index)))
            .attr('cy', (d) => yScale(d.value))
            .attr('r', 4.5)
            .attr('fill', (d) => (d.value > d.upper ? '#FE5F55' : '#FECA14'))
            .attr('stroke', '#202124')
            .attr('stroke-width', 2);

        const highlightPoint = (idx) => {
            const p = points[idx];
            if (!p) return;
            const cx = xScale(String(idx));
            const cy = yScale(p.value);

            crosshair.attr('x1', cx).attr('x2', cx).style('opacity', 0.85);
            bars.transition().duration(140)
                .attr('fill', (d) => {
                    if (d.index === idx) return d.value > d.upper ? '#FE5F55' : '#33CCFF';
                    return d.value > d.upper ? 'rgba(254, 95, 85, 0.22)' : 'rgba(51, 204, 255, 0.16)';
                });
            dots.transition().duration(140)
                .attr('r', (d) => (d.index === idx ? 7 : 4));

            tooltip
                .style('opacity', 1)
                .html(`
                    <div class="tt-date">${p.label} • ${mode === 'daily' ? 'Gasto del día' : 'Movimiento'}</div>
                    <div class="tt-val">${formatCop(p.value)}</div>
                    <div class="tt-sub">${p.subtitle}</div>
                    ${p.detail ? `<div class="tt-det">${p.detail}</div>` : ''}
                `);

            const ttX = Math.min(width - 190, Math.max(margin.left, cx + 12));
            const ttY = Math.max(8, cy - 58);
            tooltip.style('transform', `translate(${ttX}px, ${ttY}px)`);
        };

        const clearHighlight = () => {
            crosshair.style('opacity', 0);
            bars.transition().duration(160)
                .attr('fill', (d) => (d.value > d.upper ? 'rgba(254, 95, 85, 0.35)' : 'rgba(51, 204, 255, 0.25)'));
            dots.transition().duration(160).attr('r', 4.5);
            tooltip.style('opacity', 0);
        };

        // Invisible overlay for smooth pointer tracking
        svg.append('rect')
            .attr('x', margin.left)
            .attr('y', margin.top)
            .attr('width', innerW)
            .attr('height', innerH)
            .attr('fill', 'transparent')
            .style('cursor', 'crosshair')
            .on('pointermove pointerdown', (event) => {
                const [mx] = d3.pointer(event);
                let bestIdx = 0;
                let bestDist = Infinity;
                points.forEach((_, idx) => {
                    const dist = Math.abs(xScale(String(idx)) - mx);
                    if (dist < bestDist) {
                        bestDist = dist;
                        bestIdx = idx;
                    }
                });
                highlightPoint(bestIdx);
            })
            .on('pointerleave', clearHighlight);
    }
}

/**
 * Gráfica de dona / torta interactiva D3 v7 por categorías para un conductor o toda la flota.
 * Replica la tarjeta fintech "Top categorías" con centro dinámico y leyenda sincronizada.
 */
export class CategoryDonutChart {
    constructor(donutContainerEl, legendContainerEl) {
        this.donutContainerEl = donutContainerEl;
        this.legendContainerEl = legendContainerEl;
        this.data = null;
        this.activeIndex = null;
        this.resizeObserver = new ResizeObserver(() => this.render(false));
        if (this.donutContainerEl) {
            this.resizeObserver.observe(this.donutContainerEl);
        }
    }

    update(analytics) {
        this.data = analytics;
        this.activeIndex = null;
        this.render(true);
    }

    destroy() {
        this.resizeObserver.disconnect();
    }

    render(animate = true) {
        if (!this.donutContainerEl || !this.legendContainerEl) return;
        this.donutContainerEl.innerHTML = '';
        this.legendContainerEl.innerHTML = '';

        const categories = this.data?.categories || [];
        if (!categories.length) {
            this.donutContainerEl.innerHTML = `
                <div class="donut-empty-ring">
                    <strong>$0</strong>
                    <span>SIN GASTOS</span>
                </div>`;
            this.legendContainerEl.innerHTML = `<div class="legend-empty">Registra un gasto para ver su distribución por categoría.</div>`;
            return;
        }

        const size = 192;
        const radius = size / 2;
        const innerR = radius * 0.67;
        const outerR = radius * 0.88;

        const svg = d3.select(this.donutContainerEl)
            .append('svg')
            .attr('viewBox', `0 0 ${size} ${size}`)
            .attr('width', size)
            .attr('height', size)
            .attr('class', 'd3-donut-svg');

        const g = svg.append('g')
            .attr('transform', `translate(${radius},${radius})`);

        const pie = d3.pie()
            .value((d) => d.total)
            .sort(null)
            .padAngle(0.045);

        const arcBase = d3.arc()
            .innerRadius(innerR)
            .outerRadius(outerR)
            .cornerRadius(6);

        const arcExpanded = d3.arc()
            .innerRadius(innerR)
            .outerRadius(outerR + 6)
            .cornerRadius(7);

        const pieData = pie(categories);

        const centerTitle = g.append('text')
            .attr('text-anchor', 'middle')
            .attr('dy', '-0.15em')
            .attr('class', 'donut-center-num')
            .text(`#${categories.length}`);

        const centerSub = g.append('text')
            .attr('text-anchor', 'middle')
            .attr('dy', '1.35em')
            .attr('class', 'donut-center-sub')
            .text('CATEGORÍAS');

        const centerVal = g.append('text')
            .attr('text-anchor', 'middle')
            .attr('dy', '2.55em')
            .attr('class', 'donut-center-val')
            .text('');

        const setDefaultCenter = () => {
            centerTitle.text(`#${categories.length}`);
            centerSub.text('CATEGORÍAS');
            centerVal.text('');
        };

        const slices = g.selectAll('path.donut-slice')
            .data(pieData)
            .join('path')
            .attr('class', 'donut-slice')
            .attr('fill', (d, i) => getCategoryColor(d.data.category, i))
            .style('cursor', 'pointer');

        if (animate && typeof slices.transition === 'function') {
            slices
                .attr('d', arcBase)
                .transition()
                .duration(520)
                .ease(d3.easeCubicOut)
                .attrTween('d', (d) => {
                    const interp = d3.interpolate({ startAngle: 0, endAngle: 0 }, d);
                    return (t) => arcBase(interp(t));
                });
        } else {
            slices.attr('d', arcBase);
        }

        // Build right-side legend matching reference card
        this.legendContainerEl.innerHTML = categories.map((c, idx) => {
            const color = getCategoryColor(c.category, idx);
            const pct = Math.round((c.share || 0) * 100);
            return `
                <div class="donut-legend-row" data-cat-idx="${idx}">
                    <span class="legend-bar" style="background:${color}"></span>
                    <div class="legend-meta">
                        <span class="legend-cat">${c.category} <small>(${pct}%)</small></span>
                        <strong class="legend-amt">${formatCop(c.total)}</strong>
                    </div>
                </div>
            `;
        }).join('');

        const legendRows = this.legendContainerEl.querySelectorAll('.donut-legend-row');

        const activateIndex = (idx) => {
            if (idx === null || idx === undefined) {
                this.activeIndex = null;
                setDefaultCenter();
                slices.transition().duration(180)
                    .attr('d', arcBase)
                    .style('opacity', 1);
                legendRows.forEach((el) => el.classList.remove('active', 'dimmed'));
                return;
            }

            this.activeIndex = idx;
            const item = categories[idx];
            const pct = Math.round((item.share || 0) * 100);
            centerTitle.text(`${pct}%`);
            centerSub.text(item.category.toUpperCase());
            centerVal.text(formatCop(item.total));

            slices.transition().duration(180)
                .attr('d', (d, i) => (i === idx ? arcExpanded(d) : arcBase(d)))
                .style('opacity', (_, i) => (i === idx ? 1 : 0.35));

            legendRows.forEach((el, i) => {
                el.classList.toggle('active', i === idx);
                el.classList.toggle('dimmed', i !== idx);
            });
        };

        slices
            .on('pointerenter', (_, d) => activateIndex(d.index))
            .on('click', (_, d) => {
                activateIndex(this.activeIndex === d.index ? null : d.index);
            });

        g.on('pointerleave', () => activateIndex(null));

        legendRows.forEach((row) => {
            const idx = Number(row.dataset.catIdx);
            row.addEventListener('pointerenter', () => activateIndex(idx));
            row.addEventListener('pointerleave', () => activateIndex(null));
            row.addEventListener('click', () => activateIndex(this.activeIndex === idx ? null : idx));
        });
    }
}
