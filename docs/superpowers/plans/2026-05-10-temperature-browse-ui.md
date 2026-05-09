# Temperature Browse UI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a minimalistic Spring Web + Thymeleaf page at `/` that lets a user pick one sensor and a time range (24h / 7d / 30d / All / custom), then renders a Chart.js line plot of temperature vs. time backed by a JSON API over the existing `temperature_reading` MySQL table.

**Architecture:** Thymeleaf renders a static shell; a JSON API (`/api/sensors`, `/api/readings`) backed by `JdbcClient` over the existing table feeds Chart.js via plain `fetch()` calls. No JPA, no build step for assets, Chart.js loaded from CDN. Unique index `(name, datetime)` already covers the read query.

**Tech Stack:** Spring Boot 4.0.6, Java 21, Spring Web (new), Thymeleaf (new), `JdbcClient` (already on classpath via `spring-boot-starter-batch-jdbc`), MySQL via Testcontainers in tests, Chart.js 4.x + chartjs-adapter-date-fns from jsDelivr CDN.

**Spec:** `docs/superpowers/specs/2026-05-10-temperature-browse-ui-design.md`

---

## File Structure

| Path | Responsibility |
|------|----------------|
| `pom.xml` | Add `spring-boot-starter-web` and `spring-boot-starter-thymeleaf`. |
| `src/main/java/org/example/sdd/web/dto/ReadingPoint.java` | Record `(String t, BigDecimal v)` — single chart data point. |
| `src/main/java/org/example/sdd/web/dto/ReadingsResponse.java` | Record `(String sensor, LocalDateTime from, LocalDateTime to, int count, boolean capped, List<ReadingPoint> points)` — `/api/readings` response body. |
| `src/main/java/org/example/sdd/web/ReadingsPage.java` | Internal record `(List<TemperatureReading> rows, boolean capped)` returned by repository. |
| `src/main/java/org/example/sdd/web/ReadingsRepository.java` | `@Repository` wrapping `JdbcClient`. Methods: `listSensors()`, `findReadings(name, from, to, limit)`. |
| `src/main/java/org/example/sdd/web/ReadingsApiController.java` | `@RestController` for `/api/sensors` and `/api/readings`. |
| `src/main/java/org/example/sdd/web/ApiExceptionHandler.java` | `@RestControllerAdvice` mapping bad params → `400 {error: "..."}`. |
| `src/main/java/org/example/sdd/web/UiController.java` | `@Controller` with `GET /` → view `"index"`. |
| `src/main/resources/templates/index.html` | Thymeleaf shell — sensor select, presets, from/to inputs, Show button, banner area, canvas, Chart.js CDN scripts, link to `app.js` and `app.css`. |
| `src/main/resources/static/app.css` | Minimal layout. |
| `src/main/resources/static/app.js` | Browser controller: load sensors, wire presets, Show button → fetch + Chart.js. |
| `src/test/java/org/example/sdd/web/ReadingsRepositoryTest.java` | `@SpringBootTest` + Testcontainers MySQL — repository against real DB. |
| `src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java` | `@WebMvcTest` with mocked `ReadingsRepository` — API contract + validation. |
| `src/test/java/org/example/sdd/web/UiControllerTest.java` | `@WebMvcTest` for `UiController`. |

---

## Task 1: Add Web + Thymeleaf starters to Maven

**Files:**
- Modify: `pom.xml` (add two `<dependency>` blocks)

- [ ] **Step 1: Edit `pom.xml`**

