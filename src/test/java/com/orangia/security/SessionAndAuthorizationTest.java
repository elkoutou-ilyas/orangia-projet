package com.orangia.security;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.RoleAccess.Permission;
import com.orangia.security.SessionManager.UserSession;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class SessionAndAuthorizationTest {

    @Test
    void sessionLifecycleShouldStoreNoSecretsAndInvalidateCleanly() {
        SessionManager manager = new SessionManager();
        assertFalse(manager.isAuthenticated());
        assertThrows(AuthenticationException.class, manager::requireSession);

        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(10L);
        u.setIdentifiant("resp.agadir");
        u.setRole(Role.RESPONSABLE);
        u.setIdFerme(3L);
        u.setStatut("ACTIF");
        u.setMotDePasseHash("SUPER_SECRET_HASH");
        u.setCodeAccesHash("SUPER_SECRET_ADMIN_HASH");
        u.setNom("Alami");
        u.setPrenom("Karim");

        UserSession session = manager.openSession(u, OffsetDateTime.now());
        assertTrue(manager.isAuthenticated());
        assertEquals(10L, session.idUtilisateur());
        assertEquals(3L, session.idFerme());
        assertFalse(session.toString().contains("SUPER_SECRET_HASH"));
        assertFalse(session.toString().contains("SUPER_SECRET_ADMIN_HASH"));

        manager.invalidate();
        assertFalse(manager.isAuthenticated());
        assertThrows(AuthenticationException.class, manager::requireSession);
    }

    @Test
    void rolePermissionsShouldMatchOfficialMatrix() {
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.UTILISATEURS_GERER));
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.PARAMETRES_GERER));
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.JOURNAL_AUDIT_CONSULTER));
        assertFalse(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.EXPEDITIONS_CONFIRMER));
        // Supervision en lecture seule (S) des modules RH sans droit d'écriture implicite.
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.AFFECTATIONS_CONSULTER));
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.TARIFS_CONSULTER));
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.PRESENCES_CONSULTER));
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.CORRECTIONS_CONSULTER));
        assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.PAIEMENTS_SALAIRES_CONSULTER));
        assertFalse(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.AFFECTATIONS_GERER));
        assertFalse(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.TARIFS_GERER));
        assertFalse(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.PRESENCES_TRAITER));

        assertFalse(AccessControl.hasPermission(Role.RESPONSABLE, Permission.UTILISATEURS_GERER));
        assertFalse(AccessControl.hasPermission(Role.RESPONSABLE, Permission.PARAMETRES_GERER));
        assertFalse(AccessControl.hasPermission(Role.RESPONSABLE, Permission.JOURNAL_AUDIT_CONSULTER));
        assertFalse(AccessControl.hasPermission(Role.RESPONSABLE, Permission.EXPEDITIONS_CONFIRMER));
        assertTrue(AccessControl.hasPermission(Role.RESPONSABLE, Permission.RECOLTES_GERER));

        assertFalse(AccessControl.hasPermission(Role.RH, Permission.UTILISATEURS_GERER));
        assertFalse(AccessControl.hasPermission(Role.RH, Permission.PARAMETRES_GERER));
        assertFalse(AccessControl.hasPermission(Role.RH, Permission.JOURNAL_AUDIT_CONSULTER));
        assertTrue(AccessControl.hasPermission(Role.RH, Permission.SALAIRES_GERER));

        assertFalse(AccessControl.hasPermission(Role.COMPTABLE, Permission.UTILISATEURS_GERER));
        assertFalse(AccessControl.hasPermission(Role.COMPTABLE, Permission.PARAMETRES_GERER));
        assertFalse(AccessControl.hasPermission(Role.COMPTABLE, Permission.JOURNAL_AUDIT_CONSULTER));
        assertFalse(AccessControl.hasPermission(Role.COMPTABLE, Permission.RECOLTES_GERER));
        assertTrue(AccessControl.hasPermission(Role.COMPTABLE, Permission.EXPEDITIONS_CONFIRMER));
    }

    @Test
    void responsableIsolationShouldRejectMissingOrForeignFarm() {
        SessionManager manager = new SessionManager();
        AuthorizationService authz = new AuthorizationService(manager);

        Utilisateur respSansFerme = new Utilisateur();
        respSansFerme.setIdUtilisateur(1L);
        respSansFerme.setIdentifiant("resp0");
        respSansFerme.setRole(Role.RESPONSABLE);
        respSansFerme.setIdFerme(null);
        respSansFerme.setStatut("ACTIF");
        manager.openSession(respSansFerme, OffsetDateTime.now());

        assertThrows(AuthorizationException.class, authz::requireAuthenticated);
        assertThrows(AuthorizationException.class, authz::requireResponsableFermeId);

        Utilisateur respFerme2 = new Utilisateur();
        respFerme2.setIdUtilisateur(2L);
        respFerme2.setIdentifiant("resp2");
        respFerme2.setRole(Role.RESPONSABLE);
        respFerme2.setIdFerme(2L);
        respFerme2.setStatut("ACTIF");
        manager.openSession(respFerme2, OffsetDateTime.now());

        assertEquals(2L, authz.resolveAuthorizedFermeId(null));
        assertEquals(2L, authz.resolveAuthorizedFermeId(2L));
        assertThrows(AuthorizationException.class, () -> authz.resolveAuthorizedFermeId(99L));
    }
}
