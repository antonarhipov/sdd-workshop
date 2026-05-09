(function () {
    'use strict';

    const form = document.getElementById('filter-form');
    const sensorSelect = document.getElementById('sensor');
    const fromInput = document.getElementById('from');
    const toInput = document.getElementById('to');
    const statusEl = document.getElementById('status');
    const canvas = document.getElementById('chart');

    let chart = null;

    function pad(n) {
        return n < 10 ? '0' + n : '' + n;
    }

    function toLocalInputValue(d) {
        return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
            + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes());
    }

    function initDefaultRange() {
        const now = new Date();
        const yesterday = new Date(now.getTime() - 24 * 60 * 60 * 1000);
        fromInput.value = toLocalInputValue(yesterday);
        toInput.value = toLocalInputValue(now);
    }

    function setStatus(msg, kind) {
        statusEl.textContent = msg || '';
        statusEl.dataset.kind = kind || '';
    }

    function buildUrl(name, from, to) {
        const params = new URLSearchParams();
        params.set('name', name);
        if (from) params.set('from', from + ':00');
        if (to) params.set('to', to + ':00');
        return '/api/readings?' + params.toString();
    }

    function renderChart(name, points) {
        const labels = points.map(p => p.t);
        const data = points.map(p => Number(p.v));

        if (chart) {
            chart.destroy();
            chart = null;
        }

        if (points.length === 0) return;

        chart = new Chart(canvas.getContext('2d'), {
            type: 'line',
            data: {
                labels: labels,
                datasets: [{
                    label: name,
                    data: data,
                    borderColor: '#2a6df4',
                    backgroundColor: 'rgba(42, 109, 244, 0.15)',
                    pointRadius: 2,
                    tension: 0.2
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                scales: {
                    x: { ticks: { maxRotation: 0, autoSkip: true } },
                    y: { title: { display: true, text: 'Temperature' } }
                }
            }
        });
    }

    async function load(event) {
        if (event) event.preventDefault();

        const name = sensorSelect.value;
        if (!name) {
            setStatus('Pick a sensor.', 'warn');
            return;
        }

        const url = buildUrl(name, fromInput.value, toInput.value);
        setStatus('Loading…', '');

        try {
            const response = await fetch(url, { headers: { Accept: 'application/json' } });
            if (!response.ok) {
                setStatus('Error: ' + response.status + ' ' + response.statusText, 'error');
                return;
            }
            const body = await response.json();
            renderChart(body.name, body.points || []);
            if (!body.points || body.points.length === 0) {
                setStatus('No data for the selected range.', 'warn');
            } else if (body.truncated) {
                setStatus('Showing the most recent ' + body.points.length + ' readings — older results were truncated.', 'warn');
            } else {
                setStatus(body.points.length + ' readings.', '');
            }
        } catch (err) {
            setStatus('Network error: ' + err.message, 'error');
        }
    }

    initDefaultRange();
    form.addEventListener('submit', load);
})();
