package org.example.sdd.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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
}
