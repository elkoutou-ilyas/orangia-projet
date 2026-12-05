package com.orangia.dao.impl;

import com.orangia.dao.interfaces.DashboardDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Implementation JDBC de {@link DashboardDAO}.
 *
 * <p>Les indicateurs proviennent exclusivement des vues definies dans
 * {@code 003_views.sql} : {@code V_DASHBOARD_ADMIN},
 * {@code V_DASHBOARD_COMPTABLE} et {@code V_DASHBOARD_RH}. Aucun calcul metier
 * n'est duplique ici ; chaque vue retourne une ligne dont les colonnes sont
 * exposees telles quelles dans la {@link Map} resultante.</p>
 */
public class DashboardDAOImpl extends BaseDAO implements DashboardDAO {

    private static final String ADMIN_SQL = "SELECT * FROM V_DASHBOARD_ADMIN";
    private static final String COMPTABLE_SQL = "SELECT * FROM V_DASHBOARD_COMPTABLE";
    private static final String RH_SQL = "SELECT * FROM V_DASHBOARD_RH";

    @Override
    public Map<String, Object> findComptableDashboard() {
        return readSingleRow(COMPTABLE_SQL, "dashboard comptable");
    }

    @Override
    public Map<String, Object> findAdminDashboard() {
        return readSingleRow(ADMIN_SQL, "dashboard administrateur");
    }

    @Override
    public Map<String, Object> findRhDashboard() {
        return readSingleRow(RH_SQL, "dashboard RH");
    }

    private Map<String, Object> readSingleRow(String sql, String libelle) {
        Map<String, Object> resultat = new LinkedHashMap<>();
        try (Connection connexion = getConnection();
             PreparedStatement statement = connexion.prepareStatement(sql);
             ResultSet resultatJdbc = statement.executeQuery()) {

            if (resultatJdbc.next()) {
                ResultSetMetaData metadata = resultatJdbc.getMetaData();
                int colonnes = metadata.getColumnCount();
                for (int i = 1; i <= colonnes; i++) {
                    resultat.put(metadata.getColumnLabel(i), resultatJdbc.getObject(i));
                }
            }
            return resultat;
        } catch (SQLException e) {
            throw new DatabaseException(
                    "Erreur lors de la lecture du " + libelle, e);
        }
    }
}
