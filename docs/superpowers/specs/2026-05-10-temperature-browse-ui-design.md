# Temperature Browse UI — Design

**Date:** 2026-05-10
**Status:** Approved (brainstorming complete; awaiting implementation plan)
**Branch:** `implementation-ui-with-superpowers`

## 1. Goal

Add a minimalistic web UI to the existing Spring Boot batch app so a user can:

- Pick one sensor by name from a list.
- Pick a time range (preset or custom from/to).
- View a Chart.js line plot of `temperature vs. datetime` for that sensor and range.

The UI runs in the same Spring Boot process that already imports CSVs into
`temperature_reading`. No new persistence layer; queries hit the existing table
through `JdbcClient`.

## 2. Scope

### In scope

- One Thymeleaf-rendered page at `/` with a static shell (sensor dropdown,
  preset buttons, from/to inputs, Show button, canvas, banner area).
- Two JSON endpoints: `GET /api/sensors`, `GET /api/readings`.
- Chart.js line chart loaded from CDN, drawn on a `<canvas>` after the user
  clicks **Show**.
- Server-side cap of 5000 points per response, with a `capped` flag the UI
  surfaces as a warning.
- Unit/slice tests for the controllers and repository, mirroring existing
  Testcontainers + slice-test patterns.

### Out of scope

- Authentication / authorization.
- Multi-sensor overlay, multi-select, or sensor comparison.
- Server-side downsampling / bucket-averaging.
- Tabular data view alongside the chart.
- CSV export, chart zoom/pan, persisting filter state across reloads.
- Triggering the import job from the UI.

## 3. User flow

1. User opens `/`. Page loads sensor list via `GET /api/sensors` and populates
   the dropdown. From/to inputs prefill with the **7-day** preset
   (`now − 7d` → `now`). No chart drawn yet.
2. User picks a sensor.
3. User optionally clicks a preset button (`24h` / `7d` / `30d` / `All`) — this
   updates the from/to inputs but does not fire a request. `All` sets `from` to
   a sentinel far past (`1970-01-01T00:00:00`) and `to` to now.
4. User clicks **Show**.
5. Browser calls `GET /api/readings?sensor=…&from=…&to=…`.
6. On success: chart is drawn (or updated). If `capped` is true, the warning
   banner shows: *"Showing first 5000 points of a larger range — narrow the
   time window to see all readings."*
7. On validation error: banner shows the error message; chart is cleared.

## 4. Architecture

### 4.1 Layers

```
Browser  ──> Thymeleaf shell (/) + static app.js, app.css, Chart.js CDN
Browser  ──> JSON API (/api/sensors, /api/readings)
JSON API ──> ReadingsRepository (JdbcClient)
            │
            ▼
        MySQL temperature_reading
```

### 4.2 New packages and files

All new Java code lives under `org.example.sdd.web`.

| File                                              | Purpose                                                                              |
|---------------------------------------------------|--------------------------------------------------------------------------------------|
| `web/UiController.java`                           | `@Controller`, `GET /` → returns view name `"index"`. No model attributes.           |
| `web/ReadingsApiController.java`                  | `@RestController` with `GET /api/sensors` and `GET /api/readings`. Validates params. |
| `web/ReadingsRepository.java`                     | `@Repository` wrapping `JdbcClient`. Two methods (see §5).                           |
| `web/dto/ReadingsResponse.java`                   | Record: `sensor`, `from`, `to`, `count`, `capped`, `points`.                         |
| `web/dto/ReadingPoint.java`                       | Record: `t` (string), `v` (BigDecimal).                                              |
| `web/ApiExceptionHandler.java`                    | `@RestControllerAdvice` mapping bad params → `400 {error: "..."}`.                   |
| `src/main/resources/templates/index.html`         | Thymeleaf shell (no server-side data injected).                                      |
| `src/main/resources/static/app.js`                | Browser controller; drives Chart.js.                                                 |
| `src/main/resources/static/app.css`               | Minimal layout.                                                                      |

