package com.orangia.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** Écriture CSV simple et cohérente pour les exports de rapports. */
public final class CsvGenerator {

    private CsvGenerator() {
    }

    public static void generate(Path outputPath, List<String> headers, List<List<String>> rows)
            throws IOException {
        Objects.requireNonNull(outputPath, "Le chemin du fichier CSV est obligatoire.");
        Objects.requireNonNull(headers, "Les en-têtes CSV sont obligatoires.");
        Objects.requireNonNull(rows, "Les lignes CSV sont obligatoires.");

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write('\uFEFF');
            writeRow(writer, headers);
            for (List<String> row : rows) {
                writeRow(writer, row);
            }
        }
    }

    private static void writeRow(BufferedWriter writer, List<String> values) throws IOException {
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                writer.write(',');
            }
            String value = values.get(index) == null ? "" : values.get(index);
            writer.write('"');
            writer.write(value.replace("\"", "\"\""));
            writer.write('"');
        }
        writer.newLine();
    }
}