Insert these two dependency blocks immediately before the closing `</dependencies>` tag (after the existing `testcontainers-mysql` block; the order inside `<dependencies>` doesn't matter to Maven, but grouping main-scope deps before test-scope is conventional — feel free to insert just after the `mysql-connector-j` runtime block):

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-thymeleaf</artifactId>
</dependency>
```

- [ ] **Step 2: Verify the project still compiles and existing tests still pass**

Run:
```bash
./mvnw -q -DskipITs=false test
```
Expected: BUILD SUCCESS. All existing tests in `TemperatureImportJobTest` and `ApplicationTests` continue to pass.

- [ ] **Step 3: Commit**

```bash
git add pom.xml
git commit -m "chore: add spring-web and thymeleaf starters for browse UI"
```

---

## Task 2: Create `ReadingPoint` and `ReadingsResponse` DTO records

**Files:**
- Create: `src/main/java/org/example/sdd/web/dto/ReadingPoint.java`
- Create: `src/main/java/org/example/sdd/web/dto/ReadingsResponse.java`

These are pure data records with no behavior; their shape is verified by `ReadingsApiControllerTest` in later tasks. We create them now so subsequent tasks can compile.

- [ ] **Step 1: Create `ReadingPoint.java`**

```java
package org.example.sdd.web.dto;

import java.math.BigDecimal;

public record ReadingPoint(String t, BigDecimal v) {
}
```

- [ ] **Step 2: Create `ReadingsResponse.java`**

```java
package org.example.sdd.web.dto;

import java.util.List;

public record ReadingsResponse(
        String sensor,
        String from,
        String to,
        int count,
        boolean capped,
        List<ReadingPoint> points) {
}
```

> **Why `from`/`to` are `String`:** Jackson's default serialization for `LocalDateTime` uses `DateTimeFormatter.ISO_LOCAL_DATE_TIME`, which **omits the seconds component when it is zero** — `LocalDateTime.parse("2024-01-15T00:00:00")` serializes as `"2024-01-15T00:00"`. The spec promises a consistent `yyyy-MM-ddTHH:mm:ss` shape. Holding these fields as pre-formatted strings (set in the controller with an explicit formatter) avoids fighting Jackson's format optionality.

- [ ] **Step 3: Verify compilation**

Run:
```bash
./mvnw -q compile
```
Expected: BUILD SUCCESS.

- [ ] **Step 4: Commit**

```bash
git add src/main/java/org/example/sdd/web/dto/ReadingPoint.java \
        src/main/java/org/example/sdd/web/dto/ReadingsResponse.java
git commit -m "feat: add reading-response DTO records"
```

---

## Task 3: TDD `ReadingsRepository.listSensors()`

**Files:**
- Create (test first): `src/test/java/org/example/sdd/web/ReadingsRepositoryTest.java`
- Create: `src/main/java/org/example/sdd/web/ReadingsRepository.java`

The repository will use `JdbcClient`. We follow the project's established test pattern: `@SpringBootTest + @Import(TestcontainersConfiguration.class)` (see `TemperatureImportJobTest` for the precedent), seeding rows with `JdbcTemplate.execute(...)`.

- [ ] **Step 1: Write the failing tests**

Create `src/test/java/org/example/sdd/web/ReadingsRepositoryTest.java`:

```java
package org.example.sdd.web;

import org.example.sdd.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ReadingsRepositoryTest {

    @Autowired
    ReadingsRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clean() {
        jdbcTemplate.execute("DELETE FROM temperature_reading");
    }

    @Test
    void listSensors_returnsEmptyList_whenTableEmpty() {
        assertThat(repository.listSensors()).isEmpty();
    }

    @Test
    void listSensors_returnsDistinctSortedNames() {
        jdbcTemplate.execute("INSERT INTO temperature_reading (name, datetime, temp) VALUES " +
                "('SensorB', '2024-01-15 10:00:00', 20.0), " +
                "('SensorA', '2024-01-15 10:00:00', 21.0), " +
                "('SensorB', '2024-01-15 11:00:00', 22.0), " +
                "('SensorC', '2024-01-15 10:00:00', 23.0)");

        List<String> sensors = repository.listSensors();

        assertThat(sensors).containsExactly("SensorA", "SensorB", "SensorC");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run:
```bash
./mvnw -q -Dtest=ReadingsRepositoryTest test
```
Expected: COMPILATION FAILURE — `ReadingsRepository` does not exist yet. (Compile errors are an acceptable RED state for a class that doesn't yet exist.)

- [ ] **Step 3: Create the minimal `ReadingsRepository`**

Create `src/main/java/org/example/sdd/web/ReadingsRepository.java`:

```java
package org.example.sdd.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class ReadingsRepository {

    private final JdbcClient jdbcClient;

    public ReadingsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<String> listSensors() {
        return jdbcClient.sql("SELECT DISTINCT name FROM temperature_reading ORDER BY name ASC")
                .query(String.class)
                .list();
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run:
```bash
./mvnw -q -Dtest=ReadingsRepositoryTest test
```
Expected: 2 tests pass, 0 failures.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/org/example/sdd/web/ReadingsRepository.java \
        src/test/java/org/example/sdd/web/ReadingsRepositoryTest.java
git commit -m "feat(web): add ReadingsRepository.listSensors with tests"
```

---

## Task 4: Add `ReadingsPage` record and TDD `ReadingsRepository.findReadings()`

**Files:**
- Create: `src/main/java/org/example/sdd/web/ReadingsPage.java`
- Modify (test): `src/test/java/org/example/sdd/web/ReadingsRepositoryTest.java` — add tests
- Modify: `src/main/java/org/example/sdd/web/ReadingsRepository.java` — add `findReadings`

- [ ] **Step 1: Create `ReadingsPage.java`**

```java
package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;

import java.util.List;

public record ReadingsPage(List<TemperatureReading> rows, boolean capped) {
}
```

- [ ] **Step 2: Add failing tests to `ReadingsRepositoryTest.java`**

Append the following test methods inside `ReadingsRepositoryTest` (before the final `}`). Add `import java.time.LocalDateTime;` at the top with the other imports.

```java
    @Test
    void findReadings_returnsEmptyPage_whenNoMatches() {
        ReadingsPage page = repository.findReadings(
                "SensorA",
                LocalDateTime.parse("2024-01-15T00:00:00"),
                LocalDateTime.parse("2024-01-16T00:00:00"),
                5001);

        assertThat(page.rows()).isEmpty();
        assertThat(page.capped()).isFalse();
    }

    @Test
    void findReadings_filtersBySensorAndRange_andOrdersByDatetimeAsc() {
        jdbcTemplate.execute("INSERT INTO temperature_reading (name, datetime, temp) VALUES " +
                // SensorA in range, out of order
                "('SensorA', '2024-01-15 11:00:00', 21.5), " +
                "('SensorA', '2024-01-15 09:00:00', 21.0), " +
                "('SensorA', '2024-01-15 10:00:00', 21.2), " +
                // SensorA out of range
                "('SensorA', '2024-01-14 09:00:00', 20.0), " +
                "('SensorA', '2024-01-16 09:00:00', 22.0), " +
                // Different sensor, in range
                "('SensorB', '2024-01-15 10:00:00', 30.0)");

        ReadingsPage page = repository.findReadings(
                "SensorA",
                LocalDateTime.parse("2024-01-15T00:00:00"),
                LocalDateTime.parse("2024-01-15T23:59:59"),
                5001);

        assertThat(page.rows())
                .extracting(r -> r.datetime().toString())
                .containsExactly(
                        "2024-01-15T09:00",
                        "2024-01-15T10:00",
                        "2024-01-15T11:00");
        assertThat(page.capped()).isFalse();
    }

    @Test
    void findReadings_setsCapped_whenMoreThanDisplayLimitAvailable() {
        // displayLimit semantics: caller asks for up to N displayed rows.
        // Repo fetches N+1 internally; if the SQL returns N+1, set capped=true and trim back to N.
        // Insert 6 rows; ask for displayLimit=5 -> capped=true, returns exactly 5 rows.
        for (int i = 0; i < 6; i++) {
            jdbcTemplate.update(
                    "INSERT INTO temperature_reading (name, datetime, temp) VALUES (?, ?, ?)",
                    "SensorA",
                    LocalDateTime.parse("2024-01-15T10:00:00").plusMinutes(i),
                    20.0 + i);
        }

        ReadingsPage page = repository.findReadings(
                "SensorA",
                LocalDateTime.parse("2024-01-15T00:00:00"),
                LocalDateTime.parse("2024-01-15T23:59:59"),
                5);

        assertThat(page.rows()).hasSize(5);
        assertThat(page.capped()).isTrue();
    }

    @Test
    void findReadings_notCapped_whenExactlyDisplayLimitAvailable() {
        // Boundary: displayLimit==available rows -> not capped (caller can show everything).
        for (int i = 0; i < 5; i++) {
            jdbcTemplate.update(
                    "INSERT INTO temperature_reading (name, datetime, temp) VALUES (?, ?, ?)",
                    "SensorA",
                    LocalDateTime.parse("2024-01-15T10:00:00").plusMinutes(i),
                    20.0 + i);
        }

        ReadingsPage page = repository.findReadings(
                "SensorA",
                LocalDateTime.parse("2024-01-15T00:00:00"),
                LocalDateTime.parse("2024-01-15T23:59:59"),
                5);

        assertThat(page.rows()).hasSize(5);
        assertThat(page.capped()).isFalse();
    }
```

(Capping contract: the caller passes `displayLimit` — the maximum number of rows it intends to show. The repository fetches `displayLimit + 1` rows internally so it can detect "there's more"; if `SQL` returns more than `displayLimit`, the first `displayLimit` rows are returned with `capped = true`. The production controller passes `displayLimit = 5000`, so a capped response carries 5000 rows.)

- [ ] **Step 3: Run tests to verify they fail**

Run:
```bash
./mvnw -q -Dtest=ReadingsRepositoryTest test
```
Expected: COMPILATION FAILURE — `ReadingsRepository.findReadings` does not exist.

- [ ] **Step 4: Implement `findReadings` in `ReadingsRepository`**

Replace the contents of `src/main/java/org/example/sdd/web/ReadingsRepository.java` with:

```java
package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class ReadingsRepository {

    private final JdbcClient jdbcClient;

    public ReadingsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<String> listSensors() {
        return jdbcClient.sql("SELECT DISTINCT name FROM temperature_reading ORDER BY name ASC")
                .query(String.class)
                .list();
    }

    public ReadingsPage findReadings(String sensor,
                                     LocalDateTime from,
                                     LocalDateTime to,
                                     int displayLimit) {
        List<TemperatureReading> rows = jdbcClient.sql("""
                SELECT name, datetime, temp
                FROM temperature_reading
                WHERE name = :sensor
                  AND datetime BETWEEN :from AND :to
                ORDER BY datetime ASC
                LIMIT :limit
                """)
                .param("sensor", sensor)
                .param("from", from)
                .param("to", to)
                .param("limit", displayLimit + 1)
                .query((rs, rowNum) -> new TemperatureReading(
                        rs.getString("name"),
                        rs.getTimestamp("datetime").toLocalDateTime(),
                        rs.getBigDecimal("temp")))
                .list();

        if (rows.size() > displayLimit) {
            return new ReadingsPage(rows.subList(0, displayLimit), true);
        }
        return new ReadingsPage(rows, false);
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run:
```bash
./mvnw -q -Dtest=ReadingsRepositoryTest test
```
Expected: 6 tests pass, 0 failures.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/org/example/sdd/web/ReadingsPage.java \
        src/main/java/org/example/sdd/web/ReadingsRepository.java \
        src/test/java/org/example/sdd/web/ReadingsRepositoryTest.java
git commit -m "feat(web): add ReadingsRepository.findReadings with capped logic"
```

---

## Task 5: TDD `GET /api/sensors`

**Files:**
- Create (test first): `src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java`
- Create: `src/main/java/org/example/sdd/web/ReadingsApiController.java`

- [ ] **Step 1: Write the failing test**

Create `src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java`:

```java
package org.example.sdd.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReadingsApiController.class)
class ReadingsApiControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    ReadingsRepository repository;

    @Test
    void getSensors_returnsJsonArray() throws Exception {
        when(repository.listSensors()).thenReturn(List.of("SensorA", "SensorB"));

        mockMvc.perform(get("/api/sensors"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0]").value("SensorA"))
                .andExpect(jsonPath("$[1]").value("SensorB"));
    }

    @Test
    void getSensors_returnsEmptyArray_whenRepositoryEmpty() throws Exception {
        when(repository.listSensors()).thenReturn(List.of());

        mockMvc.perform(get("/api/sensors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
```

> **Note on `@MockBean`:** Spring Boot 4.x deprecates `@MockBean` in favor of `@MockitoBean` (`org.springframework.test.context.bean.override.mockito.MockitoBean`). If `@MockBean` warns or fails to import, replace the import with `org.springframework.test.context.bean.override.mockito.MockitoBean` and the annotation with `@MockitoBean` — same semantics.

- [ ] **Step 2: Run test to verify it fails**

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: COMPILATION FAILURE — `ReadingsApiController` does not exist.

- [ ] **Step 3: Create the controller**

Create `src/main/java/org/example/sdd/web/ReadingsApiController.java`:

```java
package org.example.sdd.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReadingsApiController {

    private final ReadingsRepository repository;

    public ReadingsApiController(ReadingsRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/sensors")
    public List<String> getSensors() {
        return repository.listSensors();
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: 2 tests pass.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/org/example/sdd/web/ReadingsApiController.java \
        src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java
git commit -m "feat(web): add GET /api/sensors"
```

---

## Task 6: TDD `GET /api/readings` — happy path

**Files:**
- Modify (test): `src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java`
- Modify: `src/main/java/org/example/sdd/web/ReadingsApiController.java`

- [ ] **Step 1: Add the failing test**

Append the following imports if not already present:

```java
import org.example.sdd.model.TemperatureReading;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
```

Add the test inside `ReadingsApiControllerTest`:

```java
    @Test
    void getReadings_happyPath_returnsResponse() throws Exception {
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.eq("SensorA"),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-15T00:00:00")),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-16T00:00:00")),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(List.of(
                        new TemperatureReading("SensorA", LocalDateTime.parse("2024-01-15T10:00:00"), new BigDecimal("21.50")),
                        new TemperatureReading("SensorA", LocalDateTime.parse("2024-01-15T11:00:00"), new BigDecimal("21.70"))),
                        false));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sensor").value("SensorA"))
                .andExpect(jsonPath("$.from").value("2024-01-15T00:00:00"))
                .andExpect(jsonPath("$.to").value("2024-01-16T00:00:00"))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.capped").value(false))
                .andExpect(jsonPath("$.points[0].t").value("2024-01-15T10:00:00"))
                .andExpect(jsonPath("$.points[0].v").value(21.50))
                .andExpect(jsonPath("$.points[1].t").value("2024-01-15T11:00:00"))
                .andExpect(jsonPath("$.points[1].v").value(21.70));
    }

    @Test
    void getReadings_acceptsDatetimeWithoutSeconds() throws Exception {
        // <input type="datetime-local"> emits yyyy-MM-ddTHH:mm — no seconds.
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.eq("SensorA"),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-15T00:00:00")),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-16T00:00:00")),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(List.of(), false));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-15T00:00")
                        .param("to", "2024-01-16T00:00"))
                .andExpect(status().isOk());
    }
```

The Spring Boot default `LocalDateTime` JSON serialization uses ISO-8601 with seconds (`2024-01-15T10:00:00`), assuming `spring.jackson.serialization.write-dates-as-timestamps=false` (the default). The `points[*].t` field is a plain `String` so format is exact.

- [ ] **Step 2: Run tests to verify they fail**

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: 2 new tests fail with `404` (no handler for `/api/readings`).

- [ ] **Step 3: Implement the endpoint**

Replace `src/main/java/org/example/sdd/web/ReadingsApiController.java` with:

```java
package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.example.sdd.web.dto.ReadingPoint;
import org.example.sdd.web.dto.ReadingsResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ReadingsApiController {

    private static final int DISPLAY_LIMIT = 5000;
    private static final java.time.format.DateTimeFormatter ISO_SECONDS =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final ReadingsRepository repository;

    public ReadingsApiController(ReadingsRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/sensors")
    public List<String> getSensors() {
        return repository.listSensors();
    }

    @GetMapping("/readings")
    public ReadingsResponse getReadings(
            @RequestParam("sensor") String sensor,
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {

        if (sensor == null || sensor.isBlank()) {
            throw new IllegalArgumentException("'sensor' is required");
        }
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("'from' must be before 'to'");
        }

        ReadingsPage page = repository.findReadings(sensor, from, to, DISPLAY_LIMIT);
        List<ReadingPoint> points = page.rows().stream()
                .map(r -> new ReadingPoint(ISO_SECONDS.format(r.datetime()), r.temp()))
                .toList();
        return new ReadingsResponse(
                sensor,
                ISO_SECONDS.format(from),
                ISO_SECONDS.format(to),
                points.size(),
                page.capped(),
                points);
    }
}
```

> **Capping note:** The repository contract says `findReadings(name, from, to, displayLimit)` returns at most `displayLimit` rows; if more were available, `capped` is `true`. The controller passes `DISPLAY_LIMIT = 5000`, so a capped response carries 5000 rows — matching the spec's "5000 points" target.

- [ ] **Step 4: Run tests to verify they pass**

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: 4 tests pass.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/org/example/sdd/web/ReadingsApiController.java \
        src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java
git commit -m "feat(web): add GET /api/readings happy path"
```

---

## Task 7: TDD `capped` flag and zero-rows behavior on `/api/readings`

**Files:**
- Modify (test): `src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java`

- [ ] **Step 1: Add failing tests**

Inside `ReadingsApiControllerTest`, add:

```java
    @Test
    void getReadings_zeroRows_returnsEmptyPointsAndCappedFalse() throws Exception {
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(List.of(), false));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorX")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0))
                .andExpect(jsonPath("$.capped").value(false))
                .andExpect(jsonPath("$.points.length()").value(0));
    }

    @Test
    void getReadings_cappedRepositoryResponse_isReflectedInJson() throws Exception {
        // Repository says capped=true with 5000 rows (its contract for limit=5001).
        java.util.List<TemperatureReading> manyRows = new java.util.ArrayList<>(5000);
        for (int i = 0; i < 5000; i++) {
            manyRows.add(new TemperatureReading(
                    "SensorA",
                    LocalDateTime.parse("2024-01-15T00:00:00").plusSeconds(i),
                    new BigDecimal("20.00")));
        }
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.eq("SensorA"),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(manyRows, true));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(5000))
                .andExpect(jsonPath("$.capped").value(true));
    }
```

- [ ] **Step 2: Run tests to verify they pass**

The controller from Task 6 already implements this — these tests should pass without code changes.

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: 6 tests pass.

> **If a test unexpectedly fails:** the controller's `points.size()` count or its `capped` propagation is wrong; fix until green.

- [ ] **Step 3: Commit**

```bash
git add src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java
git commit -m "test(web): cover zero-rows and capped responses on /api/readings"
```

---

## Task 8: TDD validation errors and `ApiExceptionHandler`

**Files:**
- Modify (test): `src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java`
- Create: `src/main/java/org/example/sdd/web/ApiExceptionHandler.java`

- [ ] **Step 1: Add failing tests**

Inside `ReadingsApiControllerTest`, add:

```java
    @Test
    void getReadings_missingSensor_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void getReadings_blankSensor_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("sensor", "  ")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("'sensor' is required"));
    }

    @Test
    void getReadings_unparseableDatetime_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "not-a-date")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void getReadings_fromNotBeforeTo_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-16T00:00:00")
                        .param("to", "2024-01-15T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("'from' must be before 'to'"));
    }
