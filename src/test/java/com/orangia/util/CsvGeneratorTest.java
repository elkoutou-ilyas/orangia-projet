package com.orangia.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void writesUtf8CsvAndEscapesQuotes() throws Exception {
        Path output = tempDir.resolve("report.csv");

        CsvGenerator.generate(output, List.of("Nom", "Note"),
                List.of(List.of("Orangia", "client \"A\"")));

        String content = Files.readString(output, StandardCharsets.UTF_8);
        assertTrue(content.startsWith("\uFEFF"));
        assertTrue(content.contains("\"client \"\"A\"\"\""));
    }
}
