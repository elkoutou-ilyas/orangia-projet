package com.orangia.util;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.orangia.exception.BusinessException;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Générateur de rapports PDF professionnels et colorés avec tableaux de bord
 * intégrés (KPIs en dégradé, donut, barres horizontales, courbe combinée).
 */
public final class PdfGenerator {

    private static final Color BRAND_DARK = new Color(30, 58, 138);     // #1E3A8A
    private static final Color BRAND_BLUE = new Color(59, 130, 246);    // #3B82F6
    private static final Color BRAND_CYAN = new Color(14, 165, 233);    // #0EA5E9
    private static final Color BRAND_GREEN = new Color(34, 197, 94);    // #22C55E
    private static final Color BRAND_ORANGE = new Color(245, 158, 11);  // #F59E0B
    private static final Color BRAND_INDIGO = new Color(99, 102, 241);  // #6366F1
    private static final Color BG_SOFT = new Color(241, 246, 255);      // #F1F6FF
    private static final Color BORDER_LIGHT = new Color(219, 230, 245); // #DBE6F5
    private static final Color INK_PRIMARY = new Color(30, 41, 59);     // #1E293B
    private static final Color INK_MUTED = new Color(100, 116, 139);    // #64748B

    private static final Color[] PALETTE = {
            new Color(59, 130, 246),
            new Color(14, 165, 233),
            new Color(34, 197, 94),
            new Color(245, 158, 11),
            new Color(99, 102, 241),
            new Color(236, 72, 153),
            new Color(20, 184, 166)
    };

    private static final Color[][] KPI_GRADIENTS = {
            {new Color(79, 134, 247), new Color(58, 102, 219)},  // Royal Blue
            {new Color(70, 177, 230), new Color(42, 138, 212)},  // Sky Cyan
            {new Color(110, 214, 120), new Color(60, 181, 82)},  // Emerald Green
            {new Color(247, 185, 75), new Color(236, 139, 39)}   // Warm Orange
    };

    private PdfGenerator() {
    }

    public record KpiCard(String label, String value, String subtitle) {}
    public record ChartItem(String label, double value) {}
    public record TrendPoint(String label, double barValue, double lineValue) {}