```

We need `@WebMvcTest` to pick up the `@RestControllerAdvice`. By default `@WebMvcTest(ReadingsApiController.class)` already registers global advice classes from the same package. If your run shows the advice missing, switch the slice annotation to `@WebMvcTest(controllers = ReadingsApiController.class)` or import explicitly: `@Import(ApiExceptionHandler.class)`.

- [ ] **Step 2: Run tests to verify they fail**

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: the four new tests fail (missing-sensor → 400 expected, gets 200/500; bad datetime → 400 expected, gets 500 with raw exception; etc.).

- [ ] **Step 3: Create `ApiExceptionHandler`**

Create `src/main/java/org/example/sdd/web/ApiExceptionHandler.java`:

```java
package org.example.sdd.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

@RestControllerAdvice(assignableTypes = ReadingsApiController.class)
public class ApiExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> illegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> missingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "'" + ex.getParameterName() + "' is required"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> typeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "invalid datetime: " + ex.getName()));
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run:
```bash
./mvnw -q -Dtest=ReadingsApiControllerTest test
```
Expected: 10 tests pass.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/org/example/sdd/web/ApiExceptionHandler.java \
        src/test/java/org/example/sdd/web/ReadingsApiControllerTest.java
git commit -m "feat(web): map validation failures to 400 with error JSON"
```

---

## Task 9: TDD `UiController` and minimal `index.html`

**Files:**
- Create (test first): `src/test/java/org/example/sdd/web/UiControllerTest.java`
- Create: `src/main/java/org/example/sdd/web/UiController.java`
- Create: `src/main/resources/templates/index.html`

- [ ] **Step 1: Write the failing test**

Create `src/test/java/org/example/sdd/web/UiControllerTest.java`:

```java
package org.example.sdd.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(UiController.class)
class UiControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void getRoot_returns200_indexView_andContainsCanvasAndAppJs() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"chart\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/app.js")));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run:
```bash
./mvnw -q -Dtest=UiControllerTest test
```
Expected: COMPILATION FAILURE — `UiController` does not exist.

