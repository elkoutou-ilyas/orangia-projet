package com.orangia.security;

import com.orangia.model.Role;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Définition statique des permissions par rôle, alignée sur
 * {@code docs/roles&permissions.md} (Version 3.0).
 */
public final class RoleAccess {

    public enum Permission {
        // Administration & Système
        UTILISATEURS_GERER,
        ROLES_ATTRIBUER,
        PARAMETRES_GERER,
        JOURNAL_AUDIT_CONSULTER,
        SAUVEGARDES_GERER,

        // Fermes & Parcelles
        FERMES_GERER,
        FERMES_CONSULTER,
        PARCELLES_GERER,
        PARCELLES_CONSULTER,

        // RH : Ouvriers, Affectations, Tarifs, Présences, Salaires
        OUVRIERS_GERER,
        OUVRIERS_CONSULTER,
        AFFECTATIONS_GERER,
        AFFECTATIONS_CONSULTER,
        TARIFS_GERER,
        TARIFS_CONSULTER,
        PRESENCES_TRANSMETTRE,
        PRESENCES_TRAITER,
        PRESENCES_CONSULTER,
        CORRECTIONS_DEMANDER,
        CORRECTIONS_TRAITER,
        CORRECTIONS_CONSULTER,
        SALAIRES_GERER,
        SALAIRES_CONSULTER,
        SALAIRES_AGREGE_CONSULTER,
        PAIEMENTS_SALAIRES_GERER,
        PAIEMENTS_SALAIRES_CONSULTER,

        // Production & Stock
        RECOLTES_GERER,
        RECOLTES_CONSULTER,
        STOCK_CONSULTER,

        // Clients & Expéditions
        CLIENTS_OPERATIONNEL_GERER,
        CLIENTS_FINANCIER_GERER,
        CLIENTS_CONSULTER,
        EXPEDITIONS_OPERATIONNEL_GERER,
        EXPEDITIONS_CONSULTER,
        EXPEDITIONS_CONFIRMER,
        EXPEDITIONS_FINANCIER_GERER,
        PAIEMENTS_CLIENTS_GERER,
        PAIEMENTS_CLIENTS_CONSULTER,

        // Dépenses
        DEPENSES_DEMANDER,
        DEPENSES_DEMANDES_VALIDER,
        DEPENSES_GERER,
        DEPENSES_CONSULTER,

        // Transverses & Rapports
        DOCUMENTS_GERER,
        DOCUMENTS_CONSULTER,
        NOTIFICATIONS_PERSONNELLES,
        NOTIFICATIONS_CONSULTER,
        RAPPORTS_OPERATIONNELS_GERER,
        RAPPORTS_OPERATIONNELS_CONSULTER,
        RAPPORTS_RH_GERER,
        RAPPORTS_RH_CONSULTER,
        RAPPORTS_RH_AGREGE_CONSULTER,
        RAPPORTS_FINANCIERS_GERER,
        RAPPORTS_FINANCIERS_CONSULTER
    }

    private static final Map<Role, Set<Permission>> PERMISSIONS_PAR_ROLE;

