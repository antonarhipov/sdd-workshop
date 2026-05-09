package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.example.sdd.web.dto.ReadingPoint;
import org.example.sdd.web.dto.ReadingsResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ReadingsApiController {

    private static final int DISPLAY_LIMIT = 5000;
    private static final java.time.format.DateTimeFormatter ISO_SECONDS =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final ReadingsRepository repository;

    public ReadingsApiController(ReadingsRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/sensors")
    public List<String> getSensors() {
        return repository.listSensors();
    }

    @GetMapping("/readings")
    public ReadingsResponse getReadings(
            @RequestParam("sensor") String sensor,
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {

        if (sensor == null || sensor.isBlank()) {
            throw new IllegalArgumentException("'sensor' is required");
        }
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("'from' must be before 'to'");
        }

        ReadingsPage page = repository.findReadings(sensor, from, to, DISPLAY_LIMIT);
        List<ReadingPoint> points = page.rows().stream()
                .map(r -> new ReadingPoint(ISO_SECONDS.format(r.datetime()), r.temp()))
                .toList();
        return new ReadingsResponse(
                sensor,
                ISO_SECONDS.format(from),
                ISO_SECONDS.format(to),
                points.size(),
                page.capped(),
                points);
    }
}
