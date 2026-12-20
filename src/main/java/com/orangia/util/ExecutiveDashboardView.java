package com.orangia.util;

import com.orangia.model.DashboardChartData;
import com.orangia.model.Ferme;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.FileChooser;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Tableau de bord analytique moderne (layout identique au modèle decision-making) :
 * - En-tête filtres (Ferme, Date début/fin, Actualiser, Export PDF coloré)
 * - Colonne gauche : 3 cartes KPI avec sparkline lisse
 * - Centre haut : 4 tuiles KPI en dégradé (Bleu, Cyan, Vert, Orange)
 * - Centre milieu : Graphique Donut + onglets + légende en 2 colonnes
 * - Colonne droite : Classement barres horizontales dégradées + onglets
 * - Bas pleine largeur : Graphique combiné (barres + courbe de tendance)
 */
public final class ExecutiveDashboardView extends ScrollPane {

    private static final Color[] PALETTE = {
            Color.web("#3B82F6"), Color.web("#0EA5E9"), Color.web("#22C55E"),
            Color.web("#F59E0B"), Color.web("#6366F1"), Color.web("#EC4899"),
            Color.web("#14B8A6")
    };
    private static final String[] TILE_STYLES = {"dash-tile-blue", "dash-tile-cyan", "dash-tile-green", "dash-tile-orange"};
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd/MM");
    private static final Locale LOCALE = Locale.FRANCE;

    public record SparkCard(String label, String value, String subtitle, String colorHex, double[] series) {}
    public record GradientTile(String label, String value, String subtitle) {}
    public record TabDataset(String tabLabel, String centerValue, String centerLabel, List<DashboardChartData.Point> items) {}
    public record RankDataset(String tabLabel, String unit, boolean green, List<DashboardChartData.Point> items) {}
    public record DashboardPayload(
            String title,
            String subtitle,
            String spaceBadge,
            List<Ferme> farms,
            List<SparkCard> leftSparks,
            List<GradientTile> tiles,
            List<TabDataset> donutTabs,
            List<RankDataset> rankTabs,
            String trendTitle,
            String barLegend,
            String lineLegend,
            List<double[]> dailyTrend
    ) {}

    public record FilterState(Long farmId, LocalDate start, LocalDate end) {}

    private final ComboBox<Ferme> farmBox = new ComboBox<>();
    private final DatePicker startPicker = new DatePicker(LocalDate.now().minusDays(14));
    private final DatePicker endPicker = new DatePicker(LocalDate.now());
    private final Label titleLabel = new Label("Tableau de bord");
    private final Label subtitleLabel = new Label("Données en temps réel depuis PostgreSQL");
    private final Label liveBadge = new Label("● Live DB");

    private final VBox leftCol = new VBox(12);
    private final HBox tilesRow = new HBox(12);
    private final VBox donutCard = new VBox(10);
    private final VBox rankCard = new VBox(10);
    private final VBox trendCard = new VBox(8);

    private Consumer<FilterState> onFilterChanged = f -> {};
    private boolean updatingFarms = false;
    private boolean showFarmFilter = true;
    private DashboardPayload lastPayload;
    private int activeDonutTab = 0;
    private int activeRankTab = 0;

