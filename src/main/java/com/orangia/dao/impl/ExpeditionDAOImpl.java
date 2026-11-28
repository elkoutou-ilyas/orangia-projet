package com.orangia.dao.impl;

import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.Expedition;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implémentation JDBC de ExpeditionDAO.
 *
 * Le Model utilise un statut unique, alors que la base possède statut_expedition et
 * statut_confirmation. Le mapping est fait sur statut_expedition ; statut_confirmation
 * est initialisé à EN_ATTENTE à la création.
 * Les champs motifAnnulation, annulePar, dateAnnulation, dateCreation, dateModification,
 * numeroVersion et idDocumentBonLivraison sont absents de EXPEDITION et ne sont pas persistés.
 */
public class ExpeditionDAOImpl extends BaseDAO implements ExpeditionDAO {

    private Expedition map(ResultSet rs) throws SQLException {
        Expedition e = new Expedition();
        e.setIdExpedition(rs.getLong("id_expedition"));
        e.setIdFerme(rs.getLong("id_ferme"));
        e.setIdClient(rs.getLong("id_client"));
        e.setReference(rs.getString("reference"));
        Date d = rs.getDate("date_expedition");
        if (d != null) {
            e.setDateExpedition(d.toLocalDate());
        }
        e.setQuantiteKg(rs.getBigDecimal("quantite_kg"));
        e.setQuantiteFacturee(rs.getBigDecimal("quantite_facturee"));
        e.setPrixUnitaire(rs.getBigDecimal("prix_unitaire"));
        e.setMontantTotal(rs.getBigDecimal("montant_total"));
        e.setStatut(rs.getString("statut_expedition"));
        e.setMotifRefus(rs.getString("motif_refus"));
        long confirmePar = rs.getLong("confirme_par");
        e.setConfirmePar(rs.wasNull() ? null : confirmePar);
        e.setCreePar(rs.getLong("cree_par"));
        e.setObservation(rs.getString("observation"));
        // champs non persistes restent a leur valeur par defaut
        return e;
    }

    @Override
    public Optional<Expedition> findById(Long idExpedition) {
        if (idExpedition == null) {
            return Optional.empty();
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM EXPEDITION WHERE id_expedition = ?")) {
            ps.setLong(1, idExpedition);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture expedition", e);
        }
    }

