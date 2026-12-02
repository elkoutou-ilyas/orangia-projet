package com.orangia.dao.impl;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.JournalAction;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Implémentation JDBC de {@link JournalActionDAO}.
 *
 * <p>Le journal est {@code append-only} : seules l'écriture et la consultation sont
 * exposées. Aucune méthode de modification ou de suppression n'est ajoutée.</p>
 *
 * <p>Sécurité : les requêtes de lecture ne sélectionnent jamais
 * {@code mot_de_passe_hash} ni {@code code_acces_hash}.</p>
 */
public class JournalActionDAOImpl extends BaseDAO implements JournalActionDAO {

    private static final int DEFAULT_SEARCH_LIMIT = 200;

    private static final String SELECT_JOURNAL =
            "SELECT j.id_action AS j_id_action, " +
            "j.id_utilisateur AS j_id_utilisateur, " +
            "j.id_ferme AS j_id_ferme, " +
            "j.action AS j_action, " +
            "j.module AS j_module, " +
            "j.type_operation AS j_type_operation, " +
            "j.id_operation AS j_id_operation, " +
            "j.description AS j_description, " +
            "j.date_action AS j_date_action, " +
            "j.anciennes_valeurs::text AS j_anciennes_valeurs, " +
            "j.nouvelles_valeurs::text AS j_nouvelles_valeurs, " +
            "j.resultat AS j_resultat, " +
            "j.motif AS j_motif, " +
            "j.identifiant_tente AS j_identifiant_tente, " +
            "u.id_utilisateur AS u_id_utilisateur, " +
            "r.nom_role AS r_nom_role, " +
            "u.id_ferme AS u_id_ferme, " +
            "u.identifiant AS u_identifiant, " +
            "u.nom AS u_nom, " +
            "u.prenom AS u_prenom, " +
            "u.statut AS u_statut " +
            "FROM JOURNAL_ACTION j " +
            "LEFT JOIN UTILISATEUR u ON u.id_utilisateur = j.id_utilisateur " +
            "LEFT JOIN ROLE r ON r.id_role = u.id_role ";

    private static final String TRI_HISTORIQUE =
            "ORDER BY j.date_action DESC, j.id_action DESC";

    private static final String FIND_ALL =
            SELECT_JOURNAL + TRI_HISTORIQUE;

    private static final String FIND_BY_UTILISATEUR =
            SELECT_JOURNAL + "WHERE j.id_utilisateur = ? " + TRI_HISTORIQUE;

    private static final String INSERT_JOURNAL_AVEC_DATE =
            "INSERT INTO JOURNAL_ACTION " +
            "(id_utilisateur, id_ferme, action, module, type_operation, id_operation, " +
            "description, date_action, anciennes_valeurs, nouvelles_valeurs, resultat, motif, identifiant_tente) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?) " +
            "RETURNING id_action";

    private static final String INSERT_JOURNAL_SANS_DATE =
            "INSERT INTO JOURNAL_ACTION " +
            "(id_utilisateur, id_ferme, action, module, type_operation, id_operation, " +
            "description, anciennes_valeurs, nouvelles_valeurs, resultat, motif, identifiant_tente) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?) " +
            "RETURNING id_action";

    @Override
    public JournalAction save(JournalAction journalAction) throws SQLException {
        try (Connection connexion = getConnection()) {
            return save(journalAction, connexion);
        }
    }

    @Override
    public JournalAction save(JournalAction journalAction, Connection connexion) throws SQLException {
        boolean avecDate = journalAction.getDateAction() != null;
        String sql = avecDate ? INSERT_JOURNAL_AVEC_DATE : INSERT_JOURNAL_SANS_DATE;

        try (PreparedStatement statement = connexion.prepareStatement(sql)) {
            binderValeurs(statement, journalAction, 1, avecDate);

            try (ResultSet resultat = statement.executeQuery()) {
                if (resultat.next()) {
                    journalAction.setIdAction(resultat.getLong("id_action"));
                }
            }
        }

        return journalAction;
    }

