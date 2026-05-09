package org.example.sdd.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
}
