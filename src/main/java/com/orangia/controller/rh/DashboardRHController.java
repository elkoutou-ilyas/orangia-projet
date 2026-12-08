package com.orangia.controller.rh;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager;
import com.orangia.service.DashboardService;

import java.util.Map;
import java.util.Objects;

public class DashboardRHController {
    private final SessionManager sessionManager;
    private final DashboardService dashboardService;

    public DashboardRHController(DashboardService dashboardService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.dashboardService = Objects.requireNonNull(dashboardService);
    }

    public Map<String, Object> chargerIndicateurs() {
        return dashboardService.obtenirDashboardRH(currentUtilisateurRH());
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }

    private Utilisateur currentUtilisateurRH() {
        SessionManager.UserSession session = requireRH();
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(session.idUtilisateur());
        utilisateur.setRole(session.role());
        utilisateur.setIdFerme(session.idFerme());
        utilisateur.setIdentifiant(session.identifiant());
        utilisateur.setNom(session.nom());
        utilisateur.setPrenom(session.prenom());
        utilisateur.setStatut(session.statut());
        return utilisateur;
    }
}
