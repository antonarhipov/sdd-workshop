package org.example.sdd.batch;

import org.example.sdd.AppProperties;
import org.example.sdd.listener.ImportSummaryListener;
import org.example.sdd.model.TemperatureReading;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.database.JdbcBatchItemWriter;
import org.springframework.batch.infrastructure.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.FlatFileParseException;
import org.springframework.batch.infrastructure.item.file.MultiResourceItemReader;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.infrastructure.item.file.builder.MultiResourceItemReaderBuilder;
import org.springframework.batch.infrastructure.item.file.mapping.DefaultLineMapper;
import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.infrastructure.item.validator.ValidationException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.IOException;
import java.time.LocalDateTime;
import javax.sql.DataSource;

@Configuration
public class BatchConfiguration {

    @Bean
    public FlatFileItemReader<TemperatureReading> temperatureReadingReader() {
        DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer();
        tokenizer.setNames("name", "datetime", "temp");
        tokenizer.setStrict(false);

        DefaultLineMapper<TemperatureReading> lineMapper = new DefaultLineMapper<>();
        lineMapper.setLineTokenizer(tokenizer);
        lineMapper.setFieldSetMapper(fieldSet -> new TemperatureReading(
                fieldSet.readString("name"),
                LocalDateTime.parse(fieldSet.readString("datetime")),
                fieldSet.readBigDecimal("temp")
        ));

        return new FlatFileItemReaderBuilder<TemperatureReading>()
                .name("temperatureReadingReader")
                .linesToSkip(1)
                .lineMapper(lineMapper)
                .build();
    }

    @Bean
    @StepScope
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

    @Bean
    public Step importStep(JobRepository jobRepository,
                          PlatformTransactionManager transactionManager,
                          MultiResourceItemReader<TemperatureReading> multiResourceItemReader,
                          TemperatureReadingProcessor processor,
                          JdbcBatchItemWriter<TemperatureReading> writer,
                          AppProperties appProperties) {
        return new StepBuilder("importStep", jobRepository)
                .<TemperatureReading, TemperatureReading>chunk(appProperties.getChunkSize())
                .transactionManager(transactionManager)
                .reader(multiResourceItemReader)
                .processor(processor)
                .writer(writer)
                .faultTolerant()
                .skip(FlatFileParseException.class)
                .skip(ValidationException.class)
                .skip(DuplicateKeyException.class)
                .skipLimit(1000)
                .build();
    }

    @Bean
    public Step archivalStep(JobRepository jobRepository, FileArchivalTasklet tasklet, PlatformTransactionManager transactionManager) {
        return new StepBuilder("archivalStep", jobRepository)
                .tasklet(tasklet, transactionManager)
                .build();
    }

    @Bean
    public Job temperatureImportJob(JobRepository jobRepository, Step importStep, Step archivalStep, ImportSummaryListener listener) {
        return new JobBuilder("temperatureImportJob", jobRepository)
                .incrementer(new RunIdIncrementer())
                .start(importStep)
                .next(archivalStep)
                .listener(listener)
                .build();
    }
}
