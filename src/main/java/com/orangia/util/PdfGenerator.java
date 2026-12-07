package com.orangia.util;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.orangia.exception.BusinessException;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Générateur de rapports PDF génériques pour Orangia.
 */
public final class PdfGenerator {

    private PdfGenerator() {
    }

    public static Path generateTableReport(
            Path outputPath,
            String titre,
            String sousTitre,
            List<String> headers,
            List<List<String>> rows
    ) {
        if (outputPath == null || headers == null || headers.isEmpty()) {
            throw new IllegalArgumentException("Chemin de sortie et en-têtes obligatoires.");
        }
        try {
            if (outputPath.getParent() != null) {
                Files.createDirectories(outputPath.getParent());
            }
            Document document = new Document();
            PdfWriter.getInstance(document, new FileOutputStream(outputPath.toFile()));
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10);

            document.add(new Paragraph(titre != null ? titre : "Rapport ORANGIA", titleFont));
            if (sousTitre != null && !sousTitre.isBlank()) {
                document.add(new Paragraph(sousTitre, subFont));
            }
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(headers.size());
            table.setWidthPercentage(100);
            for (String h : headers) {
                table.addCell(h != null ? h : "");
            }
            if (rows != null) {
                for (List<String> row : rows) {
                    for (int i = 0; i < headers.size(); i++) {
                        String val = (row != null && i < row.size() && row.get(i) != null) ? row.get(i) : "";
                        table.addCell(val);
                    }
                }
            }
            document.add(table);
            document.close();
            return outputPath;
        } catch (DocumentException | IOException e) {
            throw new BusinessException("Erreur lors de la génération du PDF : " + e.getMessage());
        }
    }
}