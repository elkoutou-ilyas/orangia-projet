package com.orangia.dao.interfaces;

import com.orangia.model.JournalAction;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Accès en écriture et en lecture au journal d'audit ORANGIA.
 *
 * <p>Le journal est {@code append-only} : seules l'écriture et la consultation
 * sont exposées. Aucune méthode de modification ou de suppression n'est définie.</p>
 */
public interface JournalActionDAO {

    /**
     * Enregistre une nouvelle entrée dans le journal.
     */
    JournalAction save(JournalAction journalAction) throws SQLException;

    /**
     * Enregistre une nouvelle entrée dans le journal sur une connexion transactionnelle partagée.
     */
    default JournalAction save(JournalAction journalAction, Connection connection) throws SQLException {
        return save(journalAction);
    }

    /**
     * Retourne toutes les entrées du journal.
     */
    List<JournalAction> findAll() throws SQLException;

    /**
     * Recherche les entrées associées à un utilisateur.
     */
    List<JournalAction> findByUtilisateur(Long idUtilisateur) throws SQLException;

    /**
     * Recherche les entrées dont la date appartient à un intervalle semi-ouvert {@code [debut, fin[}.
     */
    List<JournalAction> findByDateRange(
            OffsetDateTime debut,
            OffsetDateTime fin
    ) throws SQLException;

    /**
     * Recherche multi-critères en lecture seule pour l'audit.
     *
     * @param idUtilisateur filtre utilisateur (nullable)
     * @param module        filtre module (nullable)
     * @param typeOperation filtre entité / type d'opération (nullable)
     * @param idOperation   filtre identifiant de l'entité (nullable)
     * @param idFerme       filtre ferme (nullable)
     * @param debut         borne inférieure incluse (nullable)
     * @param fin           borne supérieure exclue (nullable)
     * @param limit         nombre maximal de résultats ({@code <= 0} pour défaut)
     */
    List<JournalAction> search(
            Long idUtilisateur,
            String module,
            String typeOperation,
            Long idOperation,
            Long idFerme,
            OffsetDateTime debut,
            OffsetDateTime fin,
            int limit
    ) throws SQLException;
}
