package com.orangia.dao.impl;

import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Parcelle;
import com.orangia.model.Recolte;
import com.orangia.model.Utilisateur;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implementation JDBC de {@link RecolteDAO} (table RECOLTE).
 * Aucune suppression physique : une recolte annulee reste dans l'historique.
 */
public class RecolteDAOImpl extends BaseDAO implements RecolteDAO {

    private static final String STATUT_ANNULEE = "ANNULEE";
    private static final String STATUT_DEFAUT = "ENREGISTREE";

    private static final String SELECT_BASE =
            "SELECT r.id_recolte, r.id_parcelle, r.reference, r.date_recolte, "
          + "       r.quantite_kg, r.qualite, r.statut, r.observation, "
          + "       r.motif_annulation, r.annule_par, r.date_annulation, r.cree_par, "
          + "       p.id_ferme, p.code_parcelle, p.nom_parcelle, p.superficie, "
          + "       p.variete_orange, p.nombre_arbres, p.annee_plantation, "
          + "       p.statut AS statut_parcelle "
          + "FROM RECOLTE r "
          + "JOIN PARCELLE p ON p.id_parcelle = r.id_parcelle ";

    private static final String ORDER = " ORDER BY r.date_recolte DESC, r.id_recolte DESC";

    @Override
    public Optional<Recolte> findById(Long idRecolte) {
        List<Recolte> list = query(SELECT_BASE + "WHERE r.id_recolte = ?", idRecolte);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Override
    public List<Recolte> findAll() {
        return query(SELECT_BASE + ORDER);
    }

    @Override
    public List<Recolte> findByFermeId(Long idFerme) {
        return query(SELECT_BASE + "WHERE p.id_ferme = ?" + ORDER, idFerme);
    }

    @Override
    public List<Recolte> findByParcelleId(Long idParcelle) {
        return query(SELECT_BASE + "WHERE r.id_parcelle = ?" + ORDER, idParcelle);
    }

    @Override
    public List<Recolte> findByPeriod(LocalDate dateDebut, LocalDate dateFin) {
        return query(SELECT_BASE + "WHERE r.date_recolte BETWEEN ? AND ?" + ORDER,
                Date.valueOf(dateDebut), Date.valueOf(dateFin));
    }

    @Override
    public Recolte save(Recolte recolte) {
        if (recolte == null || recolte.getParcelle() == null
                || recolte.getParcelle().getIdParcelle() == null) {
            throw new DatabaseException("Recolte invalide : parcelle obligatoire");
        }
        String sql = "INSERT INTO RECOLTE (id_recolte, id_parcelle, reference, date_recolte, "
                   + "quantite_kg, qualite, statut, observation, motif_annulation, cree_par) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection cn = getConnection()) {
            long id = nextId(cn);
            String reference = recolte.getReference() != null
                    ? recolte.getReference()
                    : String.format("REC-%d-%05d", LocalDate.now().getYear(), id);
            String statut = recolte.getStatut() != null ? recolte.getStatut() : STATUT_DEFAUT;

            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                ps.setLong(1, id);
                ps.setLong(2, recolte.getParcelle().getIdParcelle());
                ps.setString(3, reference);
                ps.setDate(4, Date.valueOf(recolte.getDateRecolte()));
                ps.setBigDecimal(5, recolte.getQuantiteKg());
                ps.setString(6, recolte.getQualite());
                ps.setString(7, statut);
                ps.setString(8, recolte.getObservation());
                ps.setString(9, recolte.getMotifAnnulation());
                if (recolte.getUtilisateurCreateur() != null
                        && recolte.getUtilisateurCreateur().getIdUtilisateur() != null) {
                    ps.setLong(10, recolte.getUtilisateurCreateur().getIdUtilisateur());
                } else {
                    ps.setNull(10, Types.BIGINT);
                }
                ps.executeUpdate();
            }
            recolte.setIdRecolte(id);
            recolte.setReference(reference);
            recolte.setStatut(statut);
            return recolte;
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de l'enregistrement de la recolte", e);
        }
    }

    @Override
    public void update(Recolte recolte) {
        if (recolte == null || recolte.getIdRecolte() == null) {
            throw new DatabaseException("Recolte invalide : identifiant obligatoire");
        }
        // La reference, le createur et le statut ne sont pas modifies ici.
        // L'annulation passe uniquement par cancel().
        String sql = "UPDATE RECOLTE SET id_parcelle = ?, date_recolte = ?, quantite_kg = ?, "
                   + "qualite = ?, observation = ? "
                   + "WHERE id_recolte = ? AND statut <> ?";
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setLong(1, recolte.getParcelle().getIdParcelle());
            ps.setDate(2, Date.valueOf(recolte.getDateRecolte()));
            ps.setBigDecimal(3, recolte.getQuantiteKg());
            ps.setString(4, recolte.getQualite());
            ps.setString(5, recolte.getObservation());
            ps.setLong(6, recolte.getIdRecolte());
            ps.setString(7, STATUT_ANNULEE);
            if (ps.executeUpdate() == 0) {
                throw new DatabaseException(
                        "Recolte introuvable ou deja annulee : " + recolte.getIdRecolte());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la modification de la recolte", e);
        }
    }

    @Override
    public void cancel(Long idRecolte, String motifAnnulation) {
        cancel(idRecolte, motifAnnulation, null);
    }

    @Override
    public void cancel(Long idRecolte, String motifAnnulation, Long annulePar) {
        // La contrainte chk_recolte_motif impose un motif non nul pour ANNULEE.
        if (motifAnnulation == null || motifAnnulation.isBlank()) {
            throw new DatabaseException("Motif d'annulation obligatoire");
        }
        String sql = "UPDATE RECOLTE SET statut = ?, motif_annulation = ?, annule_par = ?, "
                   + "date_annulation = CURRENT_TIMESTAMP "
                   + "WHERE id_recolte = ? AND statut <> ?";
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, STATUT_ANNULEE);
            ps.setString(2, motifAnnulation.trim());
            if (annulePar != null) {
                ps.setLong(3, annulePar);
            } else {
                ps.setNull(3, Types.BIGINT);
            }
            ps.setLong(4, idRecolte);
            ps.setString(5, STATUT_ANNULEE);
            if (ps.executeUpdate() == 0) {
                throw new DatabaseException(
                        "Recolte introuvable ou deja annulee : " + idRecolte);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de l'annulation de la recolte", e);
        }
    }

    // ---------- helpers ----------

    private long nextId(Connection cn) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "SELECT nextval(pg_get_serial_sequence('recolte', 'id_recolte'))");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private List<Recolte> query(String sql, Object... params) {
        List<Recolte> result = new ArrayList<>();
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture des recoltes", e);
        }
        return result;
    }

    private Recolte map(ResultSet rs) throws SQLException {
        Parcelle p = new Parcelle(
                rs.getLong("id_parcelle"),
                rs.getLong("id_ferme"),
                rs.getString("code_parcelle"),
                rs.getString("nom_parcelle"),
                rs.getBigDecimal("superficie"),
                rs.getString("variete_orange"),
                (Integer) rs.getObject("nombre_arbres"),
                (Integer) rs.getObject("annee_plantation"),
                rs.getString("statut_parcelle"));

        Utilisateur createur = null;
        long idCreateur = rs.getLong("cree_par");
        if (!rs.wasNull()) {
            createur = new Utilisateur();
            createur.setIdUtilisateur(idCreateur);
        }

        Date d = rs.getDate("date_recolte");
        Recolte recolte = new Recolte(
                rs.getLong("id_recolte"),
                p,
                rs.getString("reference"),
                d != null ? d.toLocalDate() : null,
                rs.getBigDecimal("quantite_kg"),
                rs.getString("qualite"),
                rs.getString("statut"),
                rs.getString("observation"),
                rs.getString("motif_annulation"),
                createur);
        recolte.setAnnulePar(rs.getObject("annule_par", Long.class));
        recolte.setDateAnnulation(rs.getObject("date_annulation", OffsetDateTime.class));
        return recolte;
    }
}
