package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.JournalAction;
import com.orangia.security.AuthorizationService;
import com.orangia.security.RoleAccess.Permission;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;

/**
 * Service de consultation en lecture seule du journal d'audit.
 *
 * <p>Strictement réservé à l'Administrateur ({@link Permission#JOURNAL_AUDIT_CONSULTER}).
 * Ne propose aucune opération de modification ou de suppression.</p>
 */
public class AuditService {

    public static final int DEFAULT_LIMIT = 200;

    private final JournalActionDAO journalActionDAO;
    private final AuthorizationService authorizationService;

    public AuditService(JournalActionDAO journalActionDAO, AuthorizationService authorizationService) {
        if (journalActionDAO == null) {
            throw new IllegalArgumentException("JournalActionDAO obligatoire.");
        }
        if (authorizationService == null) {
            throw new IllegalArgumentException("AuthorizationService obligatoire.");
        }
        this.journalActionDAO = journalActionDAO;
        this.authorizationService = authorizationService;
    }

    /**
     * Recherche les entrées d'audit selon des critères combinables.
     *
     * <p>Convention de période : {@code [debut, fin[} ({@code debut} inclus, {@code fin} exclu).</p>
     */
    public List<JournalAction> rechercher(
            Long idUtilisateur,
            String module,
            String typeOperation,
            Long idOperation,
            Long idFerme,
            OffsetDateTime debut,
            OffsetDateTime fin,
            Integer limit
    ) {
        authorizationService.requirePermission(Permission.JOURNAL_AUDIT_CONSULTER);

        if (debut != null && fin != null && !debut.isBefore(fin)) {
            throw new BusinessException(
                    "La date de début de période doit être strictement antérieure à la date de fin.");
        }

        int effectiveLimit = (limit == null || limit <= 0) ? DEFAULT_LIMIT : limit;

        try {
            List<JournalAction> results = journalActionDAO.search(
                    idUtilisateur, module, typeOperation, idOperation, idFerme, debut, fin, effectiveLimit
            );
            return Collections.unmodifiableList(results);
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la consultation du journal d'audit.", e);
        }
    }
}
