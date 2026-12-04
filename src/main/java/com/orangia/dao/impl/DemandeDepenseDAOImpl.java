package com.orangia.dao.impl;

import com.orangia.database.BaseDAO;
import com.orangia.dao.interfaces.DemandeDepenseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.DemandeDepense;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implementation JDBC de {@link DemandeDepenseDAO} (table DEMANDE_DEPENSE).
 *
 * <p>Les colonnes {@code date_demande} et {@code date_decision} sont de type
 * TIMESTAMPTZ. Le modele expose des {@link LocalDate} : la conversion est faite
 * ici, a la frontiere JDBC, afin de ne pas modifier les appelants existants.</p>
 */
public class DemandeDepenseDAOImpl extends BaseDAO implements DemandeDepenseDAO {

    private static final String STATUT_REFUSEE = "REFUSEE";

    private DemandeDepense map(ResultSet rs) throws SQLException {
        DemandeDepense d = new DemandeDepense();
        d.setIdDemande(rs.getLong("id_demande"));
        d.setIdFerme(rs.getLong("id_ferme"));
        d.setReference(rs.getString("reference"));
        d.setSujet(rs.getString("sujet"));
        d.setCategorie(rs.getString("categorie"));
        d.setMontantEstime(rs.getBigDecimal("montant_estime"));
        d.setDescription(rs.getString("description"));
        d.setJustification(rs.getString("justification"));
        d.setDateDemande(getLocalDate(rs, "date_demande"));
        d.setDateDecision(getLocalDate(rs, "date_decision"));
        d.setStatut(rs.getString("statut"));
        d.setCreePar(rs.getLong("cree_par"));
        d.setTraiteePar((Long) rs.getObject("traitee_par"));
        d.setCommentaireComptable(rs.getString("commentaire_comptable"));
        d.setMotifRefus(rs.getString("motif_refus"));
        return d;
    }

    @Override
    public Optional<DemandeDepense> findById(Long id) {
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM DEMANDE_DEPENSE WHERE id_demande = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture demande de depense", e);
        }
    }

    @Override
    public List<DemandeDepense> findAll() {
        List<DemandeDepense> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM DEMANDE_DEPENSE ORDER BY id_demande DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture demandes de depenses", e);
        }
        return list;
    }

    @Override
    public List<DemandeDepense> findByFermeId(Long idFerme) {
        List<DemandeDepense> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM DEMANDE_DEPENSE WHERE id_ferme = ? ORDER BY id_demande DESC")) {
            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture demandes de la ferme", e);
        }
        return list;
    }

    @Override
    public List<DemandeDepense> findByStatut(String statut) {
        List<DemandeDepense> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM DEMANDE_DEPENSE WHERE statut = ? ORDER BY id_demande DESC")) {
            ps.setString(1, statut);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture demandes par statut", e);
        }
        return list;
    }

    @Override
    public List<DemandeDepense> findPending() {
        return findByStatut("EN_ATTENTE");
    }

    @Override
    public DemandeDepense save(DemandeDepense demande) {
        String sql = "INSERT INTO DEMANDE_DEPENSE (id_ferme, reference, sujet, categorie, montant_estime, "
                + "description, justification, statut, cree_par, traitee_par, commentaire_comptable, "
                + "motif_refus, date_demande, date_decision) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            fill(ps, demande, true);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    demande.setIdDemande(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur creation demande de depense", e);
        }
        return demande;
    }

    @Override
    public void update(DemandeDepense demande) {
        String sql = "UPDATE DEMANDE_DEPENSE SET id_ferme = ?, reference = ?, sujet = ?, categorie = ?, "
                + "montant_estime = ?, description = ?, justification = ?, statut = ?, cree_par = ?, "
                + "traitee_par = ?, commentaire_comptable = ?, motif_refus = ?, date_decision = ? "
                + "WHERE id_demande = ?";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql)) {
            fill(ps, demande, false);
            ps.setLong(14, demande.getIdDemande());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur modification demande de depense", e);
        }
    }

    private void fill(PreparedStatement ps, DemandeDepense d, boolean avecDateDemande)
            throws SQLException {
        ps.setLong(1, d.getIdFerme());
        ps.setString(2, d.getReference());
        ps.setString(3, d.getSujet());
        ps.setString(4, d.getCategorie());
        ps.setBigDecimal(5, d.getMontantEstime());
        ps.setString(6, d.getDescription());
        ps.setString(7, d.getJustification());
        String statut = d.getStatut() == null ? "EN_ATTENTE" : d.getStatut();
        ps.setString(8, statut);
        ps.setLong(9, d.getCreePar());
        if (d.getTraiteePar() != null) {
            ps.setLong(10, d.getTraiteePar());
        } else {
            ps.setNull(10, Types.BIGINT);
        }
        ps.setString(11, d.getCommentaireComptable());
        ps.setString(12, motifRefus(d, statut));
        if (avecDateDemande) {
            LocalDate dateDemande = d.getDateDemande() != null
                    ? d.getDateDemande() : LocalDate.now();
            setLocalDate(ps, 13, dateDemande);
            setNullableLocalDate(ps, 14, d.getDateDecision());
        } else {
            setNullableLocalDate(ps, 13, d.getDateDecision());
        }
    }

    /**
     * La contrainte SQL impose un {@code motif_refus} non nul lorsque le statut
     * vaut REFUSEE. Le service existant transmet ce motif via
     * {@code commentaireComptable} : il est utilise en repli.
     */
    private static String motifRefus(DemandeDepense d, String statut) {
        if (!STATUT_REFUSEE.equals(statut)) {
            return null;
        }
        if (d.getMotifRefus() != null && !d.getMotifRefus().isBlank()) {
            return d.getMotifRefus();
        }
        String commentaire = d.getCommentaireComptable();
        return commentaire == null || commentaire.isBlank() ? null : commentaire;
    }

    private static void setLocalDate(PreparedStatement ps, int index, LocalDate value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.TIMESTAMP_WITH_TIMEZONE);
        } else {
            ps.setObject(index, value.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(),
                    Types.TIMESTAMP_WITH_TIMEZONE);
        }
    }

    private static void setNullableLocalDate(PreparedStatement ps, int index, LocalDate value)
            throws SQLException {
        setLocalDate(ps, index, value);
    }

    private static LocalDate getLocalDate(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toLocalDate();
    }
}
