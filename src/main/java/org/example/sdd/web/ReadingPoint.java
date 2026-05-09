package org.example.sdd.web;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReadingPoint(LocalDateTime t, BigDecimal v) {
}
