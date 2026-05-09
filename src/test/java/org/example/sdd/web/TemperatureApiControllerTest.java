package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.example.sdd.repository.TemperatureReadingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TemperatureApiController.class)
class TemperatureApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TemperatureReadingRepository repository;

    @Test
    void sensors_returnsRepositoryList() throws Exception {
        when(repository.findDistinctSensorNames()).thenReturn(List.of("sensor-a", "sensor-b"));

        mockMvc.perform(get("/api/sensors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]", is("sensor-a")))
                .andExpect(jsonPath("$[1]", is("sensor-b")));
    }

    @Test
    void readings_happyPath_returnsPoints() throws Exception {
        when(repository.findByNameAndRange(eq("sensor-a"), any(), any(), anyInt()))
                .thenReturn(List.of(
                        new TemperatureReading("sensor-a",
                                LocalDateTime.parse("2026-05-01T10:00:00"),
                                new BigDecimal("21.5")),
                        new TemperatureReading("sensor-a",
                                LocalDateTime.parse("2026-05-01T11:00:00"),
                                new BigDecimal("22.0"))));

        mockMvc.perform(get("/api/readings")
                        .param("name", "sensor-a")
                        .param("from", "2026-05-01T00:00:00")
                        .param("to", "2026-05-02T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("sensor-a")))
                .andExpect(jsonPath("$.truncated", is(false)))
                .andExpect(jsonPath("$.points.length()", is(2)))
                .andExpect(jsonPath("$.points[0].t", is("2026-05-01T10:00:00")))
                .andExpect(jsonPath("$.points[0].v", is(21.5)))
                .andExpect(jsonPath("$.points[1].t", is("2026-05-01T11:00:00")))
                .andExpect(jsonPath("$.points[1].v", is(22.0)));
    }

    @Test
    void readings_defaults_appliedWhenFromAndToOmitted() throws Exception {
        when(repository.findByNameAndRange(eq("sensor-a"), any(), any(), anyInt()))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/readings").param("name", "sensor-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("sensor-a")))
                .andExpect(jsonPath("$.points.length()", is(0)))
                .andExpect(jsonPath("$.truncated", is(false)));

        verify(repository).findByNameAndRange(
                eq("sensor-a"),
                any(LocalDateTime.class),
                any(LocalDateTime.class),
                anyInt());
    }

    @Test
    void readings_missingName_returns400() throws Exception {
        mockMvc.perform(get("/api/readings"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void readings_invalidDatetime_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("name", "sensor-a")
                        .param("from", "not-a-date"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void readings_unknownSensor_returnsEmptyPoints() throws Exception {
        when(repository.findByNameAndRange(eq("does-not-exist"), any(), any(), anyInt()))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/readings").param("name", "does-not-exist"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("does-not-exist")))
                .andExpect(jsonPath("$.points.length()", is(0)))
                .andExpect(jsonPath("$.truncated", is(false)));
    }

    @Test
    void readings_truncated_whenResultExceedsCap() throws Exception {
        // Return MAX_POINTS + 1 rows so the controller flips truncated=true
        int total = TemperatureApiController.MAX_POINTS + 1;
        List<TemperatureReading> many = new ArrayList<>(total);
        LocalDateTime base = LocalDateTime.parse("2026-05-01T00:00:00");
        for (int i = 0; i < total; i++) {
            many.add(new TemperatureReading("sensor-a", base.plusMinutes(i), new BigDecimal("20.0")));
        }
        when(repository.findByNameAndRange(eq("sensor-a"), any(), any(), anyInt()))
                .thenReturn(many);

        mockMvc.perform(get("/api/readings").param("name", "sensor-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.truncated", is(true)))
                .andExpect(jsonPath("$.points.length()", is(TemperatureApiController.MAX_POINTS)));
    }
}
