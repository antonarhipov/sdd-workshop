package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.example.sdd.web.dto.ReadingsResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReadingsApiController.class)
class ReadingsApiControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ReadingsRepository repository;

    @Test
    void getSensors_returnsJsonArray() throws Exception {
        when(repository.listSensors()).thenReturn(List.of("SensorA", "SensorB"));

        mockMvc.perform(get("/api/sensors"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0]").value("SensorA"))
                .andExpect(jsonPath("$[1]").value("SensorB"));
    }

    @Test
    void getSensors_returnsEmptyArray_whenRepositoryEmpty() throws Exception {
        when(repository.listSensors()).thenReturn(List.of());

        mockMvc.perform(get("/api/sensors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getReadings_happyPath_returnsResponse() throws Exception {
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.eq("SensorA"),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-15T00:00:00")),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-16T00:00:00")),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(List.of(
                        new TemperatureReading("SensorA", LocalDateTime.parse("2024-01-15T10:00:00"), new BigDecimal("21.50")),
                        new TemperatureReading("SensorA", LocalDateTime.parse("2024-01-15T11:00:00"), new BigDecimal("21.70"))),
                        false));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sensor").value("SensorA"))
                .andExpect(jsonPath("$.from").value("2024-01-15T00:00:00"))
                .andExpect(jsonPath("$.to").value("2024-01-16T00:00:00"))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.capped").value(false))
                .andExpect(jsonPath("$.points[0].t").value("2024-01-15T10:00:00"))
                .andExpect(jsonPath("$.points[0].v").value(21.50))
                .andExpect(jsonPath("$.points[1].t").value("2024-01-15T11:00:00"))
                .andExpect(jsonPath("$.points[1].v").value(21.70));
    }

    @Test
    void getReadings_acceptsDatetimeWithoutSeconds() throws Exception {
        // <input type="datetime-local"> emits yyyy-MM-ddTHH:mm — no seconds.
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.eq("SensorA"),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-15T00:00:00")),
                org.mockito.ArgumentMatchers.eq(LocalDateTime.parse("2024-01-16T00:00:00")),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(List.of(), false));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-15T00:00")
                        .param("to", "2024-01-16T00:00"))
                .andExpect(status().isOk());
    }

    @Test
    void getReadings_zeroRows_returnsEmptyPointsAndCappedFalse() throws Exception {
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(List.of(), false));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorX")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0))
                .andExpect(jsonPath("$.capped").value(false))
                .andExpect(jsonPath("$.points.length()").value(0));
    }

    @Test
    void getReadings_cappedRepositoryResponse_isReflectedInJson() throws Exception {
        // Repository says capped=true with 5000 rows (its contract for displayLimit=5000).
        java.util.List<TemperatureReading> manyRows = new java.util.ArrayList<>(5000);
        for (int i = 0; i < 5000; i++) {
            manyRows.add(new TemperatureReading(
                    "SensorA",
                    LocalDateTime.parse("2024-01-15T00:00:00").plusSeconds(i),
                    new BigDecimal("20.00")));
        }
        when(repository.findReadings(
                org.mockito.ArgumentMatchers.eq("SensorA"),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class),
                org.mockito.ArgumentMatchers.eq(5000)))
                .thenReturn(new ReadingsPage(manyRows, true));

        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(5000))
                .andExpect(jsonPath("$.capped").value(true));
    }

    @Test
    void getReadings_missingSensor_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void getReadings_blankSensor_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("sensor", "  ")
                        .param("from", "2024-01-15T00:00:00")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("'sensor' is required"));
    }

    @Test
    void getReadings_unparseableDatetime_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "not-a-date")
                        .param("to", "2024-01-16T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void getReadings_fromNotBeforeTo_returns400() throws Exception {
        mockMvc.perform(get("/api/readings")
                        .param("sensor", "SensorA")
                        .param("from", "2024-01-16T00:00:00")
                        .param("to", "2024-01-15T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("'from' must be before 'to'"));
    }
}
