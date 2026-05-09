(function () {
    'use strict';

    const sensorSelect = document.getElementById('sensor');
    const fromInput = document.getElementById('from');
    const toInput = document.getElementById('to');
    const showBtn = document.getElementById('show');
    const banner = document.getElementById('banner');
    const canvas = document.getElementById('chart');

    let chart = null;

    // ---------- date helpers ----------

    // Format a Date as a value an <input type="datetime-local"> accepts: yyyy-MM-ddTHH:mm:ss in local time.
    function toLocalInput(d) {
        const pad = n => String(n).padStart(2, '0');
        return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
            + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds());
    }

    function nowMinus(ms) {
        return new Date(Date.now() - ms);
    }

    function applyPreset(name) {
        const now = new Date();
        let from;
        switch (name) {
            case '24h': from = nowMinus(24 * 3600 * 1000); break;
            case '7d':  from = nowMinus(7 * 24 * 3600 * 1000); break;
            case '30d': from = nowMinus(30 * 24 * 3600 * 1000); break;
            case 'all': from = new Date('1970-01-01T00:00:00'); break;
            default: return;
        }
        fromInput.value = toLocalInput(from);
        toInput.value = toLocalInput(now);
    }

    // ---------- banners ----------

    function setBanner(msg, isError) {
        banner.textContent = msg || '';
        banner.classList.toggle('error', !!isError);
    }

    // ---------- sensor list ----------

    async function loadSensors() {
        try {
            const res = await fetch('/api/sensors');
            if (!res.ok) throw new Error('HTTP ' + res.status);
            const sensors = await res.json();
            sensorSelect.innerHTML = '';
            if (sensors.length === 0) {
                sensorSelect.disabled = true;
                setBanner('No sensors available — run the import job first.', false);
                return;
            }
            sensorSelect.disabled = false;
            const placeholder = document.createElement('option');
            placeholder.value = '';
            placeholder.textContent = '— select a sensor —';
            sensorSelect.appendChild(placeholder);
            for (const name of sensors) {
                const opt = document.createElement('option');
                opt.value = name;
                opt.textContent = name;
                sensorSelect.appendChild(opt);
            }
        } catch (err) {
            setBanner('Failed to load sensors: ' + err.message, true);
        }
    }

    // ---------- chart rendering ----------

    function renderChart(sensor, points) {
        const data = points.map(p => ({ x: p.t, y: Number(p.v) }));
        if (chart) {
            chart.data.datasets[0].label = sensor;
            chart.data.datasets[0].data = data;
            chart.update();
            return;
        }
        chart = new Chart(canvas.getContext('2d'), {
            type: 'line',
            data: {
                datasets: [{
                    label: sensor,
                    data: data,
                    borderColor: '#2563eb',
                    backgroundColor: 'rgba(37, 99, 235, 0.15)',
                    pointRadius: 0,
                    tension: 0,
                    fill: false
                }]
            },
            options: {
                parsing: false,
                responsive: true,
                maintainAspectRatio: false,
                scales: {
                    x: { type: 'time', title: { display: true, text: 'Time' } },
                    y: { title: { display: true, text: 'Temperature (°C)' } }
                },
                plugins: { legend: { display: true } }
            }
        });
    }

    function clearChart() {
        if (chart) {
            chart.data.datasets[0].data = [];
            chart.update();
        }
    }

    // ---------- show button ----------

    async function onShow() {
        const sensor = sensorSelect.value;
        const from = fromInput.value;
        const to = toInput.value;

        if (!sensor) { setBanner("Pick a sensor first.", true); return; }
        if (!from || !to) { setBanner("Pick a date range.", true); return; }
        if (from >= to) { setBanner("'from' must be before 'to'.", true); return; }

        setBanner('Loading…', false);

        try {
            const url = '/api/readings?sensor=' + encodeURIComponent(sensor)
                + '&from=' + encodeURIComponent(from)
                + '&to='   + encodeURIComponent(to);
            const res = await fetch(url);
            if (!res.ok) {
                let msg = 'HTTP ' + res.status;
                try { const body = await res.json(); if (body && body.error) msg = body.error; } catch (_) {}
                clearChart();
                setBanner(msg, true);
                return;
            }
            const body = await res.json();
            if (body.points.length === 0) {
                clearChart();
                setBanner('No readings in this range.', false);
                return;
            }
            renderChart(body.sensor, body.points);
            if (body.capped) {
                setBanner('Showing first ' + body.count + ' points of a larger range — narrow the time window to see all readings.', false);
            } else {
                setBanner('Showing ' + body.count + ' points.', false);
            }
        } catch (err) {
            clearChart();
            setBanner('Request failed: ' + err.message, true);
        }
    }

    // ---------- wiring ----------

    function init() {
        // Preset buttons
        document.querySelectorAll('button[data-preset]').forEach(btn => {
            btn.addEventListener('click', () => applyPreset(btn.dataset.preset));
        });
        showBtn.addEventListener('click', onShow);
        applyPreset('7d');
        loadSensors();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
