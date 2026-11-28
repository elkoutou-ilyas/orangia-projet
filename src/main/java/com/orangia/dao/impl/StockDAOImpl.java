package com.orangia.dao.impl;

import com.orangia.dao.interfaces.StockDAO;
import com.orangia.database.BaseDAO;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class StockDAOImpl extends BaseDAO implements StockDAO {

    @Override
    public Optional<BigDecimal> findStockByFermeId(Long idFerme) {
        if (idFerme == null) {
            return Optional.empty();
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT stock_disponible FROM V_STOCK_FERME WHERE id_ferme = ?")) {
            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.ofNullable(rs.getBigDecimal("stock_disponible"));
                }
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture stock par ferme", e);
        }
    }

    @Override
    public Map<Long, BigDecimal> findAllStock() {
        Map<Long, BigDecimal> map = new HashMap<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT id_ferme, stock_disponible FROM V_STOCK_FERME");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Long id = rs.getLong("id_ferme");
                if (rs.wasNull()) {
                    continue;
                }
                map.put(id, rs.getBigDecimal("stock_disponible"));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture stock", e);
        }
        return map;
    }
}