    public ExecutiveDashboardView(String initialTitle, String initialSubtitle, boolean showFarmFilter) {
        this.showFarmFilter = showFarmFilter;
        titleLabel.setText(initialTitle);
        subtitleLabel.setText(initialSubtitle);
        titleLabel.getStyleClass().add("dash-title");
        subtitleLabel.getStyleClass().add("dash-subtitle");
        liveBadge.getStyleClass().add("dash-status-live");

        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().addAll("dash-root", "dash-scroll");

        String css = getClass().getResource("/com/orangia/css/analytics-dashboard.css") != null
                ? getClass().getResource("/com/orangia/css/analytics-dashboard.css").toExternalForm() : null;
        if (css != null) getStylesheets().add(css);

        VBox container = new VBox(14);
        container.getStyleClass().add("dash-container");

        container.getChildren().add(buildHeader());

        // 3-column analytical grid
        GridPane mainGrid = new GridPane();
        mainGrid.setHgap(14);
        mainGrid.setVgap(14);
        ColumnConstraints c0 = new ColumnConstraints();
        c0.setPercentWidth(21);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(53);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(26);
        mainGrid.getColumnConstraints().addAll(c0, c1, c2);

        VBox centerCol = new VBox(12);
        tilesRow.setMaxWidth(Double.MAX_VALUE);
        donutCard.getStyleClass().add("dash-card");
        VBox.setVgrow(donutCard, Priority.ALWAYS);
        centerCol.getChildren().addAll(tilesRow, donutCard);

        rankCard.getStyleClass().add("dash-card");
        rankCard.setMaxHeight(Double.MAX_VALUE);

        mainGrid.add(leftCol, 0, 0);
        mainGrid.add(centerCol, 1, 0);
        mainGrid.add(rankCard, 2, 0);

        trendCard.getStyleClass().add("dash-card");
        trendCard.setMinHeight(245);

        container.getChildren().addAll(mainGrid, trendCard);
        setContent(container);

        farmBox.valueProperty().addListener((o, a, b) -> {
            if (!updatingFarms) emitFilter();
        });
        startPicker.valueProperty().addListener((o, a, b) -> emitFilter());
        endPicker.valueProperty().addListener((o, a, b) -> emitFilter());
    }

    private HBox buildHeader() {
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("dash-header-card");

        VBox titles = new VBox(2, titleLabel, subtitleLabel);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        header.getChildren().addAll(titles, liveBadge, spacer);

        if (showFarmFilter) {
            Label fLbl = new Label("Ferme");
            fLbl.getStyleClass().add("dash-filter-label");
            farmBox.setPromptText("Toutes les fermes");
            farmBox.setPrefWidth(165);
            header.getChildren().addAll(fLbl, farmBox);
        }

        Label sLbl = new Label("Du");
        sLbl.getStyleClass().add("dash-filter-label");
        startPicker.setPrefWidth(122);
        Label eLbl = new Label("Au");
        eLbl.getStyleClass().add("dash-filter-label");
        endPicker.setPrefWidth(122);

        Button refreshBtn = new Button("⟳ Actualiser");
        refreshBtn.getStyleClass().add("dash-btn-secondary");
        refreshBtn.setOnAction(e -> emitFilter());

        Button pdfBtn = new Button("📄 Rapport PDF");
        pdfBtn.getStyleClass().add("dash-btn-primary");
        pdfBtn.setOnAction(e -> exportPdf());

        header.getChildren().addAll(sLbl, startPicker, eLbl, endPicker, refreshBtn, pdfBtn);
        return header;
    }

    public void setOnFilterChanged(Consumer<FilterState> listener) {
        this.onFilterChanged = listener == null ? f -> {} : listener;
    }

    public FilterState currentFilter() {
        Ferme f = farmBox.getValue();
        LocalDate start = startPicker.getValue() == null ? LocalDate.now().minusDays(14) : startPicker.getValue();
        LocalDate end = endPicker.getValue() == null ? LocalDate.now() : endPicker.getValue();
        if (end.isBefore(start)) end = start;
        return new FilterState(f == null ? null : f.getIdFerme(), start, end);
    }

    private void emitFilter() {
        onFilterChanged.accept(currentFilter());
    }