    static {
        EnumMap<Role, Set<Permission>> map = new EnumMap<>(Role.class);

        map.put(Role.ADMINISTRATEUR, Collections.unmodifiableSet(EnumSet.of(
                Permission.UTILISATEURS_GERER,
                Permission.ROLES_ATTRIBUER,
                Permission.PARAMETRES_GERER,
                Permission.JOURNAL_AUDIT_CONSULTER,
                Permission.SAUVEGARDES_GERER,
                Permission.FERMES_GERER,
                Permission.FERMES_CONSULTER,
                Permission.PARCELLES_GERER,
                Permission.PARCELLES_CONSULTER,
                // Supervision globale en lecture seule
                Permission.OUVRIERS_CONSULTER,
                Permission.AFFECTATIONS_CONSULTER,
                Permission.TARIFS_CONSULTER,
                Permission.PRESENCES_CONSULTER,
                Permission.CORRECTIONS_CONSULTER,
                Permission.SALAIRES_CONSULTER,
                Permission.PAIEMENTS_SALAIRES_CONSULTER,
                Permission.RECOLTES_CONSULTER,
                Permission.STOCK_CONSULTER,
                Permission.CLIENTS_CONSULTER,
                Permission.EXPEDITIONS_CONSULTER,
                Permission.PAIEMENTS_CLIENTS_CONSULTER,
                Permission.DEPENSES_CONSULTER,
                Permission.DOCUMENTS_CONSULTER,
                Permission.NOTIFICATIONS_CONSULTER,
                Permission.RAPPORTS_OPERATIONNELS_CONSULTER,
                Permission.RAPPORTS_RH_CONSULTER,
                Permission.RAPPORTS_FINANCIERS_CONSULTER
        )));

        map.put(Role.RESPONSABLE, Collections.unmodifiableSet(EnumSet.of(
                Permission.FERMES_CONSULTER,
                Permission.PARCELLES_CONSULTER,
                Permission.OUVRIERS_CONSULTER,
                Permission.RECOLTES_GERER,
                Permission.RECOLTES_CONSULTER,
                Permission.STOCK_CONSULTER,
                Permission.CLIENTS_OPERATIONNEL_GERER,
                Permission.CLIENTS_CONSULTER,
                Permission.EXPEDITIONS_OPERATIONNEL_GERER,
                Permission.EXPEDITIONS_CONSULTER,
                Permission.PRESENCES_TRANSMETTRE,
                Permission.CORRECTIONS_DEMANDER,
                Permission.DEPENSES_DEMANDER,
                Permission.DOCUMENTS_GERER,
                Permission.NOTIFICATIONS_PERSONNELLES,
                Permission.RAPPORTS_OPERATIONNELS_GERER
        )));

        map.put(Role.RH, Collections.unmodifiableSet(EnumSet.of(
                Permission.FERMES_CONSULTER,
                Permission.PARCELLES_CONSULTER,
                Permission.OUVRIERS_GERER,
                Permission.OUVRIERS_CONSULTER,
                Permission.AFFECTATIONS_GERER,
                Permission.TARIFS_GERER,
                Permission.PRESENCES_TRAITER,
                Permission.CORRECTIONS_TRAITER,
                Permission.SALAIRES_GERER,
                Permission.SALAIRES_CONSULTER,
                Permission.PAIEMENTS_SALAIRES_GERER,
                Permission.DOCUMENTS_GERER,
                Permission.NOTIFICATIONS_PERSONNELLES,
                Permission.RAPPORTS_RH_GERER
        )));

        map.put(Role.COMPTABLE, Collections.unmodifiableSet(EnumSet.of(
                Permission.FERMES_CONSULTER,
                Permission.PARCELLES_CONSULTER,
                Permission.RECOLTES_CONSULTER,
                Permission.STOCK_CONSULTER,
                Permission.CLIENTS_OPERATIONNEL_GERER,
                Permission.CLIENTS_FINANCIER_GERER,
                Permission.CLIENTS_CONSULTER,
                Permission.EXPEDITIONS_CONSULTER,
                Permission.EXPEDITIONS_CONFIRMER,
                Permission.EXPEDITIONS_FINANCIER_GERER,
                Permission.PAIEMENTS_CLIENTS_GERER,
                Permission.PAIEMENTS_CLIENTS_CONSULTER,
                Permission.DEPENSES_DEMANDES_VALIDER,
                Permission.DEPENSES_GERER,
                Permission.DEPENSES_CONSULTER,
                Permission.SALAIRES_AGREGE_CONSULTER,
                Permission.DOCUMENTS_GERER,
                Permission.NOTIFICATIONS_PERSONNELLES,
                Permission.RAPPORTS_OPERATIONNELS_CONSULTER,
                Permission.RAPPORTS_RH_AGREGE_CONSULTER,
                Permission.RAPPORTS_FINANCIERS_GERER
        )));

        PERMISSIONS_PAR_ROLE = Collections.unmodifiableMap(map);
    }

    private RoleAccess() {
    }

    public static Set<Permission> getPermissions(Role role) {
        if (role == null) {
            return Collections.emptySet();
        }
        return PERMISSIONS_PAR_ROLE.getOrDefault(role, Collections.emptySet());
    }
}
