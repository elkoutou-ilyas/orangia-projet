package com.orangia.dao.impl;

import com.orangia.dao.interfaces.StockDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Implementation JDBC de {@link StockDAO} : lecture seule de V_STOCK_FERME.
 * Le stock n'est jamais ecrit ni saisi manuellement.
 */
public class StockDAOImpl extends BaseDAO implements StockDAO {

    @Override
    public Optional<BigDecimal> findStockByFermeId(Long idFerme) {
        String sql = "SELECT stock_disponible FROM V_STOCK_FERME WHERE id_ferme = ?";
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(rs.getBigDecimal("stock_disponible"))
                        : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture du stock de la ferme " + idFerme, e);
        }
    }

    @Override
    public Map<Long, BigDecimal> findAllStock() {
        String sql = "SELECT id_ferme, stock_disponible FROM V_STOCK_FERME ORDER BY id_ferme";
        Map<Long, BigDecimal> stock = new LinkedHashMap<>();
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                stock.put(rs.getLong("id_ferme"), rs.getBigDecimal("stock_disponible"));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture du stock", e);
        }
        return stock;
    }
}
