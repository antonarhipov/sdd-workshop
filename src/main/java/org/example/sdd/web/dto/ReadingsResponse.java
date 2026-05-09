package org.example.sdd.web.dto;

import java.util.List;

public record ReadingsResponse(
        String sensor,
        String from,
        String to,
        int count,
        boolean capped,
        List<ReadingPoint> points) {
}
