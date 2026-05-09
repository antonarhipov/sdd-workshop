package org.example.sdd.batch;

import org.example.sdd.model.TemperatureReading;
import org.example.sddworkshop.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.database.JdbcBatchItemWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TemperatureReadingWriterTest {

    @Autowired
    private JdbcBatchItemWriter<TemperatureReading> writer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldWriteReadingsToDatabase() throws Exception {
        TemperatureReading reading = new TemperatureReading("Sensor1", LocalDateTime.of(2024, 1, 1, 10, 0), new BigDecimal("25.50"));
        
        writer.write(new Chunk<>(List.of(reading)));

        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM temperature_reading", Integer.class);
        assertEquals(1, count);

        jdbcTemplate.query("SELECT * FROM temperature_reading", rs -> {
            assertEquals("Sensor1", rs.getString("name"));
            assertEquals(new BigDecimal("25.50"), rs.getBigDecimal("temp"));
        });
    }
}