    public void render(DashboardPayload payload) {
        this.lastPayload = payload;
        if (payload == null) return;
        titleLabel.setText(payload.title());
        subtitleLabel.setText(payload.subtitle());

        if (showFarmFilter && payload.farms() != null && farmBox.getItems().isEmpty()) {
            updatingFarms = true;
            try {
                farmBox.getItems().setAll(payload.farms());
            } finally {
                updatingFarms = false;
            }
        }

        renderLeftSparks(payload.leftSparks());
        renderGradientTiles(payload.tiles());
        renderDonutSection(payload.donutTabs());
        renderRankSection(payload.rankTabs());
        renderTrendSection(payload.trendTitle(), payload.barLegend(), payload.lineLegend(), payload.dailyTrend());
    }

    private void renderLeftSparks(List<SparkCard> sparks) {
        leftCol.getChildren().clear();
        if (sparks == null) return;
        for (SparkCard s : sparks) {
            VBox card = new VBox(6);
            card.getStyleClass().add("dash-card");
            HBox top = new HBox(8);
            top.setAlignment(Pos.CENTER_LEFT);
            Label dot = new Label("●");
            dot.setStyle("-fx-text-fill: " + s.colorHex() + "; -fx-font-size: 13px;");
            Label lbl = new Label(s.label());
            lbl.getStyleClass().add("dash-spark-label");
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Label val = new Label(s.value());
            val.getStyleClass().add("dash-spark-value");
            top.getChildren().addAll(dot, lbl, sp, val);

            Canvas cv = new Canvas(190, 46);
            drawSparkline(cv, s.series(), Color.web(s.colorHex()));
            Label sub = new Label(s.subtitle());
            sub.getStyleClass().add("dash-spark-sub");
            card.getChildren().addAll(top, cv, sub);
            VBox.setVgrow(card, Priority.ALWAYS);
            leftCol.getChildren().add(card);
        }
    }

