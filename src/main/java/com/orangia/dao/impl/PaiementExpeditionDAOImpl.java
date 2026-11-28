package com.orangia.dao.impl;

import com.orangia.dao.interfaces.PaiementExpeditionDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.PaiementExpedition;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implémentation JDBC de PaiementExpeditionDAO.
 *
 * typeOperation est présent dans le Model mais absent de PAIEMENT_EXPEDITION :
 * il n'est pas persisté (migration externe requise).
 */
public class PaiementExpeditionDAOImpl extends BaseDAO implements PaiementExpeditionDAO {

    private PaiementExpedition map(ResultSet rs) throws SQLException {
        PaiementExpedition p = new PaiementExpedition();
        p.setIdPaiement(rs.getLong("id_paiement"));
        p.setIdExpedition(rs.getLong("id_expedition"));
        p.setMontantPaye(rs.getBigDecimal("montant_paye"));
        Date d = rs.getDate("date_paiement");
        if (d != null) {
            p.setDatePaiement(d.toLocalDate());
        }
        p.setModePaiement(rs.getString("mode_paiement"));
        p.setReference(rs.getString("reference"));
        p.setEnregistrePar((Long) rs.getObject("enregistre_par"));
        // typeOperation non persiste : colonne absente
        return p;
    }

    @Override
    public Optional<PaiementExpedition> findById(Long idPaiement) {
        if (idPaiement == null) {
            return Optional.empty();
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM PAIEMENT_EXPEDITION WHERE id_paiement = ?")) {
            ps.setLong(1, idPaiement);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture paiement expedition", e);
        }
    }

    @Override
    public List<PaiementExpedition> findAll() {
        List<PaiementExpedition> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM PAIEMENT_EXPEDITION ORDER BY date_paiement DESC, id_paiement DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture paiements expedition", e);
        }
        return list;
    }

    @Override
    public List<PaiementExpedition> findByExpeditionId(Long idExpedition) {
        List<PaiementExpedition> list = new ArrayList<>();
        if (idExpedition == null) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM PAIEMENT_EXPEDITION WHERE id_expedition = ? ORDER BY date_paiement DESC")) {
            ps.setLong(1, idExpedition);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture paiements par expedition", e);
        }
        return list;
    }

    @Override
    public PaiementExpedition save(PaiementExpedition paiement) {
        String sql = "INSERT INTO PAIEMENT_EXPEDITION (id_expedition, montant_paye, date_paiement, mode_paiement, reference, enregistre_par) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, paiement.getIdExpedition());
            if (paiement.getMontantPaye() != null) {
                ps.setBigDecimal(2, paiement.getMontantPaye());
            } else {
                ps.setNull(2, Types.NUMERIC);
            }
            if (paiement.getDatePaiement() != null) {
                ps.setDate(3, Date.valueOf(paiement.getDatePaiement()));
            } else {
                ps.setNull(3, Types.DATE);
            }
            ps.setString(4, paiement.getModePaiement());
            ps.setString(5, paiement.getReference());
            if (paiement.getEnregistrePar() != null) {
                ps.setLong(6, paiement.getEnregistrePar());
            } else {
                ps.setNull(6, Types.BIGINT);
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    paiement.setIdPaiement(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur creation paiement expedition", e);
        }
        return paiement;
    }
}
