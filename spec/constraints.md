# Technical Constraints: Temperature CSV Import Batch Job

## Overview

Technical constraints for the temperature CSV-to-MySQL batch import feature.

- **Requirements**: [spec/requirements.md](requirements.md)
- **Acceptance Criteria**: [spec/acceptance_criteria.md](acceptance_criteria.md)
- **Proposal**: [spec/proposal.md](proposal.md)

**Tech stack**: Spring Boot 4.0.6 (verify availability; pin to latest confirmed release if unavailable), Spring Batch (JDBC), Flyway, MySQL, Testcontainers, Java 21, Maven.

---

## Project-Level Constraints

- Base package: `org.example.sdd`
- Build tool: Maven (existing `pom.xml`); MUST NOT add Gradle or change build tool.
- MUST NOT add dependencies beyond what is already in `pom.xml` unless strictly necessary for CSV parsing (e.g., OpenCSV). Prefer Spring Batch's built-in `FlatFileItemReader` to avoid extra dependencies.
- MUST use existing `Application.java` as the Spring Boot entry point; MUST NOT create a second `@SpringBootApplication` class.

---

## Feature-Level Constraints

### Project Structure

- MUST place all production code under `org.example.sdd` or sub-packages thereof.
- MUST organize code into logical sub-packages. Recommended structure:
  - `org.example.sdd.batch` — Spring Batch job configuration (job, step, reader, processor, writer beans).
  - `org.example.sdd.model` — Java record(s) for CSV row representation.
  - `org.example.sdd.listener` — Job/step listeners (e.g., summary logging listener).
- MUST place Flyway migration scripts under `src/main/resources/db/migration/` following Flyway naming convention (`V1__description.sql`).
- MUST NOT put batch configuration, model, and listener classes all in the root `org.example.sdd` package.
- SHOULD keep the number of packages small and proportional to feature size (3–5 packages maximum).

### Component Design

- MUST define a single Spring Batch `Job` bean for the temperature import.
- MUST use Spring Batch's chunk-oriented step (reader → processor → writer pattern).
- MUST use `FlatFileItemReader` (or a `MultiResourceItemReader` wrapping it) for CSV reading.
- MUST use a `JdbcBatchItemWriter` (or equivalent Spring Batch JDBC writer) for database inserts.
- MUST implement an `ItemProcessor` for validation and **intra-run** duplicate filtering logic (using an in-memory `Set<(name, datetime)>` spanning all files in the run).
- MUST use Java records for the CSV row data model (e.g., `TemperatureReading(String name, LocalDateTime datetime, BigDecimal temp)`).
- MUST implement a `JobExecutionListener` or `StepExecutionListener` to log the import summary.
- MUST define the database unique constraint `(name, datetime)` in a Flyway migration, not programmatically.
- SHOULD use `@Configuration` class(es) to define all Spring Batch beans.
- SHOULD use `BigDecimal` for temperature values to match `DECIMAL` column type.
- MUST NOT use JPA/Hibernate — use JDBC only (Spring Batch JDBC support).
- MUST NOT use traditional POJO classes with getters/setters for data objects; use Java records.

### Technology Decisions

- MUST use Spring Batch's `FlatFileItemReader` for CSV parsing (reason: already included via `spring-boot-starter-batch`, avoids extra dependencies).
- MUST use `MultiResourceItemReader` to process all `*.csv` files from the input directory (reason: requirement M2 — all files in one job run).
- MUST use Flyway for schema creation and migration (reason: `spring-boot-starter-flyway` already in `pom.xml`).
- MUST use `mysql-connector-j` as the JDBC driver (reason: already in `pom.xml`).
- MUST store temperature as `DECIMAL(5,2)` in MySQL (reason: requirement M5).
- MUST store datetime as `DATETIME` in MySQL (reason: ISO 8601 input, no timezone requirement).
- MUST configure the input directory path via `application.properties` (e.g., `app.input-dir`).
- MUST configure the archive directory path via `application.properties` (e.g., `app.archive-dir`).
- MUST move all processed CSV files from the input directory to the archive directory after successful job completion.
- MUST create the archive directory automatically if it does not exist.
- MUST configure chunk size via `application.properties` with a default of 100.
- SHOULD use Spring Batch's built-in skip mechanism (`faultTolerant().skip(...)`) for malformed row handling.
- MUST NOT use H2 or any in-memory database in any profile or configuration.
- MUST NOT use Spring Data JPA or any ORM.

### Code Style

