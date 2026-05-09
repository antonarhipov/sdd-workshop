# Requirements Analysis: Temperature CSV Import Batch Job

## Overview

Implement a Spring Batch job that imports temperature data from CSV files into a MySQL database using JDBC. The job reads from a preconfigured input directory, extracts specific columns, detects duplicates, and reports a summary.

---

## 1. AMBIGUITIES (Resolved)

| # | Ambiguity | Resolution |
|---|-----------|------------|
| A1 | "from CSV files" — single file or multiple? | **All CSV files** in the configured directory are processed in a single job run. |
| A2 | "duplicate entries should be reported and ignored" — duplicates within file, DB, or both? | **Both.** Rows duplicating a (name, datetime) pair within the file OR already existing in the database are skipped. |
| A3 | "Print the summary" — where? | **Application log** via SLF4J at INFO level. |
| A4 | "temp" column data type not specified | **DECIMAL** (floating-point Celsius values, e.g. 23.5). |
| A5 | Datetime format in CSV not specified | **ISO 8601** format (`2024-01-15T10:30:00`). |
| A6 | CSV format details (delimiter, header, quoting) | **Standard CSV**: comma-delimited, first row is header, RFC 4180 quoting. |
| A7 | How to handle malformed/invalid rows | **Skip and log** — skip invalid rows with a warning, continue processing. |

---

## 2. MISSING INFORMATION (Now Specified)

| # | Item | Decision |
|---|------|----------|
| M1 | CSV file location | Preconfigured directory (e.g., configurable via `application.properties`). |
| M2 | Multiple file handling | Process all `*.csv` files found in the input directory per job run. |
| M3 | Error/fault tolerance strategy | Skip malformed rows, log warnings, continue. Include skipped count in summary. |
| M4 | Database table name | Not specified — use a sensible default (e.g., `temperature_reading`). |
| M5 | DECIMAL precision for temp column | `DECIMAL(5,2)` — valid range -999.99 to 999.99 (sufficient for Earth surface temperatures). |
| M6 | Chunk/commit interval size | Not specified — use Spring Batch default or a reasonable value (e.g., 100). |

---

## 3. IMPLICIT ASSUMPTIONS

| # | Assumption | Impact |
|---|------------|--------|
| IA1 | The CSV header row column names match exactly: `name`, `datetime`, `temp`. | Parsing will fail if headers differ (e.g., `temperature` instead of `temp`). |
| IA2 | Spring Batch metadata tables are stored in the same MySQL database. | Flyway migrations and Batch schema must coexist. |
| IA3 | The `name` column is a string (e.g., sensor/station name). | Determines column type — `VARCHAR` with a reasonable max length. |
| IA4 | The application runs as a short-lived batch process, not a long-running service. | Spring Batch job runs once on startup and the application exits. |
| IA5 | Processed files are moved to an archive directory after successful import (confirmed — see O2 resolution). | Archive directory must be configurable. Re-running the job on the same directory processes only new (unarchived) files. |
| IA6 | The unique constraint `(name, datetime)` means: for a given duplicate, the **first** occurrence wins and later ones are skipped. | Affects which row's `temp` value is kept. |

---

## 4. EDGE CASES

| # | Edge Case | Expected Behavior |
|---|-----------|-------------------|
| EC1 | Input directory is empty (no CSV files). | Job completes successfully with zero records inserted, zero duplicates. |
| EC2 | CSV file is empty (header only or completely empty). | Skip gracefully, log info, continue to next file. |
| EC3 | Duplicate (name, datetime) within the same CSV file. | First occurrence is inserted; subsequent duplicates are reported and skipped. |
| EC4 | Duplicate (name, datetime) already exists in the database from a previous run. | Row is skipped and counted as duplicate. |
| EC5 | Malformed row: missing columns, invalid date, non-numeric temp. | Row is skipped, warning logged, processing continues. |
| EC6 | Very large CSV file (millions of rows). | Chunk-based processing ensures bounded memory usage. |
| EC7 | CSV contains extra columns beyond name/datetime/temp. | Extra columns are ignored per requirement #1. |
| EC8 | Temperature value is negative (e.g., -15.3). | Valid value, must be handled correctly. |
| EC9 | File with non-UTF-8 encoding. | Assume UTF-8; non-UTF-8 characters may cause parse errors (skip row). Out of scope for dedicated testing. |
| EC10 | Concurrent job executions on the same directory. | Not explicitly handled — rely on Spring Batch job instance uniqueness. |

---

## 5. CONSOLIDATED REQUIREMENTS

### 5.1 Input
- **Source**: All `*.csv` files in a preconfigured input directory (path set via `application.properties`).
- **Format**: Standard CSV (comma-delimited, RFC 4180), with a header row.
- **Columns used**: `name` (String), `datetime` (ISO 8601), `temp` (decimal Celsius). All other columns ignored.

### 5.2 Processing
- **Framework**: Spring Batch with JDBC.
- **Duplicate detection**: Based on unique pair `(name, datetime)`, using a two-layer strategy:
  - **Primary (intra-run)**: `ItemProcessor` maintains an in-memory `Set<(name, datetime)>` across all files in the run. Duplicates within the run are filtered here and counted.
  - **Safety net (cross-run)**: DB unique constraint on `(name, datetime)` catches rows that duplicate records from previous runs. `DuplicateKeyException` is handled via skip policy and counted.
  - Both layers contribute to a single "duplicates detected" counter in the summary.
- **Duplicate handling**: Skip and count; first occurrence wins.
- **Malformed row handling**: Skip, log warning, count as skipped.
- **Chunk size**: Configurable, default 100.

### 5.3 Output
- **Database**: MySQL table storing `name` (VARCHAR), `datetime` (DATETIME/TIMESTAMP), `temp` (DECIMAL(5,2)).
- **Unique constraint**: `(name, datetime)` enforced at the database level.
- **Schema management**: Flyway migrations.

### 5.4 Summary
- Logged via SLF4J at INFO level after job completion.
- Includes: records inserted, duplicates detected, (optionally) rows skipped due to errors.

### 5.5 Testing
- Integration tests using **Testcontainers** with MySQL (no H2).
- Test scenarios should cover: normal import, duplicates (intra-file and cross-run), malformed rows, empty files.

### 5.6 Code Style
- Java 21 compatible features.
- Java **records** instead of POJOs for data transfer objects.

---

## 6. OPEN ITEMS (Low Priority)

| # | Item | Default if not clarified                        |
|---|------|-------------------------------------------------|
| O1 | Maximum length of `name` column | `VARCHAR(255)`                                  |
| O2 | Whether to archive/move processed files | Yes — move processed files into archive directory after successful import |
| O3 | Chunk/commit size | 100                                             |
| O4 | Whether skipped (malformed) row count should appear in summary | Yes — include for completeness                  |
