package org.example.sdd.batch;

import org.example.sdd.model.TemperatureReading;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
@StepScope
public class TemperatureReadingProcessor implements ItemProcessor<TemperatureReading, TemperatureReading> {

    private static final Logger logger = LoggerFactory.getLogger(TemperatureReadingProcessor.class);

    private final Set<String> seenRecords = new HashSet<>();

    @Override
    public TemperatureReading process(TemperatureReading item) {
        if (item.name() == null || item.name().isBlank() || item.datetime() == null || item.temp() == null) {
            logger.warn("Skipping invalid row with missing or empty fields: {}", item);
            return null;
        }

        String key = item.name() + "|" + item.datetime();
        if (seenRecords.contains(key)) {
            logger.warn("Skipping duplicate row (intra-run): {}", item);
            return null;
        }

        seenRecords.add(key);
        return item;
    }
}
