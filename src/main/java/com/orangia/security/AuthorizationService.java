package com.orangia.security;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.security.RoleAccess.Permission;
import com.orangia.security.SessionManager.UserSession;

/**
 * Façade métier centralisée pour vérifier la session, le rôle, les permissions
 * et l'isolation des données par ferme pour les Responsables.
 */
public class AuthorizationService {

    public static final String STATUT_ACTIF = "ACTIF";

    private final SessionManager sessionManager;

    public AuthorizationService(SessionManager sessionManager) {
        if (sessionManager == null) {
            throw new IllegalArgumentException("SessionManager obligatoire.");
        }
        this.sessionManager = sessionManager;
    }

    /**
     * Vérifie qu'une session valide et active existe et la retourne.
     */
    public UserSession requireAuthenticated() {
        UserSession session = sessionManager.requireSession();
        if (!STATUT_ACTIF.equals(session.statut())) {
            throw new AuthorizationException("Ce compte n'est pas actif.");
        }
        if (session.role() == Role.RESPONSABLE && session.idFerme() == null) {
            throw new AuthorizationException(
                    "Session Responsable invalide : aucune ferme associée.");
        }
        return session;
    }

    public UserSession requireRole(Role... allowedRoles) {
        UserSession session = requireAuthenticated();
        AccessControl.requireRole(session.role(), allowedRoles);
        return session;
    }

    public UserSession requirePermission(Permission permission) {
        UserSession session = requireAuthenticated();
        AccessControl.requirePermission(session.role(), permission);
        return session;
    }

    public UserSession requireAdmin() {
        return requireRole(Role.ADMINISTRATEUR);
    }

    public boolean hasPermission(Permission permission) {
        return sessionManager.getCurrentSession()
                .filter(s -> STATUT_ACTIF.equals(s.statut()))
                .map(s -> AccessControl.hasPermission(s.role(), permission))
                .orElse(false);
    }

    /**
     * Retourne l'identifiant de ferme autorisé pour un Responsable à partir de sa session.
     * Refuse toute session Responsable sans ferme valide ou tout autre rôle.
     */
    public Long requireResponsableFermeId() {
        UserSession session = requireRole(Role.RESPONSABLE);
        if (session.idFerme() == null || session.idFerme() <= 0) {
            throw new AuthorizationException("Aucune ferme valide associée à ce Responsable.");
        }
        return session.idFerme();
    }

    /**
     * Résout l'identifiant de ferme applicable à l'utilisateur courant :
     * <ul>
     *     <li>Si l'utilisateur est {@link Role#RESPONSABLE}, ignore toute valeur
     *         fournie par l'interface si elle diffère et refuse tout accès à une
     *         autre ferme (retourne uniquement la ferme de la session).</li>
     *     <li>Pour les rôles globaux (ADMIN, RH, COMPTABLE), retourne
     *         {@code requestedFermeId} (qui peut être {@code null} pour une vue globale).</li>
     * </ul>
     */
    public Long resolveAuthorizedFermeId(Long requestedFermeId) {
        UserSession session = requireAuthenticated();
        if (session.role() == Role.RESPONSABLE) {
            Long sessionFermeId = requireResponsableFermeId();
            if (requestedFermeId != null && !sessionFermeId.equals(requestedFermeId)) {
                throw new AuthorizationException(
                        "Accès refusé : vous ne pouvez accéder qu'aux données de votre ferme.");
            }
            return sessionFermeId;
        }
        return requestedFermeId;
    }
}
