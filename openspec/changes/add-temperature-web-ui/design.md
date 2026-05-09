## Context

The application is a Spring Boot 4.0.6 / Java 21 batch importer that reads CSV files and writes rows into the `temperature_reading` table (`name`, `datetime`, `temp`) in MySQL. There is currently no web layer or UI — the application exits after the batch run.

Stakeholders want a minimal way to look at the imported data: pick a sensor, pick a time range, see a chart. The data volume per sensor is bounded (one row per minute/hour, at most a few hundred thousand rows), so server-side rendering of a small JSON payload to a Chart.js canvas is sufficient. There is no auth requirement (internal/dev tool).

Constraints from the existing repo:
- Spring Boot starter parent is already on 4.0.6; add only Spring Boot starters (no third-party UI libs on the server).
- MySQL is the system of record; Flyway manages schema. This change is read-only.
- Batch jobs use `JobOperator` / Spring Batch 6.x conventions — the web change must not interfere with that.

## Goals / Non-Goals

**Goals:**
- Serve a single HTML page at `GET /` with a sensor filter, from/to datetime inputs, and a Chart.js line chart canvas.
- Provide a minimal JSON API (`GET /api/sensors`, `GET /api/readings`) that the page calls via `fetch()`.
- Keep the implementation small: one controller, one read repository, one Thymeleaf template, one JS file.
- Run the web server alongside the existing batch job in the same Spring Boot application.

**Non-Goals:**
- Authentication, authorization, multi-tenancy.
- Editing, importing, or deleting data via the UI (read-only).
- Rich dashboards, multiple chart types, drill-down, export, real-time updates.
- Pagination of readings beyond a hard server-side cap.
- Building Chart.js from source / bundling a JS toolchain — the page references a public CDN.

## Decisions

### D1. Web stack: Spring MVC + Thymeleaf (server-rendered shell + JSON API)
- **Choice**: `spring-boot-starter-web` for HTTP/JSON, `spring-boot-starter-thymeleaf` for the single HTML page.
- **Why**: Matches the request explicitly. Thymeleaf is the lightest path to a server-rendered page in Spring Boot; Spring MVC is the default and pairs cleanly with it.
- **Alternatives**:
  - Spring WebFlux — overkill, no reactive driver here, would require code style changes.
  - Static HTML + only a JSON API (no Thymeleaf) — simpler but the requester explicitly asked for Thymeleaf.

### D2. Page is a single template; chart is rendered client-side via Chart.js from a CDN
- **Choice**: One Thymeleaf template (`templates/index.html`). The template renders the form and an empty `<canvas>`. A small `app.js` calls `/api/readings` and feeds Chart.js.
- **Why**: Keeps the server simple (no chart libs server-side), matches the request to use Chart.js. Loading from `cdn.jsdelivr.net` avoids introducing a JS build step.
- **Alternatives**:
  - Bundle Chart.js as a static asset under `/static/js/` — avoids the CDN dependency; can revisit if offline use is needed.
  - Render the chart server-side as an image — loses interactivity, more dependencies.

### D3. Read path uses `JdbcClient` directly, no JPA
- **Choice**: A `TemperatureReadingRepository` Spring `@Repository` that wraps `JdbcClient` (already on the classpath via Spring Batch JDBC) and exposes two methods:
  - `List<String> findDistinctSensorNames()`
  - `List<TemperatureReading> findByNameAndRange(String name, LocalDateTime from, LocalDateTime to, int limit)`
- **Why**: The project doesn't use JPA today; pulling in Spring Data JPA just to read three columns is unjustified. `JdbcClient` is the modern Spring 6+ template, fits the existing style.
- **Alternatives**:
  - Add Spring Data JPA — more dependencies, entity mapping, and a `@Entity` rewrite of `TemperatureReading` for no read-side benefit.
  - Raw `JdbcTemplate` — works but `JdbcClient` is the preferred API on Spring 6+/Boot 3+.

### D4. JSON contract for `/api/readings`
- Request: `GET /api/readings?name={sensor}&from={iso8601}&to={iso8601}`
  - `name` required; `from`/`to` optional, default to "last 24 hours" server-side if absent.
  - Datetimes parsed as ISO local datetime (`2026-05-09T00:00:00`).
- Response: `{ "name": "<sensor>", "points": [ { "t": "2026-05-09T00:00:00", "v": 21.4 }, ... ] }`
  - Sorted by `t` ascending.
  - Hard server-side cap of `MAX_POINTS = 5000` rows; if the range would exceed that, the response includes `"truncated": true` and points are limited to the most recent `MAX_POINTS`.
- Why a small DTO instead of returning the entity: the JSON should be tiny and chart-shaped (`{t, v}`), and decouple the wire format from the table.

### D5. Filter form behavior
- Sensor dropdown is populated server-side by Thymeleaf at render time using `findDistinctSensorNames()` (small list, fast).
- From/to inputs are HTML `<input type="datetime-local">`. Default values set client-side to "now − 24h" and "now".
- Submit triggers a `fetch()` to `/api/readings`; result is drawn on the same canvas (chart is destroyed and recreated, or `update()`-ed).

### D6. Coexistence with the batch job
- Spring Boot's web auto-config is enabled by adding `spring-boot-starter-web`; the application becomes long-running. The existing batch run on startup is unaffected, but we will not assume the JVM exits after the job.
- No change to `spring.batch.job.enabled`. If users want to disable batch on a web-only run, that's a runtime property, not a code change.

## Risks / Trade-offs

- **CDN dependency for Chart.js** → Mitigation: pin a specific Chart.js version in the `<script src>`; add a comment about swapping to a bundled `static/js/chart.umd.js` if offline use becomes a requirement.
- **Large time ranges could blow up the response** → Mitigation: server-side `MAX_POINTS` cap with a `truncated` flag; the UI surfaces a warning when truncated.
- **No auth** → Mitigation: explicit non-goal; document that the app should not be exposed publicly. If/when needed, add `spring-boot-starter-security` in a follow-up.
- **`datetime-local` browser inconsistencies (timezone)** → Mitigation: treat all times as local (no timezone conversion server-side); `TemperatureReading.datetime` is `LocalDateTime` already, so the wire format and the storage match.
- **App no longer exits after batch** → Mitigation: this is intentional and documented in the proposal's Impact section. Operators running pure-batch deployments can disable the web server with `spring.main.web-application-type=none` if needed.

## Migration Plan

This is additive. Deploy by:
1. Merging the change; `mvn package` produces an executable jar with the web layer.
2. Starting the app as before — it will run the batch job and then keep serving on `:8080`.
3. Rollback: revert the change; the application returns to a batch-only process.

No data migration; no schema change.

## Open Questions

- Should `/api/readings` support multi-sensor selection (compare two sensors on one chart)? Out of scope for v1; design leaves room (response shape is per-sensor; UI could call the endpoint twice).
- What's the right default time range — last 24h, last 7d, or "all"? Going with **last 24h** to keep payloads small; revisit after first use.
