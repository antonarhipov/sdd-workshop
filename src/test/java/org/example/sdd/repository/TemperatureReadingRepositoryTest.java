package org.example.sdd.repository;

import org.example.sdd.TestcontainersConfiguration;
import org.example.sdd.model.TemperatureReading;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class TemperatureReadingRepositoryTest {

    @Autowired
    private TemperatureReadingRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM temperature_reading");
    }

    private void insert(String name, String dt, String temp) {
        jdbcTemplate.update(
                "INSERT INTO temperature_reading(name, datetime, temp) VALUES (?, ?, ?)",
                name, LocalDateTime.parse(dt), new BigDecimal(temp));
    }

    @Test
    void findDistinctSensorNames_returnsSortedUniqueNames() {
        insert("sensor-b", "2026-05-01T10:00:00", "20.0");
        insert("sensor-a", "2026-05-01T10:00:00", "21.0");
        insert("sensor-a", "2026-05-01T11:00:00", "22.0");

        List<String> names = repository.findDistinctSensorNames();

        assertThat(names).containsExactly("sensor-a", "sensor-b");
    }

    @Test
    void findDistinctSensorNames_emptyTable_returnsEmptyList() {
        assertThat(repository.findDistinctSensorNames()).isEmpty();
    }

    @Test
    void findByNameAndRange_returnsOnlyMatchingRowsOrderedAscending() {
        insert("sensor-a", "2026-05-01T12:00:00", "22.0");
        insert("sensor-a", "2026-05-01T10:00:00", "20.0");
        insert("sensor-a", "2026-05-01T11:00:00", "21.0");
        insert("sensor-b", "2026-05-01T10:30:00", "30.0");
        insert("sensor-a", "2026-05-02T00:00:01", "99.0"); // outside range

        List<TemperatureReading> rows = repository.findByNameAndRange(
                "sensor-a",
                LocalDateTime.parse("2026-05-01T10:00:00"),
                LocalDateTime.parse("2026-05-02T00:00:00"),
                100);

        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(TemperatureReading::name).containsOnly("sensor-a");
        assertThat(rows).extracting(TemperatureReading::datetime)
                .containsExactly(
                        LocalDateTime.parse("2026-05-01T10:00:00"),
                        LocalDateTime.parse("2026-05-01T11:00:00"),
                        LocalDateTime.parse("2026-05-01T12:00:00"));
    }

    @Test
    void findByNameAndRange_emptyRange_returnsEmptyList() {
        insert("sensor-a", "2026-05-01T10:00:00", "20.0");

        List<TemperatureReading> rows = repository.findByNameAndRange(
                "sensor-a",
                LocalDateTime.parse("2026-06-01T00:00:00"),
                LocalDateTime.parse("2026-06-02T00:00:00"),
                100);

        assertThat(rows).isEmpty();
    }

    @Test
    void findByNameAndRange_unknownSensor_returnsEmptyList() {
        insert("sensor-a", "2026-05-01T10:00:00", "20.0");

        List<TemperatureReading> rows = repository.findByNameAndRange(
                "does-not-exist",
                LocalDateTime.parse("2026-05-01T00:00:00"),
                LocalDateTime.parse("2026-05-02T00:00:00"),
                100);

        assertThat(rows).isEmpty();
    }

    @Test
    void findByNameAndRange_limitCapsResultSize() {
        for (int i = 0; i < 10; i++) {
            insert("sensor-a", String.format("2026-05-01T10:%02d:00", i), "20.0");
        }

        List<TemperatureReading> rows = repository.findByNameAndRange(
                "sensor-a",
                LocalDateTime.parse("2026-05-01T00:00:00"),
                LocalDateTime.parse("2026-05-02T00:00:00"),
                3);

        assertThat(rows).hasSize(3);
        assertThat(rows).extracting(TemperatureReading::datetime)
                .containsExactly(
                        LocalDateTime.parse("2026-05-01T10:00:00"),
                        LocalDateTime.parse("2026-05-01T10:01:00"),
                        LocalDateTime.parse("2026-05-01T10:02:00"));
    }
}