    @Override
    public List<Expedition> findAll() {
        List<Expedition> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM EXPEDITION ORDER BY date_expedition DESC, id_expedition DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture expeditions", e);
        }
        return list;
    }

    @Override
    public List<Expedition> findByFermeId(Long idFerme) {
        List<Expedition> list = new ArrayList<>();
        if (idFerme == null) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM EXPEDITION WHERE id_ferme = ? ORDER BY date_expedition DESC")) {
            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture expeditions par ferme", e);
        }
        return list;
    }

    @Override
    public List<Expedition> findByClientId(Long idClient) {
        List<Expedition> list = new ArrayList<>();
        if (idClient == null) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM EXPEDITION WHERE id_client = ? ORDER BY date_expedition DESC")) {
            ps.setLong(1, idClient);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture expeditions par client", e);
        }
        return list;
    }

    @Override
    public List<Expedition> findByStatus(String statut) {
        List<Expedition> list = new ArrayList<>();
        if (statut == null || statut.isBlank()) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM EXPEDITION WHERE statut_expedition = ? ORDER BY date_expedition DESC")) {
            ps.setString(1, statut);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture expeditions par statut", e);
        }
        return list;
    }

    @Override
    public List<Expedition> findPendingConfirmation() {
        List<Expedition> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM EXPEDITION WHERE statut_confirmation = 'EN_ATTENTE' OR statut_confirmation = 'EN_ATTENTE_CONFIRMATION' ORDER BY date_expedition DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture expeditions en attente", e);
        }
        return list;
    }

    @Override
    public Expedition save(Expedition expedition) {
        String sql = "INSERT INTO EXPEDITION (id_ferme, id_client, reference, date_expedition, quantite_kg, "
                + "quantite_facturee, prix_unitaire, montant_total, statut_expedition, statut_confirmation, "
                + "motif_refus, confirme_par, cree_par, observation) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, expedition.getIdFerme());
            ps.setLong(2, expedition.getIdClient());
            ps.setString(3, expedition.getReference());
            ps.setDate(4, expedition.getDateExpedition() != null ? Date.valueOf(expedition.getDateExpedition()) : null);
            ps.setBigDecimal(5, expedition.getQuantiteKg());
            if (expedition.getQuantiteFacturee() != null) {
                ps.setBigDecimal(6, expedition.getQuantiteFacturee());
            } else {
                ps.setNull(6, Types.NUMERIC);
            }
            if (expedition.getPrixUnitaire() != null) {
                ps.setBigDecimal(7, expedition.getPrixUnitaire());
            } else {
                ps.setNull(7, Types.NUMERIC);
            }
            if (expedition.getMontantTotal() != null) {
                ps.setBigDecimal(8, expedition.getMontantTotal());
            } else {
                ps.setNull(8, Types.NUMERIC);
            }
            ps.setString(9, expedition.getStatut() == null ? "BROUILLON" : expedition.getStatut());
            ps.setString(10, "EN_ATTENTE");
            ps.setString(11, expedition.getMotifRefus());
            if (expedition.getConfirmePar() != null) {
                ps.setLong(12, expedition.getConfirmePar());
            } else {
                ps.setNull(12, Types.BIGINT);
            }
            ps.setLong(13, expedition.getCreePar());
            ps.setString(14, expedition.getObservation());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    expedition.setIdExpedition(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur creation expedition", e);
        }
        return expedition;
    }

    @Override
    public void update(Expedition expedition) {
        String sql = "UPDATE EXPEDITION SET id_ferme = ?, id_client = ?, reference = ?, date_expedition = ?, "
                + "quantite_kg = ?, quantite_facturee = ?, prix_unitaire = ?, montant_total = ?, "
                + "statut_expedition = ?, motif_refus = ?, confirme_par = ?, observation = ? "
                + "WHERE id_expedition = ?";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, expedition.getIdFerme());
            ps.setLong(2, expedition.getIdClient());
            ps.setString(3, expedition.getReference());
            ps.setDate(4, expedition.getDateExpedition() != null ? Date.valueOf(expedition.getDateExpedition()) : null);
            ps.setBigDecimal(5, expedition.getQuantiteKg());
            if (expedition.getQuantiteFacturee() != null) {
                ps.setBigDecimal(6, expedition.getQuantiteFacturee());
            } else {
                ps.setNull(6, Types.NUMERIC);
            }
            if (expedition.getPrixUnitaire() != null) {
                ps.setBigDecimal(7, expedition.getPrixUnitaire());
            } else {
                ps.setNull(7, Types.NUMERIC);
            }
            if (expedition.getMontantTotal() != null) {
                ps.setBigDecimal(8, expedition.getMontantTotal());
            } else {
                ps.setNull(8, Types.NUMERIC);
            }
            ps.setString(9, expedition.getStatut());
            ps.setString(10, expedition.getMotifRefus());
            if (expedition.getConfirmePar() != null) {
                ps.setLong(11, expedition.getConfirmePar());
            } else {
                ps.setNull(11, Types.BIGINT);
            }
            ps.setString(12, expedition.getObservation());
            ps.setLong(13, expedition.getIdExpedition());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur modification expedition", e);
        }
    }

    @Override
    public void cancel(Long idExpedition) {
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "UPDATE EXPEDITION SET statut_expedition = 'ANNULEE' WHERE id_expedition = ?")) {
            ps.setLong(1, idExpedition);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur annulation expedition", e);
        }
    }

    @Override
    public List<Expedition> findVersionsByExpeditionId(Long idExpedition) {
        // Pas de colonne de version dans EXPEDITION : retourne l'expedition elle-meme si elle existe.
        List<Expedition> list = new ArrayList<>();
        if (idExpedition == null) {
            return list;
        }
        findById(idExpedition).ifPresent(list::add);
        return list;
    }
}
