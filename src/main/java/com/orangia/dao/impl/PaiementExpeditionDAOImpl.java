package com.orangia.dao.impl;

import com.orangia.database.BaseDAO;
import com.orangia.dao.interfaces.PaiementExpeditionDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.PaiementExpedition;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;
import java.util.function.Consumer;

public class PaiementExpeditionDAOImpl extends BaseDAO implements PaiementExpeditionDAO {

    private PaiementExpedition map(ResultSet rs) throws SQLException {
        PaiementExpedition p = new PaiementExpedition();
        p.setIdPaiement(rs.getLong("id_paiement"));
        p.setIdExpedition(rs.getLong("id_expedition"));
        p.setTypeOperation(rs.getString("type_operation"));
        p.setMontantPaye(rs.getBigDecimal("montant"));
        Date d = rs.getDate("date_paiement");
        if (d != null) {
            p.setDatePaiement(d.toLocalDate());
        }
        p.setModePaiement(rs.getString("mode_paiement"));
        p.setReference(rs.getString("reference"));
        p.setObservation(rs.getString("observation"));
        p.setEnregistrePar((Long) rs.getObject("enregistre_par"));
        return p;
    }

    @Override
    public Optional<PaiementExpedition> findById(Long id) {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM PAIEMENT_EXPEDITION WHERE id_paiement = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture paiement", e);
        }
    }

    @Override
    public List<PaiementExpedition> findAll() {
        List<PaiementExpedition> list = new ArrayList<>();
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM PAIEMENT_EXPEDITION ORDER BY date_paiement DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture paiements", e);
        }
        return list;
    }

    @Override
    public List<PaiementExpedition> findByExpeditionId(Long idExpedition) {
        List<PaiementExpedition> list = new ArrayList<>();
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT * FROM PAIEMENT_EXPEDITION WHERE id_expedition = ? "
                             + "ORDER BY date_paiement DESC")) {
            ps.setLong(1, idExpedition);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture paiements de l'expedition", e);
        }
        return list;
    }

    @Override
    public PaiementExpedition save(PaiementExpedition paiement) {
        String sql = "INSERT INTO PAIEMENT_EXPEDITION (id_expedition, montant, date_paiement, "
                + "mode_paiement, reference, enregistre_par, type_operation, observation) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, paiement.getIdExpedition());
            ps.setBigDecimal(2, paiement.getMontantPaye());
            ps.setDate(3, paiement.getDatePaiement() == null ? null
                    : Date.valueOf(paiement.getDatePaiement()));
            ps.setString(4, paiement.getModePaiement());
            ps.setString(5, paiement.getReference());
            if (paiement.getEnregistrePar() != null) {
                ps.setLong(6, paiement.getEnregistrePar());
            } else {
                ps.setNull(6, Types.BIGINT);
            }
            ps.setString(7, paiement.getTypeOperation() == null
                    ? "PAIEMENT" : paiement.getTypeOperation());
            ps.setString(8, paiement.getObservation());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    paiement.setIdPaiement(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur creation paiement", e);
        }
        return paiement;
    }

    @Override
    public PaiementExpedition saveAtomically(PaiementExpedition paiement, Consumer<PaiementExpeditionDAO.FinancialState> validator) {
        String lockSql = "SELECT statut, montant_total FROM EXPEDITION WHERE id_expedition=? FOR UPDATE";
        String insertSql = "INSERT INTO PAIEMENT_EXPEDITION (id_expedition, montant, date_paiement, mode_paiement, reference, enregistre_par, type_operation, observation) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c=getConnection()) {
            boolean autoCommit=c.getAutoCommit(); c.setAutoCommit(false); Throwable failure=null;
            try {
                try(PreparedStatement lock=c.prepareStatement(lockSql)) {
                    lock.setLong(1,paiement.getIdExpedition());
                    try(ResultSet rs=lock.executeQuery()) {
                        if(!rs.next()) throw new DatabaseException("Expedition introuvable : "+paiement.getIdExpedition());
                        BigDecimal total=rs.getBigDecimal("montant_total"); String status=rs.getString("statut");
                        try(PreparedStatement balance=c.prepareStatement("SELECT COALESCE(SUM(CASE WHEN type_operation IN ('REMBOURSEMENT','ANNULATION_FINANCIERE') THEN -montant ELSE montant END),0) AS net_paye FROM PAIEMENT_EXPEDITION WHERE id_expedition=?")) {
                            balance.setLong(1,paiement.getIdExpedition());
                            try(ResultSet amount=balance.executeQuery()) { amount.next(); validator.accept(new PaiementExpeditionDAO.FinancialState(total,amount.getBigDecimal("net_paye"),status)); }
                        }
                    }
                }
                try(PreparedStatement ps=c.prepareStatement(insertSql,Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1,paiement.getIdExpedition()); ps.setBigDecimal(2,paiement.getMontantPaye());
                    ps.setDate(3,paiement.getDatePaiement()==null?null:Date.valueOf(paiement.getDatePaiement()));
                    ps.setString(4,paiement.getModePaiement()); ps.setString(5,paiement.getReference());
                    if(paiement.getEnregistrePar()==null)ps.setNull(6,Types.BIGINT);else ps.setLong(6,paiement.getEnregistrePar());
                    ps.setString(7,paiement.getTypeOperation()==null?"PAIEMENT":paiement.getTypeOperation());ps.setString(8,paiement.getObservation());
                    ps.executeUpdate(); try(ResultSet keys=ps.getGeneratedKeys()){if(keys.next())paiement.setIdPaiement(keys.getLong(1));}
                }
                c.commit();
            } catch(SQLException|RuntimeException ex){failure=ex;try{c.rollback();}catch(SQLException rollback){ex.addSuppressed(rollback);}throw ex;}
            finally {try{c.setAutoCommit(autoCommit);}catch(SQLException restore){if(failure!=null)failure.addSuppressed(restore);else throw restore;}}
        } catch(SQLException e){throw new DatabaseException("Erreur lors de l'enregistrement atomique du paiement",e);}
        return paiement;
    }
}
