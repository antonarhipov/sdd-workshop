package org.example.sdd.web;

import org.example.sdd.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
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
}
