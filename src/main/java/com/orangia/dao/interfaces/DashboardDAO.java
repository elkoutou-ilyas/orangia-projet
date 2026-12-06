package com.orangia.dao.interfaces;

import java.util.Map;

/** Accès aux indicateurs clés des vues dashboard. */
public interface DashboardDAO {
    Map<String, Object> findComptableDashboard();

    Map<String, Object> findAdminDashboard();

    Map<String, Object> findRhDashboard();
}
