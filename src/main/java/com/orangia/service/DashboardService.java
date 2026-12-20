package com.orangia.service;

import com.orangia.dao.impl.DashboardDAOImpl;
import com.orangia.dao.impl.DashboardAnalyticsDAOImpl;
import com.orangia.dao.interfaces.DashboardDAO;
import com.orangia.dao.interfaces.DashboardAnalyticsDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.model.DashboardChartData;
import com.orangia.model.RHDashboardDetails;

import java.util.Map;
import java.util.Objects;

/** Orchestration des KPI des vues dashboard (propriétaire : Membre 6). */
public class DashboardService {
    private final DashboardDAO dashboardDAO;
    private final DashboardAnalyticsDAO analyticsDAO;

    public DashboardService() {
        this(new DashboardDAOImpl(), new DashboardAnalyticsDAOImpl());
    }

    public DashboardService(DashboardDAO dashboardDAO) {
        this(dashboardDAO, new DashboardAnalyticsDAOImpl());
    }

    public DashboardService(DashboardDAO dashboardDAO, DashboardAnalyticsDAO analyticsDAO) {
        this.dashboardDAO = Objects.requireNonNull(dashboardDAO, "dashboardDAO obligatoire");
        this.analyticsDAO = Objects.requireNonNull(analyticsDAO, "DashboardAnalyticsDAO obligatoire");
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

    public DashboardChartData obtenirGraphiques(Utilisateur acteur) {
        if (acteur == null || acteur.getRole() == null) {
            throw new AuthorizationException("Session requise pour consulter les graphiques.");
        }
        return switch (acteur.getRole()) {
            case ADMINISTRATEUR -> { exigerRole(acteur, Role.ADMINISTRATEUR); yield analyticsDAO.findAdminHistory(); }
            case RESPONSABLE -> {
                exigerRole(acteur, Role.RESPONSABLE);
                if (acteur.getIdFerme() == null) throw new AuthorizationException("Aucune ferme associée au responsable.");
                yield analyticsDAO.findResponsableHistory(acteur.getIdFerme());
            }
            case RH -> { exigerRole(acteur, Role.RH); yield analyticsDAO.findRhHistory(); }
            case COMPTABLE -> { exigerRole(acteur, Role.COMPTABLE); yield analyticsDAO.findComptableHistory(); }
        };
    }

    public RHDashboardDetails obtenirDetailsDashboardRH(Utilisateur acteur) {
        exigerRole(acteur, Role.RH);
        return analyticsDAO.findRhDashboardDetails();
    }

    public Map<String, Object> obtenirSnapshotAnalytique(Utilisateur acteur, Long farmId,
                                                         java.time.LocalDate debut, java.time.LocalDate fin) {
        if (acteur == null || acteur.getRole() == null) {
            throw new AuthorizationException("Session requise pour consulter les statistiques.");
        }
        Long effectiveFarm = acteur.getRole() == Role.RESPONSABLE ? acteur.getIdFerme() : farmId;
        String space = switch (acteur.getRole()) {
            case RH -> "RH";
            case ADMINISTRATEUR -> "ADMIN";
            case COMPTABLE -> "COMPTABLE";
            case RESPONSABLE -> "RESPONSABLE";
        };
        return analyticsDAO.findRichSnapshot(space, effectiveFarm, debut, fin);
    }

    private void exigerRole(Utilisateur u, Role role) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() != role)
            throw new AuthorizationException("Le tableau de bord est réservé au rôle " + role + ".");
    }
}