- [ ] **Step 3: Create `UiController`**

Create `src/main/java/org/example/sdd/web/UiController.java`:

```java
package org.example.sdd.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class UiController {

    @GetMapping("/")
    public String index() {
        return "index";
    }
}
```

- [ ] **Step 4: Create minimal `index.html`**

Create `src/main/resources/templates/index.html`:

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org" lang="en">
<head>
    <meta charset="UTF-8">
    <title>Temperature browser</title>
</head>
<body>
    <canvas id="chart"></canvas>
    <script src="/app.js"></script>
</body>
</html>
```

- [ ] **Step 5: Run test to verify it passes**

Run:
```bash
./mvnw -q -Dtest=UiControllerTest test
```
Expected: 1 test passes.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/org/example/sdd/web/UiController.java \
        src/main/resources/templates/index.html \
        src/test/java/org/example/sdd/web/UiControllerTest.java
git commit -m "feat(web): add UiController and minimal index template"
```

---

## Task 10: Build out `index.html` (full shell) and `app.css`

**Files:**
- Modify: `src/main/resources/templates/index.html`
- Create: `src/main/resources/static/app.css`

This task adds the full UI shell. There are no Java tests for the static markup beyond the canvas/script presence asserted in Task 9, which still holds. Manual verification is via the running app in Task 12.

