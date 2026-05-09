package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
