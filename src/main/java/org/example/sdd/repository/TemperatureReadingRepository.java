package org.example.sdd.repository;

import org.example.sdd.model.TemperatureReading;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class TemperatureReadingRepository {

    private final JdbcClient jdbcClient;

    public TemperatureReadingRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<String> findDistinctSensorNames() {
        return jdbcClient
                .sql("SELECT DISTINCT name FROM temperature_reading ORDER BY name ASC")
                .query(String.class)
                .list();
    }

    public List<TemperatureReading> findByNameAndRange(String name,
                                                       LocalDateTime from,
                                                       LocalDateTime to,
                                                       int limit) {
        return jdbcClient
                .sql("""
                        SELECT name, datetime, temp
                        FROM temperature_reading
                        WHERE name = :name
                          AND datetime BETWEEN :from AND :to
                        ORDER BY datetime ASC
                        LIMIT :limit
                        """)
                .param("name", name)
                .param("from", from)
                .param("to", to)
                .param("limit", limit)
                .query(TemperatureReading.class)
                .list();
    }
}