- [ ] **Step 1: Replace `index.html` with the full shell**

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org" lang="en">
<head>
    <meta charset="UTF-8">
    <title>Temperature browser</title>
    <link rel="stylesheet" href="/app.css">
    <script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.4/dist/chart.umd.min.js"></script>
    <script src="https://cdn.jsdelivr.net/npm/date-fns@3.6.0/index.min.js"></script>
    <script src="https://cdn.jsdelivr.net/npm/chartjs-adapter-date-fns@3.0.0/dist/chartjs-adapter-date-fns.bundle.min.js"></script>
</head>
<body>
    <header>
        <h1>Temperature browser</h1>
    </header>
    <main>
        <form id="filters" onsubmit="return false;">
            <label>
                Sensor
                <select id="sensor"></select>
            </label>

            <fieldset class="presets">
                <legend>Range</legend>
                <button type="button" data-preset="24h">24h</button>
                <button type="button" data-preset="7d">7d</button>
                <button type="button" data-preset="30d">30d</button>
                <button type="button" data-preset="all">All</button>
            </fieldset>

            <label>
                From
                <input type="datetime-local" id="from" step="1">
            </label>
            <label>
                To
                <input type="datetime-local" id="to" step="1">
            </label>

            <button type="button" id="show">Show</button>
        </form>

        <p id="banner" role="status"></p>

        <canvas id="chart" width="900" height="400"></canvas>
    </main>
    <script src="/app.js"></script>
