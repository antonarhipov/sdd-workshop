package org.example.sdd;

import org.example.sdd.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.test.JobOperatorTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBatchTest
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public class TemperatureImportJobTest {

    @Autowired
    private JobOperatorTestUtils jobOperatorTestUtils;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AppProperties appProperties;

    @BeforeEach
    void setUp() throws IOException {
        jdbcTemplate.execute("DELETE FROM temperature_reading");
        
        // Ensure input and archive directories exist and are clean
        if (Files.exists(appProperties.getInputDir())) {
            FileSystemUtils.deleteRecursively(appProperties.getInputDir());
        }
        if (Files.exists(appProperties.getArchiveDir())) {
            FileSystemUtils.deleteRecursively(appProperties.getArchiveDir());
        }
        Files.createDirectories(appProperties.getInputDir());
        Files.createDirectories(appProperties.getArchiveDir());
    }

    private void copyToInput(String filename) throws IOException {
        Path source = Path.of("src/test/resources/csv/", filename);
        Path target = appProperties.getInputDir().resolve(filename);
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Test
    void testNormalImport() throws Exception {
        // GIVEN
        copyToInput("valid_data.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(3);
    }

    @Test
    void testIntraFileDuplicateDetection() throws Exception {
        // GIVEN
        copyToInput("duplicate_intra_file.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(1); // One row inserted, one filtered
    }

    @Test
    void testCrossFileDuplicateDetection() throws Exception {
        // GIVEN
        copyToInput("cross_file_a.csv");
        copyToInput("cross_file_b.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(1); // One row inserted, one filtered from the second file
    }

    @Test
    void testMalformedRowsSkipping() throws Exception {
        // GIVEN
        copyToInput("malformed_rows.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(0);
    }

    @Test
    void testEmptyFile() throws Exception {
        // GIVEN
        copyToInput("empty.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(0);
    }

    @Test
    void testExtraColumnsIgnored() throws Exception {
        // GIVEN
        copyToInput("extra_columns.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void testNegativeTemperature() throws Exception {
        // GIVEN
        copyToInput("negative_temp.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void testCrossRunDuplicateDetection() throws Exception {
        // GIVEN
        jdbcTemplate.execute("INSERT INTO temperature_reading (name, datetime, temp) VALUES ('SensorA', '2024-01-15 10:30:00', 23.5)");
        copyToInput("valid_data.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(3);
    }

    @Test
    void testEmptyDirectory() throws Exception {
        // GIVEN
        // No files copied to input dir (already cleaned in setUp)

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM temperature_reading", Integer.class);
        assertThat(count).isEqualTo(0);
    }

    @Test
    void testFileArchival() throws Exception {
        // GIVEN
        copyToInput("valid_data.csv");
        copyToInput("extra_columns.csv");

        // WHEN
        JobExecution jobExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(jobExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        
        // Input directory should be empty
        try (var stream = Files.newDirectoryStream(appProperties.getInputDir())) {
            assertThat(stream.iterator().hasNext()).isFalse();
        }
        
        // Archive directory should have 2 files
        try (var stream = Files.newDirectoryStream(appProperties.getArchiveDir())) {
            int count = 0;
            for (Path entry : stream) {
                count++;
            }
            assertThat(count).isEqualTo(2);
        }
    }

    @Test
    void testJobCanBeRerunWithoutException() throws Exception {
        // GIVEN — first run
        copyToInput("valid_data.csv");

        // WHEN — first run completes
        JobExecution firstExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(firstExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        // GIVEN — second run (input dir was emptied by archival step; add a new file)
        jdbcTemplate.execute("DELETE FROM temperature_reading");
        Files.createDirectories(appProperties.getInputDir());
        copyToInput("valid_data.csv");

        // WHEN — second run must not throw JobInstanceAlreadyCompleteException
        JobExecution secondExecution = jobOperatorTestUtils.startJob();

        // THEN
        assertThat(secondExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
    }
}
