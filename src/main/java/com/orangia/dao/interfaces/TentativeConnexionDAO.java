package com.orangia.dao.interfaces;

import com.orangia.model.TentativeConnexion;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Accès aux tentatives de connexion (table {@code TENTATIVE_CONNEXION}).
 */
public interface TentativeConnexionDAO {

    TentativeConnexion save(TentativeConnexion tentative) throws SQLException;

    /**
     * Enregistre une tentative sur une connexion transactionnelle partagée.
     * L'implémentation par défaut conserve la compatibilité avec les doubles de test.
     */
    default TentativeConnexion save(TentativeConnexion tentative, Connection connection)
            throws SQLException {
        return save(tentative);
    }

    /**
     * Retourne les tentatives récentes pour un identifiant depuis {@code depuis},
     * triées de la plus récente à la plus ancienne.
     */
    List<TentativeConnexion> findRecentByIdentifiant(String identifiant, OffsetDateTime depuis)
            throws SQLException;

    /**
     * Enregistre un marqueur de déblocage administratif (ou réinitialise le compteur
     * en insérant une entrée de déblocage) sans effacer l'historique.
     */
    void recordDeblocage(String identifiant, OffsetDateTime dateDeblocage) throws SQLException;

    /**
     * Enregistre un marqueur de déblocage sur une connexion transactionnelle partagée.
     */
    default void recordDeblocage(String identifiant, OffsetDateTime dateDeblocage, Connection connection)
            throws SQLException {
        recordDeblocage(identifiant, dateDeblocage);
    }
}
