## 1. Project setup

- [ ] 1.1 Add `spring-boot-starter-web` and `spring-boot-starter-thymeleaf` dependencies to `pom.xml`
- [ ] 1.2 Run `./mvnw -q -DskipTests package` to confirm the build succeeds with the new dependencies and the application still starts

## 2. Read repository

- [ ] 2.1 Create package `org.example.sdd.repository` and class `TemperatureReadingRepository` annotated `@Repository`, with a `JdbcClient` dependency
- [ ] 2.2 Implement `List<String> findDistinctSensorNames()` returning distinct `name` values from `temperature_reading`, sorted ascending
- [ ] 2.3 Implement `List<TemperatureReading> findByNameAndRange(String name, LocalDateTime from, LocalDateTime to, int limit)` selecting rows where `name = ? AND datetime BETWEEN ? AND ?` ordered by `datetime ASC`, capped by `limit`
- [ ] 2.4 Add a unit/integration test (Testcontainers MySQL or H2) covering: distinct sensor list, in-range query, empty range, ordering, and `limit` cap

## 3. JSON API (`/api/**`)

- [ ] 3.1 Create package `org.example.sdd.web` and DTO records: `ReadingPoint(LocalDateTime t, BigDecimal v)` and `ReadingsResponse(String name, List<ReadingPoint> points, boolean truncated)`
- [ ] 3.2 Create `TemperatureApiController` annotated `@RestController` with base path `/api`
- [ ] 3.3 Implement `GET /api/sensors` returning `List<String>` from `findDistinctSensorNames()`
- [ ] 3.4 Implement `GET /api/readings` accepting `name` (required), `from` (optional, ISO local datetime), `to` (optional, ISO local datetime); when `from`/`to` are missing, default to "now − 24h" / "now"
- [ ] 3.5 Apply `MAX_POINTS = 5000` cap; build the `ReadingsResponse` with `truncated = true` when the underlying result hit the cap
- [ ] 3.6 Ensure missing `name` returns `400 Bad Request` and invalid datetime returns `400 Bad Request` (rely on Spring's default `MethodArgumentTypeMismatchException` handling)
- [ ] 3.7 Add `@WebMvcTest(TemperatureApiController.class)` slice tests covering: happy path, defaults applied, missing `name` → 400, invalid datetime → 400, unknown sensor → empty `points`, truncated flag

## 4. Thymeleaf page and static assets

- [ ] 4.1 Create `org.example.sdd.web.PageController` with `GET "/"` returning view name `index` and adding `sensors` (from the repository) to the model
- [ ] 4.2 Create `src/main/resources/templates/index.html` containing: page shell, the filter form (sensor `<select>` populated by Thymeleaf, `<input type="datetime-local">` for `from` and `to`, submit button), an empty `<canvas id="chart">`, and a placeholder for a truncation notice
- [ ] 4.3 Add a pinned Chart.js `<script src="https://cdn.jsdelivr.net/npm/chart.js@4.x.x/dist/chart.umd.min.js">` tag in the template (replace `4.x.x` with a concrete pinned version)
- [ ] 4.4 Create `src/main/resources/static/js/app.js` that: initializes the from/to inputs to `now-24h` / `now`, intercepts form submit (`preventDefault`), calls `fetch('/api/readings?...')`, parses JSON, and renders/updates the Chart.js line chart with `t` on the X axis and `v` on the Y axis; shows a truncation notice when `truncated === true`; shows a "no data" indication when `points` is empty
- [ ] 4.5 Create `src/main/resources/static/css/app.css` with minimalistic styling (form layout, canvas sizing) and link it from the template

## 5. Configuration and integration

- [ ] 5.1 Verify `application.properties` does not need changes; if needed, set a sensible `server.port` default (leave Spring's `8080` if no conflict)
- [ ] 5.2 Confirm the application keeps running as a web server after the batch job completes (manual run: `./mvnw spring-boot:run`, then `curl http://localhost:8080/`)
- [ ] 5.3 Smoke-test the UI in a browser: load `/`, pick a sensor, submit, see a chart; pick an empty range, see "no data"; pick a wide range and confirm the truncation notice appears when applicable

## 6. Tests and verification

- [ ] 6.1 Add a `@SpringBootTest(webEnvironment = RANDOM_PORT)` test that boots the app and asserts `GET /` returns `200` and contains `<canvas id="chart"`
- [ ] 6.2 Run `./mvnw test` and confirm all new and existing tests pass
- [ ] 6.3 Run `./mvnw -q package` and confirm the build is clean
