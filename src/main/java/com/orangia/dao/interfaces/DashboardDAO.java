
package com.orangia.dao.interfaces;

import java.util.Map;

/**
 * Interface DAO pour récupérer les indicateurs du tableau de bord.
 */
public interface DashboardDAO {

    /**
     * Récupère les indicateurs du dashboard Comptable.
     */
    Map<String, Object> findComptableDashboard();

    /**
     * Récupère les indicateurs du dashboard Administrateur.
     */
    Map<String, Object> findAdminDashboard();

    /**
     * Récupère les indicateurs du dashboard RH.
     */
    Map<String, Object> findRhDashboard();
}
