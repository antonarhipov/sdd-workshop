## 1. Project setup

- [x] 1.1 Add `spring-boot-starter-web` and `spring-boot-starter-thymeleaf` dependencies to `pom.xml`
- [x] 1.2 Run `./mvnw -q -DskipTests package` to confirm the build succeeds with the new dependencies and the application still starts

## 2. Read repository

- [x] 2.1 Create package `org.example.sdd.repository` and class `TemperatureReadingRepository` annotated `@Repository`, with a `JdbcClient` dependency
- [x] 2.2 Implement `List<String> findDistinctSensorNames()` returning distinct `name` values from `temperature_reading`, sorted ascending
- [x] 2.3 Implement `List<TemperatureReading> findByNameAndRange(String name, LocalDateTime from, LocalDateTime to, int limit)` selecting rows where `name = ? AND datetime BETWEEN ? AND ?` ordered by `datetime ASC`, capped by `limit`
- [x] 2.4 Add a unit/integration test (Testcontainers MySQL or H2) covering: distinct sensor list, in-range query, empty range, ordering, and `limit` cap

## 3. JSON API (`/api/**`)

- [x] 3.1 Create package `org.example.sdd.web` and DTO records: `ReadingPoint(LocalDateTime t, BigDecimal v)` and `ReadingsResponse(String name, List<ReadingPoint> points, boolean truncated)`
- [x] 3.2 Create `TemperatureApiController` annotated `@RestController` with base path `/api`
- [x] 3.3 Implement `GET /api/sensors` returning `List<String>` from `findDistinctSensorNames()`
- [x] 3.4 Implement `GET /api/readings` accepting `name` (required), `from` (optional, ISO local datetime), `to` (optional, ISO local datetime); when `from`/`to` are missing, default to "now − 24h" / "now"
- [x] 3.5 Apply `MAX_POINTS = 5000` cap; build the `ReadingsResponse` with `truncated = true` when the underlying result hit the cap
- [x] 3.6 Ensure missing `name` returns `400 Bad Request` and invalid datetime returns `400 Bad Request` (rely on Spring's default `MethodArgumentTypeMismatchException` handling)
- [x] 3.7 Add `@WebMvcTest(TemperatureApiController.class)` slice tests covering: happy path, defaults applied, missing `name` → 400, invalid datetime → 400, unknown sensor → empty `points`, truncated flag

## 4. Thymeleaf page and static assets

- [x] 4.1 Create `org.example.sdd.web.PageController` with `GET "/"` returning view name `index` and adding `sensors` (from the repository) to the model
- [x] 4.2 Create `src/main/resources/templates/index.html` containing: page shell, the filter form (sensor `<select>` populated by Thymeleaf, `<input type="datetime-local">` for `from` and `to`, submit button), an empty `<canvas id="chart">`, and a placeholder for a truncation notice
- [x] 4.3 Add a pinned Chart.js `<script src="https://cdn.jsdelivr.net/npm/chart.js@4.x.x/dist/chart.umd.min.js">` tag in the template (replace `4.x.x` with a concrete pinned version)
- [x] 4.4 Create `src/main/resources/static/js/app.js` that: initializes the from/to inputs to `now-24h` / `now`, intercepts form submit (`preventDefault`), calls `fetch('/api/readings?...')`, parses JSON, and renders/updates the Chart.js line chart with `t` on the X axis and `v` on the Y axis; shows a truncation notice when `truncated === true`; shows a "no data" indication when `points` is empty
- [x] 4.5 Create `src/main/resources/static/css/app.css` with minimalistic styling (form layout, canvas sizing) and link it from the template

## 5. Configuration and integration

- [x] 5.1 Verify `application.properties` does not need changes; if needed, set a sensible `server.port` default (leave Spring's `8080` if no conflict)
- [x] 5.2 Confirm the application keeps running as a web server after the batch job completes (covered by `IndexPageIntegrationTest`, which boots the full app on a random port and successfully serves `GET /`)
- [ ] 5.3 Smoke-test the UI in a browser: load `/`, pick a sensor, submit, see a chart; pick an empty range, see "no data"; pick a wide range and confirm the truncation notice appears when applicable *(requires interactive browser; not executed by the agent)*

## 6. Tests and verification

- [x] 6.1 Add a `@SpringBootTest(webEnvironment = RANDOM_PORT)` test that boots the app and asserts `GET /` returns `200` and contains `<canvas id="chart"`
- [x] 6.2 Run `./mvnw test` and confirm all new and existing tests pass (31/31 pass)
- [x] 6.3 Run `./mvnw -q package` and confirm the build is clean
