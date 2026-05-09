package org.example.sdd.batch;

import org.example.sdd.model.TemperatureReading;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class TemperatureReadingProcessorTest {

    private TemperatureReadingProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new TemperatureReadingProcessor();
    }

    @Test
    void shouldProcessValidReading() {
        TemperatureReading reading = new TemperatureReading("Sensor1", LocalDateTime.now(), new BigDecimal("25.5"));
        TemperatureReading result = processor.process(reading);
        assertNotNull(result);
        assertEquals(reading, result);
    }

    @Test
    void shouldFilterDuplicateReading() {
        LocalDateTime now = LocalDateTime.now();
        TemperatureReading reading1 = new TemperatureReading("Sensor1", now, new BigDecimal("25.5"));
        TemperatureReading reading2 = new TemperatureReading("Sensor1", now, new BigDecimal("26.0"));

        assertNotNull(processor.process(reading1));
        assertNull(processor.process(reading2));
    }

    @Test
    void shouldFilterReadingWithNullFields() {
        assertNull(processor.process(new TemperatureReading(null, LocalDateTime.now(), new BigDecimal("25.5"))));
        assertNull(processor.process(new TemperatureReading("Sensor1", null, new BigDecimal("25.5"))));
        assertNull(processor.process(new TemperatureReading("Sensor1", LocalDateTime.now(), null)));
    }
}
