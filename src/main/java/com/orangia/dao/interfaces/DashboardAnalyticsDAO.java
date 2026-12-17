package com.orangia.dao.interfaces;

import com.orangia.model.DashboardChartData;
import com.orangia.model.RHDashboardDetails;

public interface DashboardAnalyticsDAO {
    DashboardChartData findAdminHistory();
    DashboardChartData findResponsableHistory(long fermeId);
    DashboardChartData findRhHistory();
    DashboardChartData findComptableHistory();

    default RHDashboardDetails findRhDashboardDetails() {
        return new RHDashboardDetails(java.util.List.of(), java.util.List.of());
    }
}
