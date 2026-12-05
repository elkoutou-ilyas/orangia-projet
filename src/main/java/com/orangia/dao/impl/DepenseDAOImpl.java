package com.orangia.dao.impl;

import com.orangia.database.BaseDAO;
import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Depense;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DepenseDAOImpl extends BaseDAO implements DepenseDAO {

    private Depense map(ResultSet rs) throws SQLException {
        Depense d = new Depense();
        d.setIdDepense(rs.getLong("id_depense"));
        d.setIdFerme(rs.getLong("id_ferme"));
        d.setIdDemande((Long) rs.getObject("id_demande"));
        d.setReference(rs.getString("reference"));
        d.setCategorie(rs.getString("categorie"));
        d.setDescription(rs.getString("description"));
        d.setFournisseur(rs.getString("fournisseur"));
        d.setMontant(rs.getBigDecimal("montant"));
        Date dt = rs.getDate("date_depense");
        if (dt != null) {
            d.setDateDepense(dt.toLocalDate());
        }
        d.setModePaiement(rs.getString("mode_paiement"));
        d.setStatut(rs.getString("statut"));
        d.setMotifAnnulation(rs.getString("motif_annulation"));
        d.setAnnulePar(rs.getObject("annule_par", Long.class));
        d.setDateAnnulation(rs.getObject("date_annulation", OffsetDateTime.class));
        d.setEnregistrePar((Long) rs.getObject("enregistre_par"));
        return d;
    }

    @Override
    public Optional<Depense> findById(Long idDepense) {
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM DEPENSE WHERE id_depense = ?")) {
            ps.setLong(1, idDepense);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture depense", e);
        }
    }

    @Override
    public List<Depense> findAll() {
        List<Depense> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM DEPENSE ORDER BY date_depense DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture depenses", e);
        }
        return list;
    }

    @Override
    public List<Depense> findByFermeId(Long idFerme) {
        List<Depense> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM DEPENSE WHERE id_ferme = ? ORDER BY date_depense DESC")) {
            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture depenses de la ferme", e);
        }
        return list;
    }

    @Override
    public List<Depense> findByPeriod(LocalDate dateDebut, LocalDate dateFin) {
        List<Depense> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM DEPENSE WHERE date_depense BETWEEN ? AND ? ORDER BY date_depense DESC")) {
            ps.setDate(1, Date.valueOf(dateDebut));
            ps.setDate(2, Date.valueOf(dateFin));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture depenses par periode", e);
        }
        return list;
    }

    @Override
    public Depense save(Depense depense) {
        String sql = "INSERT INTO DEPENSE (id_ferme, id_demande, reference, categorie, description, "
                + "fournisseur, montant, date_depense, mode_paiement, statut, motif_annulation, "
                + "annule_par, date_annulation, enregistre_par) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            fill(ps, depense);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    depense.setIdDepense(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur creation depense", e);
        }
        return depense;
    }

    @Override
    public List<Depense> findByDemandeId(Long idDemande) {
        List<Depense> list = new ArrayList<>();
        if (idDemande == null) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM DEPENSE WHERE id_demande = ? ORDER BY date_depense DESC")) {
            ps.setLong(1, idDemande);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture depenses par demande", e);
        }
        return list;
    }

    @Override
    public void update(Depense depense) {
        String sql = "UPDATE DEPENSE SET id_ferme = ?, id_demande = ?, reference = ?, categorie = ?, "
                + "description = ?, fournisseur = ?, montant = ?, date_depense = ?, mode_paiement = ?, "
                + "statut = ?, motif_annulation = ?, annule_par = ?, date_annulation = ?, "
                + "enregistre_par = ? WHERE id_depense = ?";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql)) {
            fill(ps, depense);
            ps.setLong(15, depense.getIdDepense());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur modification depense", e);
        }
    }

    private void fill(PreparedStatement ps, Depense d) throws SQLException {
        ps.setLong(1, d.getIdFerme());
        if (d.getIdDemande() != null) {
            ps.setLong(2, d.getIdDemande());
        } else {
            ps.setNull(2, Types.BIGINT);
        }
        ps.setString(3, d.getReference());
        ps.setString(4, d.getCategorie());
        ps.setString(5, d.getDescription());
        ps.setString(6, d.getFournisseur());
        ps.setBigDecimal(7, d.getMontant());
        ps.setDate(8, d.getDateDepense() == null ? null : Date.valueOf(d.getDateDepense()));
        ps.setString(9, d.getModePaiement());
        String statut = d.getStatut() == null ? "ENREGISTREE" : d.getStatut();
        ps.setString(10, statut);
        ps.setString(11, motifAnnulation(d, statut));
        if (d.getAnnulePar() != null) {
            ps.setLong(12, d.getAnnulePar());
        } else {
            ps.setNull(12, Types.BIGINT);
        }
        if (d.getDateAnnulation() != null) {
            ps.setObject(13, d.getDateAnnulation());
        } else {
            ps.setNull(13, Types.TIMESTAMP_WITH_TIMEZONE);
        }
        if (d.getEnregistrePar() != null) {
            ps.setLong(14, d.getEnregistrePar());
        } else {
            ps.setNull(14, Types.BIGINT);
        }
    }

    /**
     * La colonne {@code motif_annulation} est obligatoire lorsque le statut vaut
     * ANNULEE. Elle est alimentée uniquement par {@code motifAnnulation}, jamais
     * par {@code justificatif} (qui n'existe pas dans le schéma).
     */
    private static String motifAnnulation(Depense d, String statut) {
        if (!"ANNULEE".equals(statut)) {
            return null;
        }
        String motif = d.getMotifAnnulation();
        return motif == null || motif.isBlank() ? null : motif;
    }
}
