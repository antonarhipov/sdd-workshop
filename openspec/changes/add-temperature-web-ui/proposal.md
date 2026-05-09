## Why

Temperature readings are imported into the `temperature_reading` table by the existing batch job, but there is no way for users to inspect or visualize the data. A minimalistic browser-based UI lets users filter readings by sensor and time range and visually inspect trends without touching the database directly.

## What Changes

- Add Spring Web (MVC) and Thymeleaf starters to the application so it can serve HTML and JSON over HTTP.
- Add a `TemperatureReadingRepository` (JDBC-based) that exposes:
  - listing distinct sensor names
  - querying readings filtered by sensor name and time range, ordered by datetime
- Add a `TemperatureController` that:
  - serves the main page at `GET /` rendered with Thymeleaf
  - exposes a JSON endpoint `GET /api/readings` that returns the filtered readings consumed by the chart
- Add a single Thymeleaf page (`templates/index.html`) that:
  - renders a filter form (sensor select, from/to datetime inputs)
  - draws a temperature line chart on a `<canvas>` using Chart.js (loaded from a CDN)
  - fetches the JSON endpoint via `fetch()` when the user submits the filter
- Add minimal static assets (one CSS file and one JS file under `src/main/resources/static/`).
- The application now starts as a long-running web server in addition to running the batch job at startup.

## Capabilities

### New Capabilities
- `temperature-web-ui`: User-facing web UI that lists sensors, filters temperature readings by sensor and time range, and plots the result as a line chart.
- `temperature-readings-api`: Read-only HTTP/JSON API used by the UI to fetch the list of sensors and the filtered temperature readings.

### Modified Capabilities
<!-- None — this change adds new capabilities and does not alter existing spec-level behavior of the batch importer. -->

## Impact

- **Dependencies (pom.xml)**: add `spring-boot-starter-web` and `spring-boot-starter-thymeleaf`.
- **Code (`src/main/java/org/example/sdd`)**: add new packages `web/` (controller, DTOs) and `repository/` (JDBC repository for reads).
- **Resources (`src/main/resources`)**: add `templates/index.html`, `static/css/app.css`, `static/js/app.js`.
- **Runtime behavior**: the application no longer exits after the batch job completes; it stays up to serve the UI. May require revisiting `spring.batch.job.enabled` defaults (the batch job continues to run on startup as before).
- **No DB schema changes**: read path only against the existing `temperature_reading` table.
- **External**: Chart.js is loaded from a public CDN; this introduces a runtime network dependency for the browser (acceptable for an internal/dev tool).
