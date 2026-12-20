package com.orangia.dao.interfaces;

import com.orangia.model.DashboardChartData;
import com.orangia.model.RHDashboardDetails;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface DashboardAnalyticsDAO {
    DashboardChartData findAdminHistory();
    DashboardChartData findResponsableHistory(long fermeId);
    DashboardChartData findRhHistory();
    DashboardChartData findComptableHistory();

    default RHDashboardDetails findRhDashboardDetails() {
        return new RHDashboardDetails(List.of(), List.of());
    }

    /**
     * Retourne les statistiques analytiques enrichies filtrées par ferme et période
     * (utilisées pour les tableaux de bord modernes et les rapports PDF colorés).
     */
    default Map<String, Object> findRichSnapshot(String space, Long farmId, LocalDate debut, LocalDate fin) {
        return Map.of();
    }
}