    private void drawSparkline(Canvas canvas, double[] data, Color color) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.clearRect(0, 0, w, h);
        double[] pts = (data == null || data.length < 2) ? new double[]{1, 1.4, 1.2, 1.8, 1.5, 2.0, 1.9} : data;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double v : pts) { min = Math.min(min, v); max = Math.max(max, v); }
        double span = Math.max(1e-6, max - min);
        double pad = 6;
        g.setStroke(color);
        g.setLineWidth(2.6);
        g.setLineCap(StrokeLineCap.ROUND);
        g.beginPath();
        for (int i = 0; i < pts.length; i++) {
            double x = pad + (w - 2 * pad) * i / (pts.length - 1);
            double y = h - pad - ((pts[i] - min) / span) * (h - 2 * pad);
            if (i == 0) g.moveTo(x, y); else g.lineTo(x, y);
        }
        g.stroke();

        // Soft fill under curve
        g.lineTo(w - pad, h - 2);
        g.lineTo(pad, h - 2);
        g.closePath();
        g.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.22)),
                new Stop(1, Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.01))));
        g.fill();
    }

    private void renderGradientTiles(List<GradientTile> tiles) {
        tilesRow.getChildren().clear();
        if (tiles == null) return;
        for (int i = 0; i < Math.min(4, tiles.size()); i++) {
            GradientTile t = tiles.get(i);
            VBox box = new VBox(5);
            box.getStyleClass().addAll("dash-kpi-tile", TILE_STYLES[i % TILE_STYLES.length]);
            box.setAlignment(Pos.CENTER);
            HBox.setHgrow(box, Priority.ALWAYS);
            box.setMaxWidth(Double.MAX_VALUE);

            Label lbl = new Label(t.label());
            lbl.getStyleClass().add("dash-tile-label");
            lbl.setWrapText(true);
            Label val = new Label(t.value());
            val.getStyleClass().add("dash-tile-value");
            Label sub = new Label(t.subtitle());
            sub.getStyleClass().add("dash-tile-sub");
            box.getChildren().addAll(lbl, val, sub);
            tilesRow.getChildren().add(box);
        }
    }

    private void renderDonutSection(List<TabDataset> tabs) {
        donutCard.getChildren().clear();
        if (tabs == null || tabs.isEmpty()) {
            donutCard.getChildren().add(new Label("Aucune répartition disponible."));
            return;
        }
        if (activeDonutTab >= tabs.size()) activeDonutTab = 0;

        HBox bar = new HBox(8);
        bar.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Analyse & Répartition");
        title.getStyleClass().add("dash-section-title");
        bar.getChildren().add(title);
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            Button pill = new Button(tabs.get(i).tabLabel());
            pill.getStyleClass().add("dash-pill");
            if (i == activeDonutTab) pill.getStyleClass().add("dash-pill-active");
            pill.setOnAction(e -> { activeDonutTab = idx; renderDonutSection(tabs); });
            bar.getChildren().add(pill);
        }
        donutCard.getChildren().add(bar);

        TabDataset ds = tabs.get(activeDonutTab);
        HBox body = new HBox(22);
        body.setAlignment(Pos.CENTER_LEFT);
        body.setPadding(new Insets(6, 4, 4, 4));

        // Donut Canvas + center overlay
        Canvas donut = new Canvas(166, 166);
        drawDonut(donut, ds.items());
        Label cv = new Label(ds.centerValue());
        cv.setStyle("-fx-font-size: 19px; -fx-font-weight: 800; -fx-text-fill: #1E3A8A;");
        Label cl = new Label(ds.centerLabel());
        cl.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #64748B;");
        VBox centerTxt = new VBox(1, cv, cl);
        centerTxt.setAlignment(Pos.CENTER);
        centerTxt.setMouseTransparent(true);
        StackPane donutWrap = new StackPane(donut, centerTxt);
        donutWrap.setMinSize(166, 166);

        // 2-column legend grid
        GridPane legend = new GridPane();
        legend.setHgap(18);
        legend.setVgap(10);
        HBox.setHgrow(legend, Priority.ALWAYS);
        double total = ds.items().stream().mapToDouble(p -> p.value() == null ? 0 : Math.max(0, p.value().doubleValue())).sum();
        if (ds.items().isEmpty()) {
            legend.add(new Label("Aucune donnée pour ce filtre."), 0, 0);
        } else {
            for (int i = 0; i < Math.min(6, ds.items().size()); i++) {
                DashboardChartData.Point p = ds.items().get(i);
                double v = p.value() == null ? 0 : Math.max(0, p.value().doubleValue());
                double pct = total > 0 ? v * 100.0 / total : 0;
                Color col = PALETTE[i % PALETTE.length];
                Label dot = new Label("●");
                dot.setStyle("-fx-text-fill: " + toHex(col) + "; -fx-font-size: 12px;");
                Label name = new Label(clip(p.category(), 18));
                name.getStyleClass().add("dash-legend-label");
                Tooltip.install(name, new Tooltip(p.category() + " : " + formatNum(v)));
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                Label pctLbl = new Label(String.format(LOCALE, "%.1f%%", pct));
                pctLbl.getStyleClass().add("dash-legend-pct");
                HBox row = new HBox(6, dot, name, sp, pctLbl);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setMinWidth(138);
                legend.add(row, i % 2, i / 2);
            }
        }
        body.getChildren().addAll(donutWrap, legend);
        donutCard.getChildren().add(body);
    }

    private void drawDonut(Canvas canvas, List<DashboardChartData.Point> items) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.clearRect(0, 0, w, h);
        double pad = 16, d = Math.min(w, h) - pad * 2;
        double total = items.stream().mapToDouble(p -> p.value() == null ? 0 : Math.max(0, p.value().doubleValue())).sum();
        g.setLineWidth(20);
        g.setLineCap(StrokeLineCap.BUTT);
        if (total <= 0) {
            g.setStroke(Color.web("#E2E8F0"));
            g.strokeArc(pad, pad, d, d, 0, 360, ArcType.OPEN);
            return;
        }
        double start = 90;
        for (int i = 0; i < Math.min(7, items.size()); i++) {
            double v = items.get(i).value() == null ? 0 : Math.max(0, items.get(i).value().doubleValue());
            double extent = -(v / total) * 360.0;
            g.setStroke(PALETTE[i % PALETTE.length]);
            g.strokeArc(pad, pad, d, d, start, extent, ArcType.OPEN);
            start += extent;
        }
    }

    private void renderRankSection(List<RankDataset> tabs) {
        rankCard.getChildren().clear();
        if (tabs == null || tabs.isEmpty()) {
            rankCard.getChildren().add(new Label("Aucun classement disponible."));
            return;
        }
        if (activeRankTab >= tabs.size()) activeRankTab = 0;

        RankDataset ds = tabs.get(activeRankTab);
        Label title = new Label("Analyse par entité");
        title.getStyleClass().add("dash-section-title");
        HBox pills = new HBox(6);
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            Button pill = new Button(tabs.get(i).tabLabel());
            pill.getStyleClass().add("dash-pill");
            if (i == activeRankTab) pill.getStyleClass().add("dash-pill-active");
            pill.setOnAction(e -> { activeRankTab = idx; renderRankSection(tabs); });
            pills.getChildren().add(pill);
        }
        rankCard.getChildren().addAll(title, pills);

        double max = ds.items().stream().mapToDouble(p -> p.value() == null ? 0 : Math.max(0, p.value().doubleValue())).max().orElse(1);
        if (max <= 0) max = 1;

        VBox list = new VBox(10);
        list.setPadding(new Insets(6, 0, 0, 0));
        if (ds.items().isEmpty()) {
            list.getChildren().add(new Label("Aucune donnée enregistrée."));
        } else {
            for (int i = 0; i < Math.min(7, ds.items().size()); i++) {
                DashboardChartData.Point p = ds.items().get(i);
                double v = p.value() == null ? 0 : Math.max(0, p.value().doubleValue());
                double ratio = Math.max(0.05, Math.min(1.0, v / max));

                HBox meta = new HBox(6);
                meta.setAlignment(Pos.CENTER_LEFT);
                Label name = new Label(clip(p.category(), 20));
                name.getStyleClass().add("dash-bar-name");
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                Label valLbl = new Label(formatNum(v) + (ds.unit() == null || ds.unit().isBlank() ? "" : " " + ds.unit()));
                valLbl.getStyleClass().add("dash-bar-val");
                meta.getChildren().addAll(name, sp, valLbl);

                StackPane track = new StackPane();
                track.setAlignment(Pos.CENTER_LEFT);
                track.getStyleClass().add("dash-bar-track");
                Region fill = new Region();
                fill.getStyleClass().add(ds.green() ? "dash-bar-fill-green" : "dash-bar-fill");
                fill.maxWidthProperty().bind(track.widthProperty().multiply(ratio));
                track.getChildren().add(fill);
                Tooltip.install(track, new Tooltip(p.category() + " : " + valLbl.getText()));

                list.getChildren().add(new VBox(3, meta, track));
            }
        }
        rankCard.getChildren().add(list);
    }

    private void renderTrendSection(String title, String barLegend, String lineLegend, List<double[]> trend) {
        trendCard.getChildren().clear();
        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_LEFT);
        Label t = new Label(title != null ? title : "Tendance journalière");
        t.getStyleClass().add("dash-section-title");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label bDot = new Label("■ " + (barLegend != null ? barLegend : "Série 1"));
        bDot.setStyle("-fx-text-fill: #3B82F6; -fx-font-size: 11px; -fx-font-weight: 700;");
        Label lDot = new Label("● " + (lineLegend != null ? lineLegend : "Série 2"));
        lDot.setStyle("-fx-text-fill: #16A34A; -fx-font-size: 11px; -fx-font-weight: 700;");
        head.getChildren().addAll(t, sp, bDot, lDot);

        StackPane holder = new StackPane();
        holder.setMinHeight(195);
        holder.setPrefHeight(205);
        Canvas cv = new Canvas(980, 195);
        holder.getChildren().add(cv);
        holder.widthProperty().addListener((o, a, b) -> {
            cv.setWidth(Math.max(400, b.doubleValue() - 8));
            drawComboTrend(cv, trend);
        });
        drawComboTrend(cv, trend);

        trendCard.getChildren().addAll(head, holder);
    }

    private void drawComboTrend(Canvas canvas, List<double[]> trend) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.clearRect(0, 0, w, h);

        List<double[]> data = trend == null ? List.of() : trend;
        double padL = 52, padR = 24, padT = 16, padB = 30;
        double pw = w - padL - padR, ph = h - padT - padB;

        if (data.isEmpty()) {
            g.setFill(Color.web("#94A3B8"));
            g.fillText("Aucune donnée journalière enregistrée sur la période sélectionnée.", w / 2 - 170, h / 2);
            return;
        }

        double maxV = 1;
        for (double[] row : data) {
            maxV = Math.max(maxV, Math.max(row[1], row[2]));
        }
        maxV *= 1.2;

        // Gridlines
        g.setStroke(Color.web("#E2ECF9"));
        g.setLineWidth(1);
        g.setFill(Color.web("#64748B"));
        for (int i = 0; i <= 4; i++) {
            double gy = padT + ph * i / 4.0;
            g.strokeLine(padL, gy, padL + pw, gy);
            double v = maxV * (4 - i) / 4.0;
            g.fillText(formatCompact(v), 6, gy + 4);
        }

        int n = data.size();
        double step = pw / Math.max(1, n);
        double barW = Math.max(6, Math.min(26, step * 0.45));

        for (int i = 0; i < n; i++) {
            double[] r = data.get(i);
            double cx = padL + i * step + step / 2.0;
            double bh = (Math.max(0, r[1]) / maxV) * ph;
            double by = padT + ph - bh;
            g.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#4F86F7")),
                    new Stop(1, Color.web("#93C5FD"))));
            g.fillRoundRect(cx - barW / 2.0, by, barW, bh, 5, 5);

            if (n <= 15 || i % Math.max(1, n / 12) == 0 || i == n - 1) {
                String lbl = r[0] > 0 ? LocalDate.ofEpochDay((long) r[0]).format(SHORT_DATE) : "";
                g.setFill(Color.web("#64748B"));
                g.fillText(lbl, cx - 14, padT + ph + 19);
            }
        }

        // Line overlay
        g.setStroke(Color.web("#22C55E"));
        g.setLineWidth(2.6);
        g.setLineCap(StrokeLineCap.ROUND);
        g.beginPath();
        for (int i = 0; i < n; i++) {
            double cx = padL + i * step + step / 2.0;
            double ly = padT + ph - (Math.max(0, data.get(i)[2]) / maxV) * ph;
            if (i == 0) g.moveTo(cx, ly); else g.lineTo(cx, ly);
        }
        g.stroke();

        for (int i = 0; i < n; i++) {
            double cx = padL + i * step + step / 2.0;
            double ly = padT + ph - (Math.max(0, data.get(i)[2]) / maxV) * ph;
            g.setFill(Color.WHITE);
            g.fillOval(cx - 4.5, ly - 4.5, 9, 9);
            g.setFill(i == n - 1 ? Color.web("#F59E0B") : Color.web("#16A34A"));
            g.fillOval(cx - 3, ly - 3, 6, 6);
        }
    }

    private void exportPdf() {
        if (lastPayload == null) {
            AlertUtil.showError("Export PDF", "Attendez le chargement des indicateurs.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setInitialFileName("rapport-dashboard-" + lastPayload.spaceBadge().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-") + ".pdf");
        Node windowNode = getScene() == null ? null : getScene().getRoot();
        var file = fc.showSaveDialog(windowNode == null ? null : windowNode.getScene().getWindow());
        if (file == null) return;

        FilterState fs = currentFilter();
        Ferme f = farmBox.getValue();
        String filterTxt = (f == null ? "Toutes les fermes" : f.getNomFerme()) + " | " + fs.start() + " → " + fs.end();

        List<PdfGenerator.KpiCard> kpis = lastPayload.tiles().stream()
                .map(t -> new PdfGenerator.KpiCard(t.label(), t.value(), t.subtitle())).toList();

        TabDataset dt = lastPayload.donutTabs().isEmpty() ? null
                : lastPayload.donutTabs().get(Math.min(activeDonutTab, lastPayload.donutTabs().size() - 1));
        RankDataset rt = lastPayload.rankTabs().isEmpty() ? null
                : lastPayload.rankTabs().get(Math.min(activeRankTab, lastPayload.rankTabs().size() - 1));

        List<PdfGenerator.ChartItem> donutItems = dt == null ? List.of() : dt.items().stream()
                .map(p -> new PdfGenerator.ChartItem(p.category(), p.value() == null ? 0 : p.value().doubleValue())).toList();
        List<PdfGenerator.ChartItem> rankItems = rt == null ? List.of() : rt.items().stream()
                .map(p -> new PdfGenerator.ChartItem(p.category(), p.value() == null ? 0 : p.value().doubleValue())).toList();

        List<PdfGenerator.TrendPoint> tPoints = new ArrayList<>();
        if (lastPayload.dailyTrend() != null) {
            for (double[] row : lastPayload.dailyTrend()) {
                String lbl = row[0] > 0 ? LocalDate.ofEpochDay((long) row[0]).format(SHORT_DATE) : "";
                tPoints.add(new PdfGenerator.TrendPoint(lbl, row[1], row[2]));
            }
        }

        List<List<String>> tableRows = new ArrayList<>();
        for (SparkCard s : lastPayload.leftSparks()) {
            tableRows.add(List.of("Indicateur clé", s.label(), s.value(), s.subtitle()));
        }
        for (GradientTile t : lastPayload.tiles()) {
            tableRows.add(List.of("KPI Principal", t.label(), t.value(), t.subtitle()));
        }

        PdfGenerator.DashboardReportSpec spec = new PdfGenerator.DashboardReportSpec(
                lastPayload.title(),
                lastPayload.subtitle(),
                lastPayload.spaceBadge(),
                filterTxt,
                kpis,
                dt == null ? null : "Répartition — " + dt.tabLabel(),
                dt == null ? null : dt.centerValue(),
                dt == null ? null : dt.centerLabel(),
                donutItems,
                rt == null ? null : "Classement — " + rt.tabLabel(),
                rankItems,
                rt == null ? "" : rt.unit(),
                lastPayload.trendTitle(),
                lastPayload.barLegend(),
                lastPayload.lineLegend(),
                tPoints,
                "Synthèse des indicateurs du tableau de bord",
                List.of("Catégorie", "Indicateur", "Valeur", "Détail"),
                tableRows,
                "ORANGIA · Rapport généré en direct depuis la base PostgreSQL (" + filterTxt + ")"
        );
        PdfGenerator.generateDashboardReport(file.toPath(), spec);
        AlertUtil.showInfo("Rapport PDF exporté", "Le rapport coloré avec tableau de bord a été enregistré dans :\n" + file.getAbsolutePath());
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X", (int) (c.getRed() * 255), (int) (c.getGreen() * 255), (int) (c.getBlue() * 255));
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String formatNum(double v) {
        return NumberFormat.getNumberInstance(LOCALE).format(Math.abs(v - Math.rint(v)) < 0.01 ? Math.rint(v) : v);
    }

    private static String formatCompact(double v) {
        if (v >= 1_000_000) return String.format(LOCALE, "%.1fM", v / 1_000_000.0);
        if (v >= 1_000) return String.format(LOCALE, "%.1fk", v / 1_000.0);
        return formatNum(v);
    }
}