</body>
</html>
```

- [ ] **Step 2: Create `app.css`**

Create `src/main/resources/static/app.css`:

```css
* { box-sizing: border-box; }

body {
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
    margin: 0;
    color: #1f2937;
    background: #f9fafb;
}

header {
    padding: 1rem 1.5rem;
    background: #111827;
    color: white;
}

header h1 { margin: 0; font-size: 1.25rem; }

main {
    max-width: 1024px;
    margin: 1.5rem auto;
    padding: 0 1.5rem;
}

#filters {
    display: flex;
    flex-wrap: wrap;
    gap: 0.75rem 1rem;
    align-items: end;
    margin-bottom: 1rem;
    padding: 1rem;
    background: white;
    border: 1px solid #e5e7eb;
    border-radius: 6px;
}

#filters label {
    display: flex;
    flex-direction: column;
    font-size: 0.85rem;
    gap: 0.25rem;
}

.presets {
    border: 1px solid #e5e7eb;
    border-radius: 6px;
    padding: 0.25rem 0.5rem 0.5rem;
}

.presets legend { font-size: 0.85rem; padding: 0 0.25rem; }

button {
    cursor: pointer;
    border: 1px solid #d1d5db;
    background: white;
    border-radius: 4px;
    padding: 0.4rem 0.75rem;
    font-size: 0.9rem;
}

