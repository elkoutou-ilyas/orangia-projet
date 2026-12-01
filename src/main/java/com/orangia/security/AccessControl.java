package com.orangia.security;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.security.RoleAccess.Permission;

import java.util.Arrays;

/**
 * Fonctions pures de contrôle d'accès basées sur les rôles statiques.
 */
public final class AccessControl {

    private AccessControl() {
    }

    public static boolean hasPermission(Role role, Permission permission) {
        if (role == null || permission == null) {
            return false;
        }
        return RoleAccess.getPermissions(role).contains(permission);
    }

    public static void requirePermission(Role role, Permission permission) {
        if (!hasPermission(role, permission)) {
            throw new AuthorizationException(
                    "Action non autorisée pour ce rôle (" + permission + ").");
        }
    }

    public static boolean hasAnyRole(Role role, Role... allowedRoles) {
        if (role == null || allowedRoles == null || allowedRoles.length == 0) {
            return false;
        }
        return Arrays.asList(allowedRoles).contains(role);
    }

    public static void requireRole(Role role, Role... allowedRoles) {
        if (!hasAnyRole(role, allowedRoles)) {
            throw new AuthorizationException("Accès refusé : rôle insuffisant.");
        }
    }
}
