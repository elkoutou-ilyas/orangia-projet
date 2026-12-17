package com.orangia.model;

import java.util.List;

/** Real, database-backed breakdown and recent events for the RH dashboard. */
public record RHDashboardDetails(List<DashboardChartData.Point> parFerme,
                                 List<DashboardChartData.Point> parPoste) {
    public RHDashboardDetails {
        parFerme = parFerme == null ? List.of() : List.copyOf(parFerme);
        parPoste = parPoste == null ? List.of() : List.copyOf(parPoste);
    }
}
