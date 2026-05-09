package org.example.sdd.batch;

import org.example.sdd.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Component
public class FileArchivalTasklet implements Tasklet {

    private static final Logger logger = LoggerFactory.getLogger(FileArchivalTasklet.class);

    private final AppProperties appProperties;

    public FileArchivalTasklet(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws Exception {
        Path inputDir = appProperties.getInputDir();
        Path archiveDir = appProperties.getArchiveDir();

        if (inputDir == null) {
            throw new IllegalStateException("inputDir is not configured");
        }
        if (archiveDir == null) {
            throw new IllegalStateException("archiveDir is not configured");
        }

        if (Files.notExists(archiveDir)) {
            Files.createDirectories(archiveDir);
            logger.info("Created archive directory: {}", archiveDir);
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(inputDir, "*.csv")) {
            for (Path entry : stream) {
                Path target = archiveDir.resolve(entry.getFileName());
                Files.move(entry, target, StandardCopyOption.REPLACE_EXISTING);
                logger.info("Archived file: {} -> {}", entry, target);
            }
        } catch (IOException e) {
            logger.error("Failed to archive files from {}", inputDir, e);
            throw e;
        }

        return RepeatStatus.FINISHED;
    }
}