    @Override
    public List<JournalAction> findAll() throws SQLException {
        List<JournalAction> actions = new ArrayList<>();

        try (Connection connexion = getConnection();
             PreparedStatement statement = connexion.prepareStatement(FIND_ALL);
             ResultSet resultat = statement.executeQuery()) {

            while (resultat.next()) {
                actions.add(mapJournalAction(resultat));
            }
        }

        return actions;
    }

    @Override
    public List<JournalAction> findByUtilisateur(Long idUtilisateur) throws SQLException {
        List<JournalAction> actions = new ArrayList<>();

        try (Connection connexion = getConnection();
             PreparedStatement statement = connexion.prepareStatement(FIND_BY_UTILISATEUR)) {

            setNullableLong(statement, 1, idUtilisateur);

            try (ResultSet resultat = statement.executeQuery()) {
                while (resultat.next()) {
                    actions.add(mapJournalAction(resultat));
                }
            }
        }

        return actions;
    }

    @Override
    public List<JournalAction> findByDateRange(
            OffsetDateTime debut,
            OffsetDateTime fin
    ) throws SQLException {
        return search(null, null, null, null, null, debut, fin, Integer.MAX_VALUE);
    }

    @Override
    public List<JournalAction> search(
            Long idUtilisateur,
            String module,
            String typeOperation,
            Long idOperation,
            Long idFerme,
            OffsetDateTime debut,
            OffsetDateTime fin,
            int limit
    ) throws SQLException {

        StringBuilder sql = new StringBuilder(SELECT_JOURNAL);
        List<String> clauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (idUtilisateur != null) {
            clauses.add("j.id_utilisateur = ?");
            params.add(idUtilisateur);
        }
        if (module != null && !module.isBlank()) {
            clauses.add("j.module = ?");
            params.add(module.trim());
        }
        if (typeOperation != null && !typeOperation.isBlank()) {
            clauses.add("j.type_operation = ?");
            params.add(typeOperation.trim());
        }
        if (idOperation != null) {
            clauses.add("j.id_operation = ?");
            params.add(idOperation);
        }
        if (idFerme != null) {
            clauses.add("j.id_ferme = ?");
            params.add(idFerme);
        }
        if (debut != null) {
            clauses.add("j.date_action >= ?");
            params.add(debut);
        }
        if (fin != null) {
            clauses.add("j.date_action < ?");
            params.add(fin);
        }

        if (!clauses.isEmpty()) {
            sql.append("WHERE ").append(String.join(" AND ", clauses)).append(" ");
        }

        sql.append(TRI_HISTORIQUE);

        int effectiveLimit = limit <= 0 ? DEFAULT_SEARCH_LIMIT : limit;
        if (effectiveLimit < Integer.MAX_VALUE) {
            sql.append(" LIMIT ?");
            params.add(effectiveLimit);
        }

        List<JournalAction> actions = new ArrayList<>();
        try (Connection connexion = getConnection();
             PreparedStatement statement = connexion.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                Object val = params.get(i);
                int idx = i + 1;
                if (val instanceof Long l) {
                    statement.setLong(idx, l);
                } else if (val instanceof Integer n) {
                    statement.setInt(idx, n);
                } else if (val instanceof OffsetDateTime dt) {
                    statement.setObject(idx, dt);
                } else {
                    statement.setString(idx, val.toString());
                }
            }

            try (ResultSet resultat = statement.executeQuery()) {
                while (resultat.next()) {
                    actions.add(mapJournalAction(resultat));
                }
            }
        }

