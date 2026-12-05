package com.orangia.security;

import com.orangia.model.Role;
import com.orangia.security.RoleAccess.Permission;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RoleAccessTest {

    @Test
    @DisplayName("L'Administrateur possède les permissions d'administration exclusives")
    void should_grant_admin_permissions_when_role_is_administrateur() {
        Set<Permission> permissions = RoleAccess.getPermissions(Role.ADMINISTRATEUR);

        assertAll(
                () -> assertTrue(permissions.contains(Permission.UTILISATEURS_GERER)),
                () -> assertTrue(permissions.contains(Permission.ROLES_ATTRIBUER)),
                () -> assertTrue(permissions.contains(Permission.PARAMETRES_GERER)),
                () -> assertTrue(permissions.contains(Permission.JOURNAL_AUDIT_CONSULTER)),
                () -> assertTrue(permissions.contains(Permission.SAUVEGARDES_GERER)),
                () -> assertFalse(permissions.contains(Permission.DEPENSES_GERER)),
                () -> assertFalse(permissions.contains(Permission.OUVRIERS_GERER))
        );
    }

    @Test
    @DisplayName("Le Responsable n'accède jamais à l'administration ni à l'audit")
    void should_deny_admin_permissions_when_role_is_responsable() {
        Set<Permission> permissions = RoleAccess.getPermissions(Role.RESPONSABLE);

        assertAll(
                () -> assertFalse(permissions.contains(Permission.UTILISATEURS_GERER)),
                () -> assertFalse(permissions.contains(Permission.ROLES_ATTRIBUER)),
                () -> assertFalse(permissions.contains(Permission.PARAMETRES_GERER)),
                () -> assertFalse(permissions.contains(Permission.JOURNAL_AUDIT_CONSULTER)),
                () -> assertTrue(permissions.contains(Permission.RECOLTES_GERER)),
                () -> assertTrue(permissions.contains(Permission.PRESENCES_TRANSMETTRE))
        );
    }

    @Test
    @DisplayName("RH et Comptable ont des périmètres distincts et non administratifs")
    void should_keep_rh_and_comptable_scopes_distinct() {
        Set<Permission> rh = RoleAccess.getPermissions(Role.RH);
        Set<Permission> comptable = RoleAccess.getPermissions(Role.COMPTABLE);

        assertAll(
                () -> assertTrue(rh.contains(Permission.OUVRIERS_GERER)),
                () -> assertTrue(rh.contains(Permission.SALAIRES_GERER)),
                () -> assertFalse(rh.contains(Permission.PAIEMENTS_CLIENTS_GERER)),
                () -> assertTrue(comptable.contains(Permission.PAIEMENTS_CLIENTS_GERER)),
                () -> assertTrue(comptable.contains(Permission.DEPENSES_GERER)),
                () -> assertFalse(comptable.contains(Permission.OUVRIERS_GERER)),
                () -> assertFalse(rh.contains(Permission.UTILISATEURS_GERER)),
                () -> assertFalse(comptable.contains(Permission.UTILISATEURS_GERER))
        );
    }

    @Test
    @DisplayName("La matrice est non nulle, non modifiable et vide pour un rôle nul")
    void should_return_empty_unmodifiable_set_when_role_is_null() {
        Set<Permission> inconnu = RoleAccess.getPermissions(null);

        assertAll(
                () -> assertNotNull(inconnu),
                () -> assertTrue(inconnu.isEmpty()),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> permsAdmin().add(Permission.UTILISATEURS_GERER))
        );
    }

    private static Set<Permission> permsAdmin() {
        return RoleAccess.getPermissions(Role.ADMINISTRATEUR);
    }
}
