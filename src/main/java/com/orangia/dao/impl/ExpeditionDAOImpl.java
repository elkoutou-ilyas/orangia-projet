package com.orangia.dao.impl;

import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Expedition;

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
 * Implementation JDBC de {@link ExpeditionDAO} (tables EXPEDITION et
 * EXPEDITION_VERSION, voir 004_m5_production_expeditions.sql).
 *
 * <p>Regles portees par le DAO (donnees uniquement, pas de permissions) :</p>
 * <ul>
 *   <li>aucune suppression physique ;</li>
 *   <li>quand une expedition CONFIRMEE est modifiee ou annulee, la version
 *       confirmee est copiee dans EXPEDITION_VERSION (meme transaction) puis
 *       {@code numero_version} est incremente ;</li>
 *   <li>la verification des transitions de statut, des permissions et du stock
 *       reste dans ExpeditionService.</li>
 * </ul>
 */
public class ExpeditionDAOImpl extends BaseDAO implements ExpeditionDAO {

    private static final String STATUT_BROUILLON = "BROUILLON";
    private static final String STATUT_EN_ATTENTE = "EN_ATTENTE_CONFIRMATION";
    private static final String STATUT_REVISION = "REVISION_EN_ATTENTE";
    private static final String STATUT_CONFIRMEE = "CONFIRMEE";
    private static final String STATUT_ANNULEE = "ANNULEE";

    /** Colonnes communes a EXPEDITION et EXPEDITION_VERSION. */
    private static final String COLS =
            "id_expedition, id_ferme, id_client, reference, date_expedition, "
          + "quantite_kg, quantite_facturee, prix_unitaire, montant_total, statut, "
          + "motif_refus, confirme_par, motif_annulation, annule_par, date_annulation, "
          + "cree_par, date_creation, date_modification, numero_version, "
          + "id_document_bon_livraison, observation";

    private static final String SELECT_BASE = "SELECT " + COLS + " FROM EXPEDITION ";
    private static final String ORDER = " ORDER BY date_expedition DESC, id_expedition DESC";

    // ---------- lectures ----------