No changes to existing files in `org.example.sdd.batch`,
`org.example.sdd.listener`, `org.example.sdd.model`, or any Flyway migration.

### 4.3 New Maven dependencies

Add to `pom.xml`:

- `org.springframework.boot:spring-boot-starter-web`
- `org.springframework.boot:spring-boot-starter-thymeleaf`

The existing `spring-boot-starter-batch-jdbc` already brings `spring-jdbc` and
`HikariCP`, which is what `JdbcClient` needs. No JPA dependency is added.

### 4.4 Frontend assets

- Chart.js (pinned major version) loaded via CDN `<script>` tag in `index.html`.
- Chart.js time-scale adapter (date-fns) loaded via the same CDN.
- No build step, no npm. Plain ES module-style JS in `app.js`.

## 5. Data layer

`ReadingsRepository` exposes:

```java
List<String> listSensors();
ReadingsPage findReadings(String sensor,
                          LocalDateTime from,
                          LocalDateTime to,
                          int limit); // limit = 5001 in production
```

SQL:

```sql
-- listSensors()
SELECT DISTINCT name FROM temperature_reading ORDER BY name ASC;

-- findReadings()
SELECT name, datetime, temp
FROM temperature_reading
WHERE name = :sensor
  AND datetime BETWEEN :from AND :to
ORDER BY datetime ASC
LIMIT :limit;
```

`ReadingsPage` is an internal record `{ List<TemperatureReading> rows, boolean capped }`.
The controller fetches with `limit = 5001`. If 5001 rows come back, the last is
dropped and `capped = true`; otherwise `capped = false`.

The unique index on `(name, datetime)` from
`V1__create_temperature_reading.sql` already covers both the `WHERE` filter and
the `ORDER BY datetime`. No new index is needed.

## 6. API contract

### 6.1 `GET /api/sensors`

- Response: `200 OK`, `application/json`.
- Body: JSON array of sensor names, alphabetical. `[]` if the table is empty.

Example:
```json
["SensorA", "SensorB", "SensorX"]
```

### 6.2 `GET /api/readings`

Required query parameters:

| Param    | Type                       | Constraint                                |
|----------|----------------------------|-------------------------------------------|
| `sensor` | string                     | non-blank                                 |
| `from`   | ISO local datetime         | parseable; `from < to`                    |
| `to`     | ISO local datetime         | parseable; `from < to`                    |

Response on `200 OK`:

```json
{
  "sensor": "SensorA",
  "from":   "2024-01-15T00:00:00",
  "to":     "2024-01-22T00:00:00",
  "count":  5000,
  "capped": true,
  "points": [
    {"t": "2024-01-15T00:00:00", "v": 21.40},
    {"t": "2024-01-15T00:01:00", "v": 21.42}
    /* ...4998 more points... */
  ]
}
```

- `count` always equals `points.length`.
- `capped` is `true` iff the repository returned the full `LIMIT 5001` rows.
- `from` / `to` echo the request, formatted as ISO local datetime strings.

Errors:

| Condition                              | Status | Body                                      |
|----------------------------------------|--------|-------------------------------------------|
| `sensor` blank/missing                 | 400    | `{"error": "'sensor' is required"}`       |
| `from`/`to` missing or unparseable     | 400    | `{"error": "invalid datetime: <field>"}`  |
| `from >= to`                           | 400    | `{"error": "'from' must be before 'to'"}` |
| Sensor name with no rows in range      | 200    | `count: 0, capped: false, points: []`     |

We do **not** return 404 for unknown sensor names; "unknown" and "zero readings
in range" are indistinguishable from the user's perspective and both render
the same "no readings" banner.

## 7. Frontend behavior (`app.js`)

- On `DOMContentLoaded`:
  - `fetch('/api/sensors')`. Populate the `<select>`. If empty, disable it and
    show "No sensors available — run the import job first."
  - Prefill `from`/`to` inputs with the 7d preset.
- Preset buttons compute `from`/`to` and write them into the inputs only.
  - `24h`: `now − 24h` → `now`
  - `7d`:  `now − 7d`  → `now`
  - `30d`: `now − 30d` → `now`
  - `All`: `1970-01-01T00:00:00` → `now`
