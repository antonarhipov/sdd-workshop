package org.example.sdd.batch;

import org.example.sdd.AppProperties;
import org.example.sdd.model.TemperatureReading;
import org.springframework.batch.infrastructure.item.database.JdbcBatchItemWriter;
import org.springframework.batch.infrastructure.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.MultiResourceItemReader;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.infrastructure.item.file.builder.MultiResourceItemReaderBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;

import java.io.IOException;
import java.time.LocalDateTime;
import javax.sql.DataSource;

@Configuration
public class BatchConfiguration {

    @Bean
    public FlatFileItemReader<TemperatureReading> temperatureReadingReader() {
        return new FlatFileItemReaderBuilder<TemperatureReading>()
                .name("temperatureReadingReader")
                .linesToSkip(1)
                .delimited()
                .names("name", "datetime", "temp")
                .fieldSetMapper(fieldSet -> new TemperatureReading(
                        fieldSet.readString("name"),
                        LocalDateTime.parse(fieldSet.readString("datetime")),
                        fieldSet.readBigDecimal("temp")
                ))
                .build();
    }

    @Bean
    public MultiResourceItemReader<TemperatureReading> multiResourceItemReader(
            FlatFileItemReader<TemperatureReading> temperatureReadingReader,
            AppProperties appProperties) throws IOException {

        ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("file:" + appProperties.getInputDir().toAbsolutePath() + "/*.csv");

        return new MultiResourceItemReaderBuilder<TemperatureReading>()
                .name("multiResourceItemReader")
                .resources(resources)
                .delegate(temperatureReadingReader)
                .build();
    }

    @Bean
    public JdbcBatchItemWriter<TemperatureReading> temperatureReadingWriter(DataSource dataSource) {
        return new JdbcBatchItemWriterBuilder<TemperatureReading>()
                .sql("INSERT INTO temperature_reading (name, datetime, temp) VALUES (:name, :datetime, :temp)")
                .dataSource(dataSource)
                .beanMapped()
                .build();
    }
}