- MUST use Java 21 language features where appropriate (records, pattern matching, text blocks, etc.).
- MUST use Java records instead of POJOs for all data transfer objects.
- MUST follow standard Java naming conventions: `PascalCase` for classes/records, `camelCase` for methods/fields, `UPPER_SNAKE_CASE` for constants.
- MUST use SLF4J (`LoggerFactory.getLogger(...)`) for all logging — no `System.out.println`.
- MUST use `private static final Logger` pattern for logger declarations.
- SHOULD keep methods short and focused (single responsibility).
- MUST NOT use `System.out` or `System.err` for any output.
- MUST NOT use wildcard imports (`import java.util.*`).

### Testing Strategy

- MUST write integration tests using Testcontainers with a real MySQL container.
- MUST use the existing `TestcontainersConfiguration` class for container setup.
- MUST NOT use H2 or any in-memory database substitute in tests.
- MUST test the following scenarios at minimum:
  - Normal import of valid CSV data (AC-1.1, AC-2.1)
  - Intra-file duplicate detection (AC-3.1)
  - Cross-file duplicate within a single run (AC-3.4)
  - Cross-run duplicate detection (AC-3.2)
  - All rows malformed — summary shows 0 inserted, 0 duplicates, N skipped (AC-5.4)
  - Malformed row skipping (AC-2.3, AC-2.4, AC-2.5)
  - Empty file handling (AC-6.2)
  - Extra columns ignored (AC-1.3)
  - Negative temperature values (AC-2.2)
- MUST place test CSV fixture files under `src/test/resources/` (e.g., `src/test/resources/csv/`).
- SHOULD use `@SpringBatchTest` annotation for batch job testing.
- SHOULD use `JobOperatorTestUtils` to launch jobs in tests (replaces deprecated `JobLauncherTestUtils` in Spring Batch 6.x; use `startJob()` instead of `launchJob()`).
- SHOULD verify database state after job execution using `JdbcTemplate` queries.
- MUST NOT mock the database — always use the real MySQL Testcontainer.
- MUST NOT use `@Disabled` or `@Ignored` to skip failing tests.

### Error Handling

- MUST use Spring Batch's fault-tolerant step configuration to skip malformed rows.
- MUST log each skipped row as a WARNING with enough context to identify the problematic row (file name, row number or content).
- MUST handle `DuplicateKeyException` (or equivalent) from the database gracefully — count as duplicate (cross-run safety net), do not fail the job.
- MUST aggregate duplicates detected by both the `ItemProcessor` (intra-run) and `DuplicateKeyException` (cross-run) into a single "duplicates detected" counter in the summary.
- MUST ensure the job completes with `COMPLETED` status even when some rows are skipped.
- MUST NOT silently swallow exceptions — all errors must be logged.
- MUST NOT let a single malformed row abort the entire job.

---

## Constraint-Criteria Cross-Reference

| Constraint Area | Affected Acceptance Criteria |
|---|---|
| Project Structure (packages) | All — structural foundation |
| `FlatFileItemReader` / `MultiResourceItemReader` | AC-1.1, AC-1.2, AC-1.3, AC-1.4, AC-6.2 |
| `ItemProcessor` for validation | AC-2.1, AC-2.2, AC-2.3, AC-2.4, AC-2.5 |
| Duplicate detection (processor + DB constraint) | AC-3.1, AC-3.2, AC-3.3, AC-3.4 |
| `JdbcBatchItemWriter` + Flyway migration | AC-4.1, AC-4.2, AC-4.3 |
| `JobExecutionListener` for summary | AC-5.1, AC-5.2, AC-5.3, AC-5.4 |
| Fault-tolerant step / skip policy | AC-2.3, AC-2.4, AC-2.5, AC-6.3 |
| File archival (move to archive dir) | AC-6.5, AC-6.6, AC-7.3 |
| Configuration properties | AC-7.1, AC-7.2, AC-7.3 |
| Testcontainers + test scenarios | AC-8.1, AC-8.2 |
| Java records / code style | AC-9.1, AC-9.2 |

---

## Open Decisions

| # | Decision | Options | Default if not decided |
|---|----------|---------|------------------------|
| OD-1 | Should an external CSV library (e.g., OpenCSV) be added, or rely solely on `FlatFileItemReader`? | (a) `FlatFileItemReader` only — simpler, no new deps. (b) OpenCSV — better RFC 4180 compliance for edge cases. | (a) `FlatFileItemReader` only |
| OD-2 | ~~Should processed files be renamed/moved after successful import to prevent reprocessing?~~ | **Decided**: Yes — move processed files into an archive directory after successful import. | N/A — resolved |
| OD-3 | Should Spring Batch metadata tables use a separate schema/prefix to avoid collision with application tables? | (a) Default schema — simpler. (b) Separate prefix — cleaner separation. | (a) Default schema |
