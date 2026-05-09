# Acceptance Criteria: Temperature CSV Import Batch Job

## 1. CSV File Reading

**AC-1.1** Happy path — standard CSV import
WHEN the input directory contains one or more CSV files with a header row and valid data rows
THEN the batch job executes
SHALL read all `*.csv` files from the configured input directory and process every valid row

**AC-1.2** Multiple files processed in single run
WHEN the input directory contains multiple CSV files
THEN the batch job executes
SHALL process all CSV files in a single job run, accumulating results across files

**AC-1.3** Extra columns ignored
WHEN a CSV file contains columns beyond `name`, `datetime`, and `temp`
THEN the import process parses each row
SHALL extract only the `name`, `datetime`, and `temp` columns and ignore all others

**AC-1.4** Header row not treated as data
WHEN a CSV file has a header row with column names `name`, `datetime`, `temp`
THEN the import process reads the file
SHALL skip the header row and not attempt to insert it as a data record

---

## 2. Data Parsing and Validation

**AC-2.1** Valid row parsing
WHEN a CSV row contains a non-empty `name`, a valid ISO 8601 datetime (e.g., `2024-01-15T10:30:00`), and a valid decimal temperature value
THEN the import process encounters that row
SHALL parse the row successfully and include it for insertion

**AC-2.2** Negative temperature values
WHEN a CSV row contains a negative temperature value (e.g., `-15.3`)
THEN the import process parses that row
SHALL accept the value as valid and insert it into the database

**AC-2.3** Malformed row — invalid datetime
WHEN a CSV row contains a datetime value that does not conform to ISO 8601 format
THEN the import process encounters that row
SHALL skip the row, log a warning identifying the row, and continue processing remaining rows

**AC-2.4** Malformed row — non-numeric temperature
WHEN a CSV row contains a non-numeric value in the `temp` column
THEN the import process encounters that row
SHALL skip the row, log a warning identifying the row, and continue processing remaining rows

**AC-2.5** Malformed row — missing required field
WHEN a CSV row has a missing or empty value for `name`, `datetime`, or `temp`
THEN the import process encounters that row
SHALL skip the row, log a warning identifying the row, and continue processing remaining rows

---

## 3. Duplicate Detection

Duplicate detection uses a two-layer strategy:
- **Primary (intra-run)**: The `ItemProcessor` maintains an in-memory `Set<(name, datetime)>` spanning all files in the run. Duplicates within the run are filtered here.
- **Safety net (cross-run)**: The DB unique constraint on `(name, datetime)` catches rows that duplicate records from previous runs. `DuplicateKeyException` is handled via skip policy.
- Both layers contribute to a single "duplicates detected" counter in the summary.

**AC-3.1** Intra-run duplicate (within a single file)
WHEN a CSV file contains two or more rows with the same `(name, datetime)` pair
THEN the `ItemProcessor` encounters the duplicate rows
SHALL insert only the first occurrence, skip subsequent duplicates via the in-memory set, and count each skipped row as a duplicate

**AC-3.2** Cross-run duplicate (already in database)
WHEN a CSV row has a `(name, datetime)` pair that already exists in the database from a previous job run
THEN the database rejects the insert with a `DuplicateKeyException`
SHALL skip the row via the skip policy, count it as a duplicate, and not overwrite the existing record

**AC-3.3** Unique constraint at database level
WHEN two rows with the same `(name, datetime)` pair are attempted to be inserted
THEN the database processes the insert
SHALL reject the second insert due to a unique constraint on `(name, datetime)`

**AC-3.4** Cross-file duplicate within a single run
WHEN two different CSV files in the same job run contain rows with the same `(name, datetime)` pair
THEN the `ItemProcessor` encounters the duplicate row from the second file
SHALL skip the duplicate via the in-memory set and count it as a duplicate

---

## 4. Database Storage

**AC-4.1** Data persisted to MySQL
WHEN valid, non-duplicate rows are processed
THEN the batch job completes
SHALL have persisted all accepted rows to the MySQL database such that they survive application restart

