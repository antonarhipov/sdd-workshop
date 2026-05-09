package org.example.sdd.web;

import org.example.sdd.model.TemperatureReading;

import java.util.List;

public record ReadingsPage(List<TemperatureReading> rows, boolean capped) {
}
