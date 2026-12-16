package com.orangia.util;

import com.orangia.model.DashboardChartData;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.text.NumberFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Consistent native JavaFX chart presentation for all Orangia dashboards. */
public final class DashboardChartFactory {
    private DashboardChartFactory() { }

    public record Metric(String dataKey, String seriesName, String label) { }
    public record UnitGroup(String label, String unit, List<Metric> metrics) {
        public UnitGroup { metrics = List.copyOf(metrics); }
        @Override public String toString() { return label; }
    }

    public static GridPane createUnified(DashboardChartData data, List<UnitGroup> groups) {
        GridPane root = new GridPane();
        root.getStyleClass().add("analytics-grid");
        root.setMaxWidth(Double.MAX_VALUE);
        ColumnConstraints column = new ColumnConstraints();
        column.setPercentWidth(100);
        column.setHgrow(Priority.ALWAYS);
        root.getColumnConstraints().add(column);

        VBox panel = new VBox(10);
        panel.getStyleClass().add("analytics-unified-panel");
        panel.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(panel, Priority.ALWAYS);

        Label title = new Label("Évolution des indicateurs");
        title.getStyleClass().add("analytics-panel-title");
        Label groupLabel = new Label("Période et unité");
        groupLabel.getStyleClass().add("analytics-control-label");
        ComboBox<UnitGroup> selector = new ComboBox<>();
        selector.getItems().setAll(groups == null ? List.of() : groups);
        selector.setMaxWidth(300);
        HBox selectRow = new HBox(10, groupLabel, selector);
        selectRow.getStyleClass().add("analytics-control-row");

        FlowPane metrics = new FlowPane(12, 8);
        metrics.getStyleClass().add("analytics-metric-controls");
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Mois");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setForceZeroInRange(false);
        LineChart<String, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.getStyleClass().add("analytics-line");
        chart.setAnimated(false);
        chart.setCreateSymbols(true);
        chart.setLegendVisible(true);
        chart.setMinHeight(260);
        chart.setPrefHeight(360);
        chart.setMaxHeight(420);
        chart.setMaxWidth(Double.MAX_VALUE);

        Label empty = new Label("Données historiques indisponibles pour cette sélection.");
        empty.getStyleClass().add("analytics-empty");
        empty.setWrapText(true);
        StackPane chartArea = new StackPane(chart, empty);
        chartArea.getStyleClass().add("analytics-chart-area");
        chartArea.setMinHeight(260);
        chartArea.setPrefHeight(360);
        chartArea.setMaxHeight(420);
        chartArea.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(chartArea, Priority.ALWAYS);
        Label notice = new Label();
        notice.getStyleClass().add("analytics-chart-notice");
        notice.setWrapText(true);
        panel.getChildren().addAll(title, selectRow, metrics, chartArea, notice);
        root.add(panel, 0, 0);

        Runnable render = () -> {
            chart.getData().clear();
            int rendered = 0;
            int insufficient = 0;
            for (var node : metrics.getChildren()) {
                if (!(node instanceof CheckBox check) || !check.isSelected()) continue;
                Metric metric = (Metric) check.getUserData();
                List<DashboardChartData.Point> points = data == null ? List.of() : data.chart(metric.dataKey()).stream()
                        .filter(point -> metric.seriesName() == null || metric.seriesName().equals(point.series()))
                        .sorted(Comparator.comparing(DashboardChartData.Point::category)).toList();
                if (points.stream().map(DashboardChartData.Point::category).distinct().count() < 2) {
                    insufficient++;
                    continue;
                }
                XYChart.Series<String, Number> series = new XYChart.Series<>();
                series.setName(metric.label());
                for (DashboardChartData.Point point : points) {
                    String month = point.category().length() == 7
                            ? point.category().substring(5) + "/" + point.category().substring(0, 4)
                            : point.category();
                    XYChart.Data<String, Number> value = new XYChart.Data<>(month, point.value().doubleValue());
                    value.nodeProperty().addListener((obs, before, nodeValue) -> {
                        if (nodeValue != null) Tooltip.install(nodeValue, new Tooltip(metric.label() + " · " + month + " : "
                                + NumberFormat.getNumberInstance(Locale.FRENCH).format(point.value())));
                    });
                    series.getData().add(value);
                }
                chart.getData().add(series);
                rendered++;
            }
            boolean hasData = rendered > 0;
            chart.setVisible(hasData);
            chart.setManaged(hasData);
            empty.setText(metrics.getChildren().stream().anyMatch(n -> n instanceof CheckBox c && c.isSelected())
                    ? "Données historiques insuffisantes : au moins deux mois sont nécessaires pour tracer une courbe."
                    : "Sélectionnez au moins un indicateur.");
            empty.setVisible(!hasData);
            empty.setManaged(!hasData);
            notice.setText(insufficient > 0 && rendered > 0
                    ? "Certaines séries ne disposent pas encore de deux mois d’historique." : "");
            notice.setManaged(!notice.getText().isBlank());
        };

        selector.valueProperty().addListener((obs, oldValue, selected) -> {
            metrics.getChildren().clear();
            if (selected != null) {
                yAxis.setLabel(selected.unit());
                for (Metric metric : selected.metrics()) {
                    CheckBox toggle = new CheckBox(metric.label());
                    toggle.getStyleClass().add("analytics-metric-toggle");
                    toggle.setUserData(metric);
                    toggle.setSelected(true);
                    toggle.selectedProperty().addListener((o, before, after) -> render.run());
                    metrics.getChildren().add(toggle);
                }
            }
            render.run();
        });
        if (!selector.getItems().isEmpty()) selector.getSelectionModel().selectFirst();
        else render.run();
        return root;
    }
}
