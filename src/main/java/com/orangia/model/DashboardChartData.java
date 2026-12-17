package com.orangia.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable, database-backed points used by the shared dashboard charts. */
public record DashboardChartData(Map<String, List<Point>> charts) {
    public DashboardChartData {
        Map<String, List<Point>> copy = new LinkedHashMap<>();
        if (charts != null) charts.forEach((key, points) -> copy.put(key, List.copyOf(points)));
        charts = Map.copyOf(copy);
    }

    public List<Point> chart(String key) {
        return charts.getOrDefault(key, List.of());
    }

    public record Point(String series, String category, BigDecimal value) {
        public Point {
            series = series == null ? "" : series;
            category = category == null ? "" : category;
            value = value == null ? BigDecimal.ZERO : value;
        }
    }
}
