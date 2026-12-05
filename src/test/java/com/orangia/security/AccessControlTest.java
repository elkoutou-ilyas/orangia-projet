package com.orangia.security;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.security.RoleAccess.Permission;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AccessControlTest {

    @Test
    @DisplayName("hasPermission respecte la matrice statique des rôles")
    void should_apply_static_permission_matrix_when_checking_permission() {
        assertAll(
                () -> assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.UTILISATEURS_GERER)),
                () -> assertTrue(AccessControl.hasPermission(Role.ADMINISTRATEUR, Permission.JOURNAL_AUDIT_CONSULTER)),
                () -> assertTrue(AccessControl.hasPermission(Role.RH, Permission.OUVRIERS_GERER)),
                () -> assertTrue(AccessControl.hasPermission(Role.COMPTABLE, Permission.PAIEMENTS_CLIENTS_GERER)),
                () -> assertTrue(AccessControl.hasPermission(Role.RESPONSABLE, Permission.RECOLTES_GERER)),
                () -> assertFalse(AccessControl.hasPermission(Role.RESPONSABLE, Permission.UTILISATEURS_GERER)),
                () -> assertFalse(AccessControl.hasPermission(Role.RH, Permission.JOURNAL_AUDIT_CONSULTER)),
                () -> assertFalse(AccessControl.hasPermission(Role.COMPTABLE, Permission.OUVRIERS_GERER))
        );
    }

    @Test
    @DisplayName("requirePermission lève AuthorizationException si le rôle n'a pas la permission")
    void should_throw_when_role_lacks_permission() {
        assertDoesNotThrow(() ->
                AccessControl.requirePermission(Role.ADMINISTRATEUR, Permission.PARAMETRES_GERER));

        AuthorizationException ex = assertThrows(AuthorizationException.class,
                () -> AccessControl.requirePermission(Role.RESPONSABLE, Permission.PARAMETRES_GERER));
        assertTrue(ex.getMessage().contains("PARAMETRES_GERER"));
    }

    @Test
    @DisplayName("Un rôle ou une permission nul est refusé sans exception")
    void should_return_false_when_role_or_permission_is_null() {
        assertAll(
                () -> assertFalse(AccessControl.hasPermission(null, Permission.UTILISATEURS_GERER)),
                () -> assertFalse(AccessControl.hasPermission(Role.ADMINISTRATEUR, null)),
                () -> assertFalse(AccessControl.hasAnyRole(null, Role.ADMINISTRATEUR)),
                () -> assertFalse(AccessControl.hasAnyRole(Role.RH))
        );
    }

    @Test
    @DisplayName("hasAnyRole et requireRole vérifient l'appartenance à une liste de rôles")
    void should_check_role_membership() {
        assertAll(
                () -> assertTrue(AccessControl.hasAnyRole(Role.ADMINISTRATEUR, Role.ADMINISTRATEUR, Role.RH)),
                () -> assertTrue(AccessControl.hasAnyRole(Role.RH, Role.ADMINISTRATEUR, Role.RH)),
                () -> assertFalse(AccessControl.hasAnyRole(Role.COMPTABLE, Role.ADMINISTRATEUR, Role.RH))
        );

        assertDoesNotThrow(() -> AccessControl.requireRole(Role.RH, Role.RH, Role.COMPTABLE));
        assertThrows(AuthorizationException.class,
                () -> AccessControl.requireRole(Role.RESPONSABLE, Role.RH, Role.COMPTABLE));
    }
}