        return actions;
    }

    private static void binderValeurs(
            PreparedStatement statement,
            JournalAction journalAction,
            int positionDepart,
            boolean avecDate
    ) throws SQLException {

        int position = positionDepart;
        setNullableLong(statement, position++, idUtilisateur(journalAction.getUtilisateur()));
        setNullableLong(statement, position++, journalAction.getIdFerme());
        setNullableString(statement, position++, journalAction.getAction());
        setNullableString(statement, position++, journalAction.getModule());
        setNullableString(statement, position++, journalAction.getTypeOperation());
        setNullableLong(statement, position++, journalAction.getIdOperation());
        setNullableString(statement, position++, journalAction.getDescription());

        if (avecDate) {
            setNullableOffsetDateTime(statement, position++, journalAction.getDateAction());
        }

        setNullableString(statement, position++, journalAction.getAnciennesValeurs());
        setNullableString(statement, position++, journalAction.getNouvellesValeurs());
        setNullableString(statement, position++, journalAction.getResultat());
        setNullableString(statement, position++, journalAction.getMotif());
        setNullableString(statement, position, journalAction.getIdentifiantTente());
    }

    private static JournalAction mapJournalAction(ResultSet resultat) throws SQLException {
        JournalAction journalAction = new JournalAction();

        journalAction.setIdAction(resultat.getObject("j_id_action", Long.class));
        journalAction.setUtilisateur(mapUtilisateurSansSecrets(resultat, "u_"));
        journalAction.setAction(resultat.getString("j_action"));
        journalAction.setModule(resultat.getString("j_module"));
        journalAction.setTypeOperation(resultat.getString("j_type_operation"));
        journalAction.setIdOperation(resultat.getObject("j_id_operation", Long.class));
        journalAction.setIdFerme(resultat.getObject("j_id_ferme", Long.class));
        journalAction.setDateAction(
                resultat.getObject("j_date_action", OffsetDateTime.class)
        );
        journalAction.setDescription(resultat.getString("j_description"));
        journalAction.setAnciennesValeurs(resultat.getString("j_anciennes_valeurs"));
        journalAction.setNouvellesValeurs(resultat.getString("j_nouvelles_valeurs"));
        journalAction.setResultat(resultat.getString("j_resultat"));
        journalAction.setMotif(resultat.getString("j_motif"));
        journalAction.setIdentifiantTente(resultat.getString("j_identifiant_tente"));

        return journalAction;
    }

    private static Utilisateur mapUtilisateurSansSecrets(ResultSet resultat, String prefixe)
            throws SQLException {

        Long id = resultat.getObject(prefixe + "id_utilisateur", Long.class);
        if (id == null) {
            return null;
        }

        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(id);
        utilisateur.setRole(mapRole(resultat.getString("r_nom_role")));
        utilisateur.setIdFerme(resultat.getObject(prefixe + "id_ferme", Long.class));
        utilisateur.setIdentifiant(resultat.getString(prefixe + "identifiant"));
        utilisateur.setNom(resultat.getString(prefixe + "nom"));
        utilisateur.setPrenom(resultat.getString(prefixe + "prenom"));
        utilisateur.setStatut(resultat.getString(prefixe + "statut"));

        return utilisateur;
    }

    private static Role mapRole(String nomRole) {
        if (nomRole == null) {
            return null;
        }

        String normalise = nomRole.trim().toUpperCase(Locale.ROOT);
        if ("ADMIN".equals(normalise)) {
            return Role.ADMINISTRATEUR;
        }

        return Role.valueOf(normalise);
    }

    private static Long idUtilisateur(Utilisateur utilisateur) {
        return utilisateur == null ? null : utilisateur.getIdUtilisateur();
    }

    private static void setNullableLong(
            PreparedStatement statement,
            int index,
            Long valeur
    ) throws SQLException {
        if (valeur == null) {
            statement.setNull(index, Types.BIGINT);
        } else {
            statement.setLong(index, valeur);
        }
    }

    private static void setNullableString(
            PreparedStatement statement,
            int index,
            String valeur
    ) throws SQLException {
        if (valeur == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, valeur);
        }
    }

    private static void setNullableOffsetDateTime(
            PreparedStatement statement,
            int index,
            OffsetDateTime valeur
    ) throws SQLException {
        if (valeur == null) {
            statement.setNull(index, Types.TIMESTAMP_WITH_TIMEZONE);
        } else {
            statement.setObject(index, valeur);
        }
    }
}
