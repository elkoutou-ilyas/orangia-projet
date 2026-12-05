package com.orangia.security;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.RoleAccess.Permission;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AuthorizationServiceTest {

    private final SessionManager sessionManager = new SessionManager();
    private final AuthorizationService authorization = new AuthorizationService(sessionManager);

    private void open(Role role, Long idFerme, String statut) {
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(100L + (role == null ? 0 : role.ordinal()));
        u.setIdentifiant("user." + (role == null ? "null" : role.name().toLowerCase()));
        u.setRole(role);
        u.setIdFerme(idFerme);
        u.setStatut(statut);
        u.setNom("Nom");
        u.setPrenom("Prenom");
        sessionManager.openSession(u, OffsetDateTime.now());
    }

    @Test
    @DisplayName("requireAuthenticated refuse l'absence de session")
    void should_throw_when_no_session() {
        assertAll(
                () -> assertThrows(AuthenticationException.class, authorization::requireAuthenticated),
                () -> assertThrows(AuthenticationException.class, authorization::requireAdmin),
                () -> assertFalse(authorization.hasPermission(Permission.UTILISATEURS_GERER))
        );
    }

    @Test
    @DisplayName("requireAuthenticated refuse un compte non ACTIF")
    void should_throw_when_account_is_not_active() {
        open(Role.RH, null, "DESACTIVE");

        AuthorizationException ex = assertThrows(AuthorizationException.class,
                authorization::requireAuthenticated);

        assertTrue(ex.getMessage().contains("actif"));
        assertFalse(authorization.hasPermission(Permission.OUVRIERS_GERER));
    }

    @Test
    @DisplayName("Une session Responsable sans ferme est invalide")
    void should_throw_when_responsable_has_no_farm() {
        open(Role.RESPONSABLE, null, "ACTIF");

        assertAll(
                () -> assertThrows(AuthorizationException.class, authorization::requireAuthenticated),
                () -> assertThrows(AuthorizationException.class, authorization::requireResponsableFermeId)
        );
    }

    @Test
    @DisplayName("requireAdmin n'autorise que le rôle Administrateur")
    void should_allow_only_admin_when_requiring_admin() {
        open(Role.ADMINISTRATEUR, null, "ACTIF");
        assertDoesNotThrow(authorization::requireAdmin);

        open(Role.RH, null, "ACTIF");
        assertThrows(AuthorizationException.class, authorization::requireAdmin);

        open(Role.RESPONSABLE, 7L, "ACTIF");
        assertThrows(AuthorizationException.class, authorization::requireAdmin);
    }

    @Test
    @DisplayName("requirePermission respecte les permissions du rôle connecté")
    void should_require_permission_for_current_role() {
        open(Role.RH, null, "ACTIF");
        assertDoesNotThrow(() -> authorization.requirePermission(Permission.OUVRIERS_GERER));
        assertThrows(AuthorizationException.class,
                () -> authorization.requirePermission(Permission.PARAMETRES_GERER));
        assertTrue(authorization.hasPermission(Permission.SALAIRES_GERER));
        assertFalse(authorization.hasPermission(Permission.JOURNAL_AUDIT_CONSULTER));
    }

    @Test
    @DisplayName("requireResponsableFermeId retourne la ferme de la session Responsable")
    void should_return_farm_when_session_is_responsable() {
        open(Role.RESPONSABLE, 42L, "ACTIF");

        assertEquals(42L, authorization.requireResponsableFermeId());
        assertThrows(AuthorizationException.class, () -> {
            open(Role.COMPTABLE, null, "ACTIF");
            authorization.requireResponsableFermeId();
        });
    }

    @Test
    @DisplayName("resolveAuthorizedFermeId isole le Responsable sur sa propre ferme")
    void should_resolve_farm_with_responsable_isolation() {
        open(Role.RESPONSABLE, 5L, "ACTIF");

        assertAll(
                () -> assertEquals(5L, authorization.resolveAuthorizedFermeId(null)),
                () -> assertEquals(5L, authorization.resolveAuthorizedFermeId(5L)),
                () -> assertThrows(AuthorizationException.class,
                        () -> authorization.resolveAuthorizedFermeId(6L))
        );
    }

    @Test
    @DisplayName("resolveAuthorizedFermeId laisse les rôles globaux choisir leur ferme")
    void should_return_requested_farm_when_role_is_global() {
        open(Role.RH, null, "ACTIF");
        assertEquals(9L, authorization.resolveAuthorizedFermeId(9L));
        assertNull(authorization.resolveAuthorizedFermeId(null));

        open(Role.COMPTABLE, null, "ACTIF");
        assertEquals(3L, authorization.resolveAuthorizedFermeId(3L));

        open(Role.ADMINISTRATEUR, null, "ACTIF");
        assertEquals(11L, authorization.resolveAuthorizedFermeId(11L));
    }
}