button:hover { background: #f3f4f6; }

#show {
    background: #2563eb;
    color: white;
    border-color: #1d4ed8;
}

#show:hover { background: #1d4ed8; }

#banner {
    margin: 0 0 1rem;
    min-height: 1.5em;
    color: #b45309;
}

#banner.error { color: #b91c1c; }

#chart {
    background: white;
    border: 1px solid #e5e7eb;
    border-radius: 6px;
    width: 100%;
    height: 400px;
}
```

- [ ] **Step 3: Run all tests to make sure nothing regressed**

Run:
```bash
./mvnw -q test
```
Expected: BUILD SUCCESS, all tests pass (UiControllerTest assertions about `id="chart"` and `/app.js` still hold).

- [ ] **Step 4: Commit**

```bash
git add src/main/resources/templates/index.html \
        src/main/resources/static/app.css
git commit -m "feat(web): full UI shell with sensor select, presets and chart canvas"
```

---

## Task 11: Implement `app.js` (sensors, presets, fetch, chart, banners)

**Files:**
- Create: `src/main/resources/static/app.js`

This task introduces the browser controller. There are no automated JS tests in this project; we verify manually in Task 12.

- [ ] **Step 1: Create `app.js`**

```javascript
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
```

- [ ] **Step 2: Run all tests to make sure server-side still works**

Run:
```bash
./mvnw -q test
```
Expected: BUILD SUCCESS.

- [ ] **Step 3: Commit**

```bash
git add src/main/resources/static/app.js
git commit -m "feat(web): browser controller for sensor pick, presets, chart, banners"
```

---

## Task 12: Manual smoke test

**Files:** none modified — verification only.

This is the final acceptance check. The spec lists JS verification as manual.

- [ ] **Step 1: Start MySQL via docker compose (if not running)**

Run:
```bash
docker compose -f compose.yaml up -d
```

- [ ] **Step 2: Run the batch job once so there's data to browse**

Drop any sample CSV (e.g. one of the archived files) into `data/input/` then run the app's batch job. The simplest path: copy a known-good fixture into `data/input/` and run:

```bash
mkdir -p data/input
cp src/test/resources/csv/valid_data.csv data/input/
./mvnw -q spring-boot:run
```

Once the job logs the import summary, stop the app (`Ctrl+C`).

> If `spring.batch.job.enabled=true` triggers the import on startup, that's expected — the job will run once and the rows land in `temperature_reading`. Stopping the app is fine afterwards.

- [ ] **Step 3: Restart the app for the UI**

```bash
./mvnw -q spring-boot:run
```

- [ ] **Step 4: Verify the UI in a browser**

Open `http://localhost:8080/`. Verify each:

