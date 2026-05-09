package org.example.sdd.batch;

import org.example.sdd.AppProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class FileArchivalTaskletTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldMoveCsvFilesToArchiveDir() throws Exception {
        // Given
        Path inputDir = tempDir.resolve("input");
        Path archiveDir = tempDir.resolve("archive");
        Files.createDirectories(inputDir);

        Path file1 = inputDir.resolve("test1.csv");
        Path file2 = inputDir.resolve("test2.csv");
        Path otherFile = inputDir.resolve("other.txt");
        Files.writeString(file1, "data");
        Files.writeString(file2, "data");
        Files.writeString(otherFile, "data");

        AppProperties props = new AppProperties();
        props.setInputDir(inputDir);
        props.setArchiveDir(archiveDir);

        FileArchivalTasklet tasklet = new FileArchivalTasklet(props);

        // When
        RepeatStatus status = tasklet.execute(null, null);

        // Then
        assertThat(status).isEqualTo(RepeatStatus.FINISHED);
        assertThat(archiveDir).exists();
        assertThat(archiveDir.resolve("test1.csv")).exists();
        assertThat(archiveDir.resolve("test2.csv")).exists();
        assertThat(archiveDir.resolve("other.txt")).doesNotExist();
        
        assertThat(inputDir.resolve("test1.csv")).doesNotExist();
        assertThat(inputDir.resolve("test2.csv")).doesNotExist();
        assertThat(inputDir.resolve("other.txt")).exists();
    }
}