    public record DashboardReportSpec(
            String title,
            String subtitle,
            String spaceBadge,
            String filterSummary,
            List<KpiCard> kpis,
            String donutTitle,
            String donutCenterValue,
            String donutCenterLabel,
            List<ChartItem> donutItems,
            String rankingTitle,
            List<ChartItem> rankingItems,
            String rankingUnit,
            String trendTitle,
            String barLegend,
            String lineLegend,
            List<TrendPoint> trendPoints,
            String tableTitle,
            List<String> headers,
            List<List<String>> rows,
            String footerSummary
    ) {}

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
        DashboardReportSpec spec = new DashboardReportSpec(
                titre != null ? titre : "Rapport ORANGIA",
                sousTitre != null ? sousTitre : "Export structuré des données",
                "ORANGIA",
                "Généré le " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")),
                List.of(
                        new KpiCard("Lignes exportées", String.valueOf(rows == null ? 0 : rows.size()), "Enregistrements"),
                        new KpiCard("Colonnes", String.valueOf(headers.size()), "Attributs"),
                        new KpiCard("Statut", "Validé", "Données certifiées"),
                        new KpiCard("Système", "ORANGIA", "Gestion Agricole")
                ),
                null, null, null, List.of(),
                null, List.of(), "",
                null, null, null, List.of(),
                "Détail des données",
                headers,
                rows,
                sousTitre
        );
        return generateDashboardReport(outputPath, spec);
    }

    public static Path generateDashboardReport(Path outputPath, DashboardReportSpec spec) {
        if (outputPath == null || spec == null) {
            throw new IllegalArgumentException("Chemin de sortie et contenu du rapport obligatoires.");
        }
        try {
            if (outputPath.getParent() != null) {
                Files.createDirectories(outputPath.getParent());
            }
            boolean landscape = spec.headers() != null && spec.headers().size() >= 7;
            Document document = new Document(landscape ? PageSize.A4.rotate() : PageSize.A4, 26, 26, 24, 34);
            PdfWriter writer = PdfWriter.getInstance(document, new FileOutputStream(outputPath.toFile()));
            writer.setPageEvent(new BrandedFooter());
            document.open();

            // 1. Colored gradient header banner
            addHeaderBanner(document, spec);

            // 2. Gradient KPI cards row
            if (spec.kpis() != null && !spec.kpis().isEmpty()) {
                addKpiRow(document, spec.kpis());
            }

            // 3. Embedded Dashboard Charts (Donut + Horizontal Ranking)
            boolean hasDonut = spec.donutItems() != null && !spec.donutItems().isEmpty();
            boolean hasRanking = spec.rankingItems() != null && !spec.rankingItems().isEmpty();
            if (hasDonut || hasRanking) {
                PdfPTable chartGrid = new PdfPTable(hasDonut && hasRanking ? 2 : 1);
                chartGrid.setWidthPercentage(100);
                chartGrid.setSpacingBefore(6);
                chartGrid.setSpacingAfter(8);
                if (hasDonut && hasRanking) {
                    chartGrid.setWidths(new float[]{1.05f, 1.0f});
                }
                if (hasDonut) {
                    Image donutImg = toPdfImage(renderDonutCard(
                            spec.donutTitle(), spec.donutCenterValue(), spec.donutCenterLabel(), spec.donutItems()));
                    PdfPCell c = imageCell(donutImg);
                    chartGrid.addCell(c);
                }
                if (hasRanking) {
                    Image barImg = toPdfImage(renderRankingCard(
                            spec.rankingTitle(), spec.rankingItems(), spec.rankingUnit()));
                    PdfPCell c = imageCell(barImg);
                    chartGrid.addCell(c);
                }
                document.add(chartGrid);
            }

            // 4. Embedded Trend Combo Chart (Bars + Smooth Line)
            if (spec.trendPoints() != null && !spec.trendPoints().isEmpty()) {
                Image trendImg = toPdfImage(renderTrendCard(
                        spec.trendTitle(), spec.barLegend(), spec.lineLegend(), spec.trendPoints()));
                PdfPTable wrap = new PdfPTable(1);
                wrap.setWidthPercentage(100);
                wrap.setSpacingAfter(10);
                wrap.addCell(imageCell(trendImg));
                document.add(wrap);
            }

            // 5. Styled data table
            if (spec.headers() != null && !spec.headers().isEmpty()) {
                addStyledTable(document, spec.tableTitle(), spec.headers(), spec.rows(), spec.footerSummary());
            }

            document.close();
            return outputPath;
        } catch (DocumentException | IOException e) {
            throw new BusinessException("Erreur lors de la génération du PDF : " + e.getMessage());
        }
    }

    private static void addHeaderBanner(Document document, DashboardReportSpec spec) throws DocumentException, IOException {
        PdfPTable banner = new PdfPTable(2);
        banner.setWidthPercentage(100);
        banner.setWidths(new float[]{3.2f, 1.3f});
        banner.setSpacingAfter(10);

        // Background banner rendered as crisp gradient strip
        PdfPCell left = new PdfPCell();
        left.setBackgroundColor(BRAND_DARK);
        left.setBorder(Rectangle.NO_BORDER);
        left.setPadding(16);

        Font badgeFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, new Color(255, 224, 178));
        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 17, Color.WHITE);
        Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, new Color(219, 234, 254));

        Paragraph badge = new Paragraph("● " + (spec.spaceBadge() != null ? spec.spaceBadge() : "ORANGIA"), badgeFont);
        badge.setSpacingAfter(3);
        Paragraph title = new Paragraph(spec.title() != null ? spec.title() : "Rapport ORANGIA", titleFont);
        title.setSpacingAfter(3);
        Paragraph sub = new Paragraph(spec.subtitle() != null ? spec.subtitle() : "", subFont);

        left.addElement(badge);
        left.addElement(title);
        left.addElement(sub);

        PdfPCell right = new PdfPCell();
        right.setBackgroundColor(new Color(37, 99, 235));
        right.setBorder(Rectangle.NO_BORDER);
        right.setPadding(14);
        right.setVerticalAlignment(Element.ALIGN_MIDDLE);
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);

        Font metaTitle = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, new Color(254, 243, 199));
        Font metaText = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.WHITE);

        Paragraph m1 = new Paragraph("ÉMISSION DU RAPPORT", metaTitle);
        m1.setAlignment(Element.ALIGN_RIGHT);
        Paragraph m2 = new Paragraph(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy  HH:mm")), metaText);
        m2.setAlignment(Element.ALIGN_RIGHT);
        m2.setSpacingAfter(4);
        Paragraph m3 = new Paragraph(spec.filterSummary() != null ? spec.filterSummary() : "", metaText);
        m3.setAlignment(Element.ALIGN_RIGHT);

        right.addElement(m1);
        right.addElement(m2);
        right.addElement(m3);

        banner.addCell(left);
        banner.addCell(right);
        document.add(banner);
    }

    private static void addKpiRow(Document document, List<KpiCard> kpis) throws DocumentException, IOException {
        int cols = Math.min(4, kpis.size());
        PdfPTable grid = new PdfPTable(cols);
        grid.setWidthPercentage(100);
        grid.setSpacingAfter(8);
        for (int i = 0; i < cols; i++) {
            KpiCard kpi = kpis.get(i);
            Color[] grad = KPI_GRADIENTS[i % KPI_GRADIENTS.length];
            Image cardImg = toPdfImage(renderKpiCard(kpi.label(), kpi.value(), kpi.subtitle(), grad[0], grad[1]));
            PdfPCell cell = new PdfPCell(cardImg, true);
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPaddingLeft(i == 0 ? 0 : 4);
            cell.setPaddingRight(i == cols - 1 ? 0 : 4);
            grid.addCell(cell);
        }
        document.add(grid);
    }

    private static void addStyledTable(Document document, String title, List<String> headers,
                                       List<List<String>> rows, String footerSummary) throws DocumentException {
        if (title != null && !title.isBlank()) {
            Font secFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, BRAND_DARK);
            Paragraph sec = new Paragraph(title, secFont);
            sec.setSpacingBefore(4);
            sec.setSpacingAfter(6);
            document.add(sec);
        }

        PdfPTable table = new PdfPTable(headers.size());
        table.setWidthPercentage(100);
        table.setHeaderRows(1);

        Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE);
        Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8f, INK_PRIMARY);
        Font boldCellFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8f, INK_PRIMARY);

        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h != null ? h : "", headFont));
            cell.setBackgroundColor(new Color(37, 99, 235));
            cell.setBorderColor(new Color(59, 130, 246));
            cell.setPadding(6.5f);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            table.addCell(cell);
        }

        if (rows != null && !rows.isEmpty()) {
            for (int r = 0; r < rows.size(); r++) {
                List<String> row = rows.get(r);
                Color bg = (r % 2 == 0) ? Color.WHITE : BG_SOFT;
                for (int i = 0; i < headers.size(); i++) {
                    String val = (row != null && i < row.size() && row.get(i) != null) ? row.get(i) : "";
                    Color statusBg = resolveStatusBg(val);
                    Color statusFg = resolveStatusFg(val);
                    Font useFont = statusFg != null
                            ? FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.6f, statusFg)
                            : (i == 0 ? boldCellFont : cellFont);
                    PdfPCell cell = new PdfPCell(new Phrase(val, useFont));
                    cell.setBackgroundColor(statusBg != null ? statusBg : bg);
                    cell.setBorderColor(BORDER_LIGHT);
                    cell.setPadding(5.5f);
                    cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                    if (isNumericLike(val)) {
                        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    }
                    table.addCell(cell);
                }
            }
        } else {
            PdfPCell empty = new PdfPCell(new Phrase("Aucune donnée disponible pour la période sélectionnée.", cellFont));
            empty.setColspan(headers.size());
            empty.setHorizontalAlignment(Element.ALIGN_CENTER);
            empty.setPadding(12);
            empty.setBorderColor(BORDER_LIGHT);
            table.addCell(empty);
        }

        document.add(table);

        if (footerSummary != null && !footerSummary.isBlank()) {
            PdfPTable sumBox = new PdfPTable(1);
            sumBox.setWidthPercentage(100);
            sumBox.setSpacingBefore(6);
            Font fFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, BRAND_DARK);
            PdfPCell cell = new PdfPCell(new Phrase(footerSummary, fFont));
            cell.setBackgroundColor(new Color(235, 243, 255));
            cell.setBorderColor(new Color(147, 197, 253));
            cell.setPadding(8);
            cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            sumBox.addCell(cell);
            document.add(sumBox);
        }
    }

    private static Color resolveStatusBg(String val) {
        String u = val == null ? "" : val.toUpperCase(Locale.ROOT);
        if (u.contains("VIREMENT") || u.contains("PAYÉ") || u.contains("VALIDEE") || u.contains("VALIDÉ")
                || u.contains("COMPLET") || u.contains("ACTIF") || u.contains("CONSERV")) {
            return new Color(220, 252, 231);
        }
        if (u.contains("ABSENT") || u.contains("PERDUE") || u.contains("REFUS") || u.contains("INACTIF")) {
            return new Color(254, 226, 226);
        }
        if (u.contains("ATTENTE") || u.contains("INCOMPLET") || u.contains("À PAYER") || u.contains("RETARD")) {
            return new Color(254, 243, 199);
        }
        return null;
    }

    private static Color resolveStatusFg(String val) {
        String u = val == null ? "" : val.toUpperCase(Locale.ROOT);
        if (u.contains("VIREMENT") || u.contains("PAYÉ") || u.contains("VALIDEE") || u.contains("VALIDÉ")
                || u.contains("COMPLET") || u.contains("ACTIF") || u.contains("CONSERV")) {
            return new Color(21, 128, 61);
        }
        if (u.contains("ABSENT") || u.contains("PERDUE") || u.contains("REFUS") || u.contains("INACTIF")) {
            return new Color(185, 28, 28);
        }
        if (u.contains("ATTENTE") || u.contains("INCOMPLET") || u.contains("À PAYER") || u.contains("RETARD")) {
            return new Color(180, 83, 9);
        }
        return null;
    }

    private static boolean isNumericLike(String val) {
        if (val == null || val.isBlank()) return false;
        return val.trim().matches("^[+-]?[0-9][0-9\\s.,]*(\\s*(DH|kg|h|%))?$");
    }

    private static PdfPCell imageCell(Image img) {
        PdfPCell c = new PdfPCell(img, true);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(3);
        return c;
    }

    private static Image toPdfImage(BufferedImage bi) throws IOException, DocumentException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(bi, "png", baos);
        return Image.getInstance(baos.toByteArray());
    }

    private static BufferedImage renderKpiCard(String label, String value, String subtitle, Color c1, Color c2) {
        int w = 440, h = 165;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        g.setPaint(new GradientPaint(0, 0, c1, w, h, c2));
        g.fill(new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 28, 28));

        // Decorative translucent highlight circle
        g.setColor(new Color(255, 255, 255, 34));
        g.fillOval(w - 115, -45, 160, 160);
        g.fillOval(w - 75, h - 75, 120, 120);

        g.setColor(new Color(255, 255, 255, 230));
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 20));
        g.drawString(clip(label, 24), 26, 46);

        g.setColor(Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 42));
        g.drawString(clip(value, 15), 26, 108);

        g.setColor(new Color(255, 255, 255, 210));
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 17));
        g.drawString(clip(subtitle, 30), 26, 142);

        g.dispose();
        return img;
    }

    private static BufferedImage renderDonutCard(String title, String centerVal, String centerLabel,
                                                 List<ChartItem> items) {
        int w = 780, h = 390;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        drawCardShell(g, w, h, title != null ? title : "Répartition");

        double total = items.stream().mapToDouble(i -> Math.max(0, i.value())).sum();
        int cx = 195, cy = 220, outer = 115, thickness = 34;

        if (total <= 0) {
            g.setColor(new Color(226, 232, 240));
            g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.draw(new Arc2D.Double(cx - outer, cy - outer, outer * 2, outer * 2, 0, 360, Arc2D.OPEN));
        } else {
            double start = 90;
            g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < Math.min(items.size(), 7); i++) {
                double v = Math.max(0, items.get(i).value());
                double extent = -(v / total) * 360.0;
                g.setColor(PALETTE[i % PALETTE.length]);
                g.draw(new Arc2D.Double(cx - outer, cy - outer, outer * 2, outer * 2, start, extent, Arc2D.OPEN));
                start += extent;
            }
        }

        // Center text
        g.setColor(BRAND_DARK);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 30));
        String cv = centerVal != null ? centerVal : formatNum(total);
        int cvw = g.getFontMetrics().stringWidth(cv);
        g.drawString(cv, cx - cvw / 2, cy + 4);

        g.setColor(INK_MUTED);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 16));
        String cl = centerLabel != null ? centerLabel : "Total";
        int clw = g.getFontMetrics().stringWidth(cl);
        g.drawString(cl, cx - clw / 2, cy + 28);

        // Legend on the right
        int lx = 370, ly = 115;
        for (int i = 0; i < Math.min(items.size(), 7); i++) {
            ChartItem it = items.get(i);
            double pct = total > 0 ? it.value() * 100.0 / total : 0;
            g.setColor(PALETTE[i % PALETTE.length]);
            g.fillRoundRect(lx, ly - 13, 16, 16, 5, 5);

            g.setColor(INK_PRIMARY);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 17));
            g.drawString(clip(it.label(), 22), lx + 26, ly);

            g.setColor(INK_MUTED);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 15));
            String rightTxt = formatNum(it.value()) + "  (" + String.format(Locale.FRANCE, "%.1f%%", pct) + ")";
            int rw = g.getFontMetrics().stringWidth(rightTxt);
            g.drawString(rightTxt, w - 34 - rw, ly);
            ly += 38;
        }
        g.dispose();
        return img;
    }

    private static BufferedImage renderRankingCard(String title, List<ChartItem> items, String unit) {
        int w = 740, h = 390;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        drawCardShell(g, w, h, title != null ? title : "Classement");

        double max = items.stream().mapToDouble(i -> Math.max(0, i.value())).max().orElse(1);
        if (max <= 0) max = 1;

        int y = 105;
        int barX = 210, maxBarW = 390;
        for (int i = 0; i < Math.min(items.size(), 7); i++) {
            ChartItem it = items.get(i);
            g.setColor(INK_PRIMARY);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 16));
            g.drawString(clip(it.label(), 19), 28, y + 18);

            g.setColor(new Color(230, 238, 252));
            g.fill(new RoundRectangle2D.Double(barX, y + 4, maxBarW, 20, 10, 10));

            double bw = Math.max(6, (Math.max(0, it.value()) / max) * maxBarW);
            Color cStart = PALETTE[i % PALETTE.length];
            Color cEnd = cStart.darker();
            g.setPaint(new GradientPaint(barX, y, cStart, (float) (barX + bw), y, cEnd));
            g.fill(new RoundRectangle2D.Double(barX, y + 4, bw, 20, 10, 10));

            g.setColor(BRAND_DARK);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 15));
            String valStr = formatNum(it.value()) + (unit != null && !unit.isBlank() ? " " + unit : "");
            g.drawString(valStr, barX + maxBarW + 14, y + 19);
            y += 40;
        }
        g.dispose();
        return img;
    }

    private static BufferedImage renderTrendCard(String title, String barLegend, String lineLegend,
                                                 List<TrendPoint> points) {
        int w = 1520, h = 380;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = prepareGraphics(img);
        drawCardShell(g, w, h, title != null ? title : "Évolution journalière");

        // Legend top-right
        g.setColor(BRAND_BLUE);
        g.fillRoundRect(w - 390, 32, 16, 16, 4, 4);
        g.setColor(INK_PRIMARY);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 16));
        g.drawString(barLegend != null ? barLegend : "Série 1", w - 366, 46);

        g.setColor(BRAND_GREEN);
        g.fillOval(w - 205, 33, 14, 14);
        g.setColor(INK_PRIMARY);
        g.drawString(lineLegend != null ? lineLegend : "Série 2", w - 183, 46);

        int padL = 82, padR = 42, padT = 88, padB = 56;
        int plotW = w - padL - padR;
        int plotH = h - padT - padB;

        double maxVal = 1;
        for (TrendPoint p : points) {
            maxVal = Math.max(maxVal, Math.max(p.barValue(), p.lineValue()));
        }
        maxVal *= 1.18;

        // Horizontal grid lines
        g.setStroke(new BasicStroke(1.2f));
        for (int i = 0; i <= 4; i++) {
            int gy = padT + (plotH * i / 4);
            g.setColor(new Color(226, 234, 248));
            g.drawLine(padL, gy, padL + plotW, gy);
            double v = maxVal * (4 - i) / 4.0;
            g.setColor(INK_MUTED);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 14));
            String lbl = formatCompact(v);
            int lw = g.getFontMetrics().stringWidth(lbl);
            g.drawString(lbl, padL - lw - 10, gy + 5);
        }

        int n = points.size();
        double step = (double) plotW / Math.max(1, n);
        int barW = (int) Math.max(6, Math.min(34, step * 0.48));
        Path2D.Double line = new Path2D.Double();

        for (int i = 0; i < n; i++) {
            TrendPoint p = points.get(i);
            double cx = padL + i * step + step / 2.0;

            double bh = (Math.max(0, p.barValue()) / maxVal) * plotH;
            double by = padT + plotH - bh;
            g.setPaint(new GradientPaint((float) cx, (float) by, new Color(79, 134, 247),
                    (float) cx, padT + plotH, new Color(147, 197, 253)));
            g.fill(new RoundRectangle2D.Double(cx - barW / 2.0, by, barW, bh, 6, 6));

            double ly = padT + plotH - (Math.max(0, p.lineValue()) / maxVal) * plotH;
            if (i == 0) line.moveTo(cx, ly);
            else line.lineTo(cx, ly);

            if (n <= 16 || i % Math.max(1, n / 12) == 0 || i == n - 1) {
                g.setColor(INK_MUTED);
                g.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 13));
                int tw = g.getFontMetrics().stringWidth(p.label());
                g.drawString(p.label(), (int) cx - tw / 2, padT + plotH + 26);
            }
        }

        g.setColor(BRAND_GREEN);
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(line);

        for (int i = 0; i < n; i++) {
            TrendPoint p = points.get(i);
            double cx = padL + i * step + step / 2.0;
            double ly = padT + plotH - (Math.max(0, p.lineValue()) / maxVal) * plotH;
            g.setColor(Color.WHITE);
            g.fillOval((int) cx - 6, (int) ly - 6, 12, 12);
            g.setColor(i == n - 1 ? BRAND_ORANGE : BRAND_GREEN);
            g.fillOval((int) cx - 4, (int) ly - 4, 8, 8);
        }

        g.dispose();
        return img;
    }

    private static void drawCardShell(Graphics2D g, int w, int h, String title) {
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 24, 24));
        g.setColor(BORDER_LIGHT);
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(2, 2, w - 4, h - 4, 24, 24));

        // Accent bar left of title
        g.setPaint(new GradientPaint(24, 28, BRAND_BLUE, 24, 52, BRAND_CYAN));
        g.fill(new RoundRectangle2D.Double(26, 28, 6, 24, 4, 4));

        g.setColor(BRAND_DARK);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 22));
        g.drawString(title != null ? title : "", 42, 48);
    }

    private static Graphics2D prepareGraphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g;
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String formatNum(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.01) {
            return new DecimalFormat("#,##0").format(Math.rint(v));
        }
        return new DecimalFormat("#,##0.0").format(v);
    }

    private static String formatCompact(double v) {
        if (v >= 1_000_000) return String.format(Locale.FRANCE, "%.1fM", v / 1_000_000.0);
        if (v >= 1_000) return String.format(Locale.FRANCE, "%.1fk", v / 1_000.0);
        return formatNum(v);
    }

    private static final class BrandedFooter extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            Font f = FontFactory.getFont(FontFactory.HELVETICA, 8, INK_MUTED);
            float y = document.bottom() - 16;
            cb.setColorStroke(BORDER_LIGHT);
            cb.setLineWidth(0.6f);
            cb.moveTo(document.left(), y + 10);
            cb.lineTo(document.right(), y + 10);
            cb.stroke();
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase("ORANGIA · Plateforme de gestion des fermes d'oranges", f),
                    document.left(), y - 2, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Page " + writer.getPageNumber(), f),
                    document.right(), y - 2, 0);
        }
    }
}