    @Override
    public Optional<Expedition> findById(Long idExpedition) {
        List<Expedition> list = query(SELECT_BASE + "WHERE id_expedition = ?", idExpedition);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Override
    public List<Expedition> findAll() {
        return query(SELECT_BASE + ORDER);
    }

    @Override
    public List<Expedition> findByFermeId(Long idFerme) {
        return query(SELECT_BASE + "WHERE id_ferme = ?" + ORDER, idFerme);
    }

    @Override
    public List<Expedition> findByClientId(Long idClient) {
        return query(SELECT_BASE + "WHERE id_client = ?" + ORDER, idClient);
    }

    @Override
    public List<Expedition> findByStatus(String statut) {
        return query(SELECT_BASE + "WHERE statut = ?" + ORDER, statut);
    }

    /** Expeditions a traiter par le Comptable : nouvelles et revisions. */
    @Override
    public List<Expedition> findPendingConfirmation() {
        return query(SELECT_BASE + "WHERE statut IN (?, ?) ORDER BY date_modification ASC, id_expedition ASC",
                STATUT_EN_ATTENTE, STATUT_REVISION);
    }

    @Override
    public List<Expedition> findVersionsByExpeditionId(Long idExpedition) {
        String sql = "SELECT " + COLS + " FROM EXPEDITION_VERSION WHERE id_expedition = ? "
                   + "UNION ALL "
                   + "SELECT " + COLS + " FROM EXPEDITION WHERE id_expedition = ? "
                   + "ORDER BY numero_version ASC";
        return query(sql, idExpedition, idExpedition);
    }

    // ---------- ecritures ----------

    @Override
    public Expedition save(Expedition e) {
        if (e == null || e.getIdFerme() == null || e.getIdClient() == null || e.getCreePar() == null) {
            throw new DatabaseException("Expedition invalide : ferme, client et createur obligatoires");
        }
        String sql = "INSERT INTO EXPEDITION (id_expedition, id_ferme, id_client, reference, "
                   + "date_expedition, quantite_kg, quantite_facturee, prix_unitaire, montant_total, "
                   + "statut, motif_refus, confirme_par, motif_annulation, annule_par, date_annulation, "
                   + "cree_par, numero_version, id_document_bon_livraison, observation) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?) "
                   + "RETURNING date_creation, date_modification";
        try (Connection cn = getConnection()) {
            long id = nextId(cn);
            String reference = e.getReference() != null
                    ? e.getReference()
                    : String.format("EXP-%d-%05d", LocalDate.now().getYear(), id);
            String statut = e.getStatut() != null ? e.getStatut() : STATUT_BROUILLON;

            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                int i = 1;
                ps.setLong(i++, id);
                ps.setLong(i++, e.getIdFerme());
                ps.setLong(i++, e.getIdClient());
                ps.setString(i++, reference);
                ps.setDate(i++, Date.valueOf(e.getDateExpedition()));
                ps.setBigDecimal(i++, e.getQuantiteKg());
                ps.setBigDecimal(i++, e.getQuantiteFacturee());
                ps.setBigDecimal(i++, e.getPrixUnitaire());
                ps.setBigDecimal(i++, e.getMontantTotal());
                ps.setString(i++, statut);
                ps.setString(i++, e.getMotifRefus());
                setLong(ps, i++, e.getConfirmePar());
                ps.setString(i++, e.getMotifAnnulation());
                setLong(ps, i++, e.getAnnulePar());
                ps.setObject(i++, e.getDateAnnulation(), Types.TIMESTAMP_WITH_TIMEZONE);
                ps.setLong(i++, e.getCreePar());
                setLong(ps, i++, e.getIdDocumentBonLivraison());
                ps.setString(i, e.getObservation());

                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    e.setDateCreation(rs.getObject("date_creation", OffsetDateTime.class));
                    e.setDateModification(rs.getObject("date_modification", OffsetDateTime.class));
                }
            }
            e.setIdExpedition(id);
            e.setReference(reference);
            e.setStatut(statut);
            e.setNumeroVersion(1);
            return e;
        } catch (SQLException ex) {
            throw new DatabaseException("Erreur lors de la creation de l'expedition", ex);
        }
    }

    @Override
    public void update(Expedition e) {
        if (e == null || e.getIdExpedition() == null) {
            throw new DatabaseException("Expedition invalide : identifiant obligatoire");
        }
        String sql = "UPDATE EXPEDITION SET id_client = ?, date_expedition = ?, quantite_kg = ?, "
                   + "quantite_facturee = ?, prix_unitaire = ?, montant_total = ?, statut = ?, "
                   + "motif_refus = ?, confirme_par = ?, motif_annulation = ?, annule_par = ?, "
                   + "date_annulation = ?, id_document_bon_livraison = ?, observation = ?, "
                   + "numero_version = ?, date_modification = CURRENT_TIMESTAMP "
                   + "WHERE id_expedition = ?";
        inTransaction(cn -> {
            Expedition current = lockById(cn, e.getIdExpedition());
            int version = current.getNumeroVersion();
            if (STATUT_CONFIRMEE.equals(current.getStatut())) {
                archiveCurrentVersion(cn, current.getIdExpedition());
                version++;
            }
            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                int i = 1;
                ps.setLong(i++, e.getIdClient());
                ps.setDate(i++, Date.valueOf(e.getDateExpedition()));
                ps.setBigDecimal(i++, e.getQuantiteKg());
                ps.setBigDecimal(i++, e.getQuantiteFacturee());
                ps.setBigDecimal(i++, e.getPrixUnitaire());
                ps.setBigDecimal(i++, e.getMontantTotal());
                ps.setString(i++, e.getStatut());
                ps.setString(i++, e.getMotifRefus());
                setLong(ps, i++, e.getConfirmePar());
                ps.setString(i++, e.getMotifAnnulation());
                setLong(ps, i++, e.getAnnulePar());
                ps.setObject(i++, e.getDateAnnulation(), Types.TIMESTAMP_WITH_TIMEZONE);
                setLong(ps, i++, e.getIdDocumentBonLivraison());
                ps.setString(i++, e.getObservation());
                ps.setInt(i++, version);
                ps.setLong(i, e.getIdExpedition());
                ps.executeUpdate();
            }
            e.setNumeroVersion(version);
        }, "Erreur lors de la modification de l'expedition " + e.getIdExpedition());
    }

    /**
     * Annulation logique : statut ANNULEE + date d'annulation. Le motif et
     * l'auteur sont portes par {@link #update(Expedition)} (le service les
     * renseigne avant). Les paiements ne sont jamais touches.
     */
    @Override
    public void cancel(Long idExpedition) {
        inTransaction(cn -> {
            Expedition current = lockById(cn, idExpedition);
            if (STATUT_ANNULEE.equals(current.getStatut())) {
                throw new DatabaseException("Expedition deja annulee : " + idExpedition);
            }
            int version = current.getNumeroVersion();
            if (STATUT_CONFIRMEE.equals(current.getStatut())) {
                archiveCurrentVersion(cn, idExpedition);
                version++;
            }
            try (PreparedStatement ps = cn.prepareStatement(
                    "UPDATE EXPEDITION SET statut = ?, date_annulation = CURRENT_TIMESTAMP, "
                  + "numero_version = ?, date_modification = CURRENT_TIMESTAMP "
                  + "WHERE id_expedition = ?")) {
                ps.setString(1, STATUT_ANNULEE);
                ps.setInt(2, version);
                ps.setLong(3, idExpedition);
                ps.executeUpdate();
            }
        }, "Erreur lors de l'annulation de l'expedition " + idExpedition);
    }

    // ---------- helpers transactionnels ----------

    @FunctionalInterface
    private interface TxWork {
        void run(Connection cn) throws SQLException;
    }

    private void inTransaction(TxWork work, String errorMessage) {
        try (Connection cn = getConnection()) {
            cn.setAutoCommit(false);
            try {
                work.run(cn);
                cn.commit();
            } catch (SQLException | RuntimeException ex) {
                cn.rollback();
                throw ex;
            } finally {
                cn.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new DatabaseException(errorMessage, ex);
        }
    }

    /** Verrouille la ligne (FOR UPDATE) pour eviter deux modifications simultanees. */
    private Expedition lockById(Connection cn, Long id) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                SELECT_BASE + "WHERE id_expedition = ? FOR UPDATE")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DatabaseException("Expedition introuvable : " + id);
                }
                return map(rs);
            }
        }
    }

    /** Copie l'etat courant de l'expedition dans EXPEDITION_VERSION. */
    private void archiveCurrentVersion(Connection cn, Long id) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "INSERT INTO EXPEDITION_VERSION (" + COLS + ") "
              + "SELECT " + COLS + " FROM EXPEDITION WHERE id_expedition = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    // ---------- helpers generiques ----------

    private long nextId(Connection cn) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "SELECT nextval(pg_get_serial_sequence('expedition', 'id_expedition'))");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static void setLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIGINT);
        } else {
            ps.setLong(index, value);
        }
    }

    private static Long getLong(ResultSet rs, String column) throws SQLException {
        long v = rs.getLong(column);
        return rs.wasNull() ? null : v;
    }

    private List<Expedition> query(String sql, Object... params) {
        List<Expedition> result = new ArrayList<>();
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
        } catch (SQLException ex) {
            throw new DatabaseException("Erreur lors de la lecture des expeditions", ex);
        }
        return result;
    }

    private Expedition map(ResultSet rs) throws SQLException {
        Date d = rs.getDate("date_expedition");
        return new Expedition(
                rs.getLong("id_expedition"),
                rs.getLong("id_ferme"),
                rs.getLong("id_client"),
                rs.getString("reference"),
                d != null ? d.toLocalDate() : null,
                rs.getBigDecimal("quantite_kg"),
                rs.getBigDecimal("quantite_facturee"),
                rs.getBigDecimal("prix_unitaire"),
                rs.getBigDecimal("montant_total"),
                rs.getString("statut"),
                rs.getString("motif_refus"),
                getLong(rs, "confirme_par"),
                rs.getString("motif_annulation"),
                getLong(rs, "annule_par"),
                rs.getObject("date_annulation", OffsetDateTime.class),
                getLong(rs, "cree_par"),
                rs.getObject("date_creation", OffsetDateTime.class),
                rs.getObject("date_modification", OffsetDateTime.class),
                rs.getInt("numero_version"),
                getLong(rs, "id_document_bon_livraison"),
                rs.getString("observation"));
    }
}
