package com.orangia.dao.impl;

import com.orangia.database.BaseDAO;
import com.orangia.dao.interfaces.DashboardDAO;
import com.orangia.exception.DatabaseException;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

/** Implémentation JDBC des vues V_DASHBOARD_* */
public class DashboardDAOImpl extends BaseDAO implements DashboardDAO {

    @Override
    public Map<String, Object> findComptableDashboard() {
        return findOne("V_DASHBOARD_COMPTABLE");
    }

    @Override
    public Map<String, Object> findAdminDashboard() {
        return findOne("V_DASHBOARD_ADMIN");
    }

    @Override
    public Map<String, Object> findRhDashboard() {
        return findOne("V_DASHBOARD_RH");
    }

    private Map<String, Object> findOne(String viewName) {
        String sql = "SELECT * FROM " + viewName;
        try (Connection connection = getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(sql)) {

            if (!rs.next()) {
                return new LinkedHashMap<>();
            }

            Map<String, Object> result = new LinkedHashMap<>();
            ResultSetMetaData metadata = rs.getMetaData();
            for (int column = 1; column <= metadata.getColumnCount(); column++) {
                String name = metadata.getColumnLabel(column);
                result.put(name, rs.getObject(column));
            }
            return result;
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture du dashboard " + viewName, e);
        }
    }
}