- Datetime values exchanged with the server use ISO local datetime; the
  browser uses local time, no timezone conversion is performed (matches the
  `DATETIME` column type, which has no zone).
- Note: `<input type="datetime-local">` emits `yyyy-MM-ddTHH:mm` (no seconds).
  The server-side `LocalDateTime` params therefore use
  `@DateTimeFormat(iso = ISO.DATE_TIME)` so both `yyyy-MM-ddTHH:mm` and
  `yyyy-MM-ddTHH:mm:ss` parse without client-side normalization. The API echoes
  values back in `yyyy-MM-ddTHH:mm:ss` form (default `LocalDateTime.toString()`).
- **Show** button:
  - Validates `sensor` non-empty and `from < to` client-side; otherwise shows
    the banner and aborts.
  - `fetch('/api/readings?sensor=…&from=…&to=…')`.
  - On `200`: build the chart on first call; on subsequent calls, replace the
    dataset and call `chart.update()`.
  - On non-2xx: read `error` from JSON body, show in banner, clear chart.
- Chart.js config:
  - `type: 'line'`
  - X axis: time scale (`type: 'time'`), label "Time"
  - Y axis: linear, label "Temperature (°C)"
  - Single dataset, no fill, point radius 0 for large series, line tension 0.

## 8. Validation, error handling, edge cases

- Empty DB → `/api/sensors` returns `[]`; UI banner: "No sensors available."
- Sensor selected, zero rows in range → `200 OK` with empty `points`; UI
  clears chart, banner says "No readings in this range."
- Capped result → banner: "Showing first 5000 points of a larger range —
  narrow the time window to see all readings."
- Bad query params → `400` JSON via `ApiExceptionHandler`. Specifically:
  - `MethodArgumentTypeMismatchException` (bad `from`/`to`) → 400.
  - `MissingServletRequestParameterException` → 400.
  - `IllegalArgumentException` (thrown by controller for `from >= to` etc.) → 400.
- Repository / SQL exceptions are not caught explicitly — the default Spring
  Boot 5xx handler is acceptable for a minimalistic app.

## 9. Testing

All new tests follow the project's existing pattern (Testcontainers MySQL +
Flyway for any DB-touching test; Spring slice tests for controllers).

| Test class                       | Slice / setup                                                              | Coverage |
|----------------------------------|----------------------------------------------------------------------------|----------|
| `ReadingsRepositoryTest`         | `@JdbcTest` + Testcontainers MySQL + Flyway; `JdbcClient` autowired.       | `listSensors` returns sorted distinct names; empty table → empty list. `findReadings` honors the date window, sensor filter, ordering, and `LIMIT` — including the 5001 boundary that drives the `capped` flag. |
| `ReadingsApiControllerTest`      | `@WebMvcTest(ReadingsApiController.class)`; `ReadingsRepository` mocked.   | Happy paths for both endpoints; serialization shape; `capped` flag; 400s for missing `sensor`, bad datetime, `from >= to`. |
| `UiControllerTest`               | `@WebMvcTest(UiController.class)`.                                         | `GET /` returns 200, view name `"index"`, and rendered HTML contains the canvas id and the `app.js` `<script>` tag. |

JavaScript is verified manually against a running app (`mvn spring-boot:run`
with the existing `compose.yaml` for MySQL). No JS test harness is added.

## 10. Non-goals confirmed for this iteration

These were considered and explicitly excluded so a future contributor can spot
extension points without rereading the discussion:

- **Multi-sensor comparison** — would require multi-select UI and a
  per-dataset color scheme; current API would need `sensor` to become repeated
  or comma-separated.
- **Server-side downsampling** — would require a bucket-by-interval SQL
  variant and a "resolution" parameter.
- **Auth** — would require Spring Security and a session/identity story.
- **CSV export** — would require an additional endpoint and content
  negotiation.

Each is a clean addition on top of the design above; none change the core
shape.
