package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;
import org.example.sdd.repository.TemperatureReadingRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api")
public class TemperatureApiController {

    static final int MAX_POINTS = 5000;

    private final TemperatureReadingRepository repository;

    public TemperatureApiController(TemperatureReadingRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/sensors")
    public List<String> sensors() {
        return repository.findDistinctSensorNames();
    }

    @GetMapping("/readings")
    public ReadingsResponse readings(
            @RequestParam("name") String name,
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {

        LocalDateTime resolvedTo = to != null ? to : LocalDateTime.now();
        LocalDateTime resolvedFrom = from != null ? from : resolvedTo.minusHours(24);

        List<TemperatureReading> rows = repository.findByNameAndRange(
                name, resolvedFrom, resolvedTo, MAX_POINTS + 1);

        boolean truncated = rows.size() > MAX_POINTS;
        List<TemperatureReading> capped = truncated ? rows.subList(rows.size() - MAX_POINTS, rows.size()) : rows;

        List<ReadingPoint> points = capped.stream()
                .map(r -> new ReadingPoint(r.datetime(), r.temp()))
                .toList();

        return new ReadingsResponse(name, points, truncated);
    }
}
