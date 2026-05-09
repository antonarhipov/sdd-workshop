package org.example.sdd.web;

import java.util.List;

public record ReadingsResponse(String name, List<ReadingPoint> points, boolean truncated) {
}
