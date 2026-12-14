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
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Implementation JDBC de {@link ExpeditionDAO} (table EXPEDITION).
 *
 * <p>Le versioning est porte par la table EXPEDITION elle-meme au moyen des
 * colonnes reelles {@code version}, {@code is_current} et
 * {@code id_version_precedente} : l'historique est conserve dans la meme table,
 * une seule ligne etant marquee courante par reference. Il n'existe pas de
 * table EXPEDITION_VERSION dans le schema de reference.</p>
 *
 * <p>Regles portees par le DAO (donnees uniquement, pas de permissions) :</p>
 * <ul>
 *   <li>aucune suppression physique ;</li>
 *   <li>les lectures de listes ne retournent que les versions courantes
 *       ({@code is_current = TRUE}) ;</li>
 *   <li>quand une expedition CONFIRMEE est modifiee ou annulee, un instantane
 *       de la version courante est conserve (meme transaction) puis
 *       {@code version} est incremente ;</li>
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

    /**
     * Colonnes reelles de EXPEDITION. Les colonnes historiques
     * motif_annulation, annule_par, date_annulation, numero_version et
     * id_document_bon_livraison n'existent pas dans le schema de reference.
     */
    private static final String COLS =
            "id_expedition, id_ferme, id_client, reference, date_expedition, "
          + "quantite_kg, quantite_facturee, prix_unitaire, montant_total, statut, "
          + "motif_refus, confirme_par, cree_par, observation, version, is_current, "
          + "id_version_precedente, date_creation, date_modification";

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
        return query(SELECT_BASE + "WHERE is_current = TRUE" + ORDER);
    }

    @Override
    public List<Expedition> findByFermeId(Long idFerme) {
        return query(SELECT_BASE + "WHERE is_current = TRUE AND id_ferme = ?" + ORDER, idFerme);
    }

    @Override
    public List<Expedition> findByClientId(Long idClient) {
        return query(SELECT_BASE + "WHERE is_current = TRUE AND id_client = ?" + ORDER, idClient);
    }

    @Override
    public List<Expedition> findByStatus(String statut) {
        return query(SELECT_BASE + "WHERE is_current = TRUE AND statut = ?" + ORDER, statut);
    }

    /** Expeditions a traiter par le Comptable : nouvelles et revisions. */
    @Override
    public List<Expedition> findPendingConfirmation() {
        return query(SELECT_BASE
                        + "WHERE is_current = TRUE AND statut IN (?, ?) "
                        + "ORDER BY date_modification ASC, id_expedition ASC",
                STATUT_EN_ATTENTE, STATUT_REVISION);
    }

    /**
     * Retourne la version courante et les versions historiques en suivant la
     * chaine d'auto-reference {@code id_version_precedente}.
     */
    @Override
    public List<Expedition> findVersionsByExpeditionId(Long idExpedition) {
        List<Expedition> versions = new ArrayList<>();
        if (idExpedition == null) {
            return versions;
        }
        try (Connection cn = getConnection()) {
            Long currentId = idExpedition;
            while (currentId != null) {
                Expedition version = findById(cn, currentId);
                if (version == null) {
                    break;
                }
                versions.add(version);
                currentId = findIdVersionPrecedente(cn, currentId);
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Erreur lors de la lecture des versions d'expedition", ex);
        }
        versions.sort(Comparator.comparingInt(Expedition::getNumeroVersion));
        return versions;
    }

    // ---------- ecritures ----------

    @Override
    public Expedition save(Expedition e) {
        if (e == null || e.getIdFerme() == null || e.getIdClient() == null || e.getCreePar() == null) {
            throw new DatabaseException("Expedition invalide : ferme, client et createur obligatoires");
        }
        String sql = "INSERT INTO EXPEDITION (id_expedition, id_ferme, id_client, reference, "
                   + "date_expedition, quantite_kg, quantite_facturee, prix_unitaire, montant_total, "
                   + "statut, motif_refus, confirme_par, cree_par, observation, version, is_current) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, TRUE) "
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
                ps.setLong(i++, e.getCreePar());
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
                   + "motif_refus = ?, confirme_par = ?, observation = ?, version = ?, "
                   + "id_version_precedente = ?, date_modification = CURRENT_TIMESTAMP "
                   + "WHERE id_expedition = ?";
        inTransaction(cn -> {
            Expedition current = lockById(cn, e.getIdExpedition());
            int version = current.getNumeroVersion();
            Long idVersionPrecedente = findIdVersionPrecedente(cn, current.getIdExpedition());
            if (STATUT_CONFIRMEE.equals(current.getStatut())) {
                idVersionPrecedente = archiveCurrentVersion(cn, current);
                version++;
            }
            String statut = e.getStatut();
            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                int i = 1;
                ps.setLong(i++, e.getIdClient());
                ps.setDate(i++, Date.valueOf(e.getDateExpedition()));
                ps.setBigDecimal(i++, e.getQuantiteKg());
                ps.setBigDecimal(i++, e.getQuantiteFacturee());
                ps.setBigDecimal(i++, e.getPrixUnitaire());
                ps.setBigDecimal(i++, e.getMontantTotal());
                ps.setString(i++, statut);
                ps.setString(i++, e.getMotifRefus());
                setLong(ps, i++, e.getConfirmePar());
                ps.setString(i++, e.getObservation());
                ps.setInt(i++, version);
                setLong(ps, i++, idVersionPrecedente);
                ps.setLong(i, e.getIdExpedition());
                ps.executeUpdate();
            }
            e.setNumeroVersion(version);
        }, "Erreur lors de la modification de l'expedition " + e.getIdExpedition());
    }

    @Override
    public void updateBillingAtomically(Expedition e, Consumer<ExpeditionDAO.FinancialState> validator) {
        if (e == null || e.getIdExpedition() == null) throw new DatabaseException("Expedition invalide : identifiant obligatoire");
        String lockSql = "SELECT statut FROM EXPEDITION WHERE id_expedition = ? FOR UPDATE";
        try (Connection cn = getConnection()) {
            boolean autoCommit = cn.getAutoCommit();
            cn.setAutoCommit(false);
            Throwable failure = null;
            try {
                try (PreparedStatement ps = cn.prepareStatement(lockSql)) {
                    ps.setLong(1, e.getIdExpedition());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new DatabaseException("Expedition introuvable : " + e.getIdExpedition());
                        try (PreparedStatement balance = cn.prepareStatement("SELECT COALESCE(SUM(CASE WHEN type_operation IN ('REMBOURSEMENT','ANNULATION_FINANCIERE') THEN -montant ELSE montant END),0) AS net_paye FROM PAIEMENT_EXPEDITION WHERE id_expedition = ?")) {
                            balance.setLong(1, e.getIdExpedition());
                            try (ResultSet amount = balance.executeQuery()) {
                                amount.next();
                                validator.accept(new ExpeditionDAO.FinancialState(amount.getBigDecimal("net_paye"), rs.getString("statut")));
                            }
                        }
                    }
                }
                try (PreparedStatement ps = cn.prepareStatement("UPDATE EXPEDITION SET quantite_facturee=?, prix_unitaire=?, montant_total=?, date_modification=CURRENT_TIMESTAMP WHERE id_expedition=?")) {
                    ps.setBigDecimal(1, e.getQuantiteFacturee()); ps.setBigDecimal(2, e.getPrixUnitaire());
                    ps.setBigDecimal(3, e.getMontantTotal()); ps.setLong(4, e.getIdExpedition());
                    if (ps.executeUpdate() != 1) throw new SQLException("Mise à jour de facturation sans ligne affectée.");
                }
                cn.commit();
            } catch (SQLException | RuntimeException ex) {
                failure = ex;
                try { cn.rollback(); } catch (SQLException rollback) { ex.addSuppressed(rollback); }
                throw ex;
            } finally {
                try { cn.setAutoCommit(autoCommit); }
                catch (SQLException restore) { if (failure != null) failure.addSuppressed(restore); else throw restore; }
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Erreur lors de l'enregistrement atomique de la facturation", ex);
        }
    }

    /**
     * Annulation logique : statut ANNULEE. Le schema ne possede pas de colonnes
     * dediees a l'annulation (motif_annulation, annule_par, date_annulation) ;
     * le motif d'annulation n'est donc pas persiste et motif_refus reste
     * reserve au refus. Les paiements ne sont jamais touches.
     */
    @Override
    public void cancel(Long idExpedition) {
        inTransaction(cn -> {
            Expedition current = lockById(cn, idExpedition);
            if (STATUT_ANNULEE.equals(current.getStatut())) {
                throw new DatabaseException("Expedition deja annulee : " + idExpedition);
            }
            int version = current.getNumeroVersion();
            Long idVersionPrecedente = findIdVersionPrecedente(cn, idExpedition);
            if (STATUT_CONFIRMEE.equals(current.getStatut())) {
                idVersionPrecedente = archiveCurrentVersion(cn, current);
                version++;
            }
            try (PreparedStatement ps = cn.prepareStatement(
                    "UPDATE EXPEDITION SET statut = ?, version = ?, id_version_precedente = ?, "
                  + "date_modification = CURRENT_TIMESTAMP "
                  + "WHERE id_expedition = ?")) {
                ps.setString(1, STATUT_ANNULEE);
                ps.setInt(2, version);
                setLong(ps, 3, idVersionPrecedente);
                ps.setLong(4, idExpedition);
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
            Throwable transactionFailure = null;
            try {
                work.run(cn);
                cn.commit();
            } catch (SQLException | RuntimeException ex) {
                transactionFailure = ex;
                try {
                    cn.rollback();
                } catch (SQLException rollbackFailure) {
                    ex.addSuppressed(rollbackFailure);
                }
                throw ex;
            } finally {
                try {
                    cn.setAutoCommit(true);
                } catch (SQLException restoreFailure) {
                    if (transactionFailure != null) {
                        transactionFailure.addSuppressed(restoreFailure);
                    } else {
                        throw restoreFailure;
                    }
                }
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

    /**
     * Conserve un instantane de la version courante dans EXPEDITION. La copie
     * n'est pas courante et recoit une reference unique (la contrainte UNIQUE
     * d'origine sur reference reste active) ; elle est reliee par
     * id_version_precedente.
     *
     * @return identifiant de l'instantane cree
     */
    private Long archiveCurrentVersion(Connection cn, Expedition current) throws SQLException {
        long archiveId = nextId(cn);
        String base = current.getReference() != null ? current.getReference() : "EXP";
        String suffix = "-H" + archiveId;
        int maxBaseLength = 40 - suffix.length();
        if (base.length() > maxBaseLength) {
            base = base.substring(0, Math.max(0, maxBaseLength));
        }
        String archiveReference = base + suffix;

        String sql = "INSERT INTO EXPEDITION (id_expedition, id_ferme, id_client, reference, "
                   + "date_expedition, quantite_kg, quantite_facturee, prix_unitaire, montant_total, "
                   + "statut, motif_refus, confirme_par, cree_par, observation, version, is_current, "
                   + "id_version_precedente, date_creation, date_modification) "
                   + "SELECT ?, id_ferme, id_client, ?, date_expedition, quantite_kg, "
                   + "quantite_facturee, prix_unitaire, montant_total, statut, motif_refus, "
                   + "confirme_par, cree_par, observation, version, FALSE, id_version_precedente, "
                   + "date_creation, date_modification "
                   + "FROM EXPEDITION WHERE id_expedition = ?";
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setLong(1, archiveId);
            ps.setString(2, archiveReference);
            ps.setLong(3, current.getIdExpedition());
            ps.executeUpdate();
        }
        return archiveId;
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

    private Expedition findById(Connection cn, Long id) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                SELECT_BASE + "WHERE id_expedition = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    private Long findIdVersionPrecedente(Connection cn, Long id) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(
                "SELECT id_version_precedente FROM EXPEDITION WHERE id_expedition = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? getLong(rs, "id_version_precedente") : null;
            }
        }
    }

    /**
     * Le schema ne contient pas de colonne motif_annulation, annule_par ni
     * date_annulation. Le motif d'annulation n'est donc pas ecrit dans
     * {@code motif_refus}, qui reste reserve au motif de refus.
     */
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
        String statut = rs.getString("statut");
        String motifRefus = rs.getString("motif_refus");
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
                statut,
                motifRefus,
                getLong(rs, "confirme_par"),
                null,
                null,
                null,
                getLong(rs, "cree_par"),
                rs.getObject("date_creation", OffsetDateTime.class),
                rs.getObject("date_modification", OffsetDateTime.class),
                rs.getInt("version"),
                null,
                rs.getString("observation"));
    }
}