- Sensor dropdown is populated (non-empty fixture data → at least one sensor name).
- From/To inputs are prefilled to a 7-day window ending now.
- Click each preset button — values in `from` change accordingly; `to` is "now".
- Pick a sensor, click **Show** — chart renders. Banner shows "Showing N points."
- Open DevTools Network tab — confirm the `/api/readings` call's URL contains the chosen sensor and ISO datetimes.
- Pick a `from` later than `to`, click **Show** — banner turns red with `'from' must be before 'to'.` (client-side check).
- Manually craft a request `curl 'http://localhost:8080/api/readings?sensor=&from=2024-01-15T00:00:00&to=2024-01-16T00:00:00'` — should return `400 {"error":"'sensor' is required"}`.
- Set `from = 1970-01-01T00:00:00`, `to = now`, on a sensor with many points — observe whether banner shows the "showing first N points" warning if applicable. (For test fixtures this typically does not trigger.)

- [ ] **Step 5: Stop the app and confirm git status is clean**

`Ctrl+C` to stop. Run:
```bash
git status
```
Expected: only files you intend (none beyond `data/input/*`, `data/archive/*` rotation from running the batch job).

- [ ] **Step 6: Final all-tests run**

```bash
./mvnw -q test
```
Expected: BUILD SUCCESS, every test green.

- [ ] **Step 7: Final summary commit (if any small fixes were needed)**

If steps 4–5 revealed any tweak (e.g. adjust banner copy, fix CSS), make a small follow-up commit. Otherwise nothing to commit and the feature is done.

```bash
# only if tweaks were made
git add <files>
git commit -m "fix(web): <one-line description>"
```

---

## Acceptance summary (maps spec sections to tasks)

| Spec section | Covered in |
|--------------|------------|
| §3 User flow — page load, presets, Show | Task 9 (page), Task 10 (controls), Task 11 (JS) |
| §4.2 New files | Tasks 2–11 (each file a separate task) |
| §4.3 New Maven dependencies | Task 1 |
| §4.4 Frontend assets via CDN | Task 10 (`index.html` script tags) |
| §5 Data layer (`listSensors`, `findReadings`, capping at 5001) | Tasks 3, 4 |
| §6.1 `GET /api/sensors` contract | Task 5 |
| §6.2 `GET /api/readings` happy path | Task 6 |
| §6.2 capped + zero-rows | Task 7 |
| §6.2 validation errors | Task 8 |
| §7 Frontend behavior | Task 11 + Task 12 manual checks |
| §8 Edge cases (empty DB, zero rows, capped, bad params) | Tasks 7, 8, 11 |
| §9 Testing strategy | Tasks 3, 4 (repository); 5–8 (API); 9 (UI) |
