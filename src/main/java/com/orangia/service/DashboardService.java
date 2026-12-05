package com.orangia.service;

import com.orangia.dao.impl.DashboardDAOImpl;
import com.orangia.dao.interfaces.DashboardDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.util.Map;
import java.util.Objects;

/** Orchestration des KPI des vues dashboard (propriétaire : Membre 6). */
public class DashboardService {
    private final DashboardDAO dashboardDAO;

    public DashboardService() {
        this(new DashboardDAOImpl());
    }

    public DashboardService(DashboardDAO dashboardDAO) {
        this.dashboardDAO = Objects.requireNonNull(dashboardDAO, "dashboardDAO obligatoire");
    }

    public Map<String, Object> obtenirDashboardComptable(Utilisateur acteur) {
        exigerRole(acteur, Role.COMPTABLE);
        return dashboardDAO.findComptableDashboard();
    }

    public Map<String, Object> obtenirDashboardAdministrateur(Utilisateur acteur) {
        exigerRole(acteur, Role.ADMINISTRATEUR);
        return dashboardDAO.findAdminDashboard();
    }

    public Map<String, Object> obtenirDashboardRH(Utilisateur acteur) {
        exigerRole(acteur, Role.RH);
        return dashboardDAO.findRhDashboard();
    }

    private void exigerRole(Utilisateur u, Role role) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() != role)
            throw new AuthorizationException("Le tableau de bord est réservé au rôle " + role + ".");
    }
}
