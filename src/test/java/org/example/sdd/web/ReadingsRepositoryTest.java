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