**AC-4.2** Correct column types stored
WHEN a valid row with `name="SensorA"`, `datetime="2024-01-15T10:30:00"`, `temp=23.5` is processed
THEN the record is stored in the database
SHALL contain the `name` as a string, `datetime` as a date/time value, and `temp` as a decimal value matching the input

**AC-4.3** Schema managed by Flyway
WHEN the application starts
THEN the database schema is initialized
SHALL apply Flyway migrations to create or update the required table structure

---

## 5. Summary Reporting

**AC-5.1** Summary logged after successful job
WHEN the batch job completes processing all files
THEN the summary is generated
SHALL log via SLF4J at INFO level the number of records inserted and the number of duplicates detected

**AC-5.2** Summary includes skipped malformed rows
WHEN the batch job encounters malformed rows during processing
THEN the summary is generated
SHALL include the count of rows skipped due to errors in addition to inserted and duplicate counts

**AC-5.3** Summary for empty input
WHEN the input directory contains no CSV files
THEN the batch job completes
SHALL log a summary showing zero records inserted and zero duplicates detected

**AC-5.4** Summary when all rows are malformed
WHEN all CSV files contain only malformed rows (no valid data)
THEN the batch job completes
SHALL log a summary showing zero records inserted, zero duplicates detected, and N rows skipped due to errors

---

## 6. Empty and Edge-Case Inputs

**AC-6.1** Empty directory
WHEN the configured input directory contains no CSV files
THEN the batch job executes
SHALL complete successfully without errors, reporting zero records processed

**AC-6.2** Empty CSV file (no data rows)
WHEN a CSV file is empty or contains only a header row with no data rows
THEN the batch job processes that file
SHALL skip the file gracefully, log an informational message, and continue to the next file

**AC-6.3** Large CSV file
WHEN a CSV file contains millions of rows
THEN the batch job processes the file
SHALL use chunk-based processing to maintain bounded memory usage and complete without out-of-memory errors

**AC-6.5** Processed files moved to archive directory
WHEN the batch job completes successfully
THEN all processed CSV files from the input directory
SHALL be moved to a configurable archive directory

**AC-6.6** Archive directory created if absent
WHEN the configured archive directory does not exist at job start
THEN the batch job prepares to archive files
SHALL create the archive directory automatically before moving files

**AC-6.4** Non-UTF-8 encoded file (out of scope for dedicated testing)
WHEN a CSV file contains non-UTF-8 encoded characters
THEN the import process encounters a parse error on the affected row(s)
SHALL skip the affected rows and log a warning (note: no dedicated test required; documented for completeness)

---

## 7. Configuration

**AC-7.1** Input directory configurable
WHEN the input directory path is specified in application configuration (e.g., `application.properties`)
THEN the batch job starts
SHALL read CSV files from the configured directory path

**AC-7.2** Chunk size configurable
WHEN a custom chunk/commit size is specified in application configuration
THEN the batch job processes rows
SHALL commit records in chunks of the configured size

**AC-7.3** Archive directory configurable
WHEN the archive directory path is specified in application configuration (e.g., `application.properties`)
THEN the batch job completes successfully
SHALL move processed CSV files to the configured archive directory

---

## 8. Testing

**AC-8.1** Integration tests use Testcontainers with MySQL
WHEN integration tests are executed
THEN the test infrastructure is initialized
SHALL use Testcontainers to start a real MySQL instance (not H2 or any in-memory database)

**AC-8.2** Test coverage for core scenarios
WHEN the test suite is executed
THEN all tests pass
SHALL cover at minimum: normal import, intra-file duplicates, cross-run duplicates, malformed rows, and empty files

**AC-8.3** Job can be re-run without error
WHEN the batch job has already completed successfully in a previous run
THEN the application is started again
SHALL launch a new job instance without throwing `JobInstanceAlreadyCompleteException`, using a `RunIdIncrementer` to distinguish each run

---

## 9. Code Style

**AC-9.1** Java records for data objects
WHEN data transfer objects are needed for CSV row representation
THEN the implementation defines those types
SHALL use Java records instead of traditional POJOs

**AC-9.2** Java 21 compatibility
WHEN the project is compiled and executed
THEN the build process completes
SHALL compile and run successfully with Java 21
