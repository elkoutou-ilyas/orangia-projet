package com.orangia.controller.rh;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager;
import com.orangia.service.DashboardService;
import com.orangia.util.AlertUtil;
import com.orangia.util.DatabaseTaskRunner;
import javafx.fxml.FXML;
import javafx.scene.control.ListView;

import java.util.Map;
import java.util.Objects;

public class RHDashboardController extends BaseRH {

    @FXML
    private ListView<String> liste;

    private final DashboardService dashboardService;
    private final SessionManager sessionManager;

    /** Constructeur recommandé avec ControllerFactory dans Main.java. */
    public RHDashboardController(DashboardService dashboardService, SessionManager sessionManager,
                                 DatabaseTaskRunner taskRunner) {
        this.dashboardService = Objects.requireNonNull(dashboardService, "dashboardService obligatoire");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager obligatoire");
        this.taskRunner = Objects.requireNonNull(taskRunner, "taskRunner obligatoire");
    }

    @FXML
    private void initialize() {
        if (liste != null) {
            actualiser();
        }
    }

    @FXML
    private void actualiser() {
        Utilisateur utilisateurRH;
        try {
            utilisateurRH = resoudreUtilisateurRH();
        } catch (RuntimeException ex) {
            AlertUtil.showError("Accès refusé", ex.getMessage());
            return;
        }

        liste.getItems().setAll("Chargement des indicateurs RH...");
        executerEnArrierePlan(() -> dashboardService.obtenirDashboardRH(utilisateurRH).entrySet().stream()
                .map(e -> formatLibelle(e.getKey()) + " : " + Objects.toString(e.getValue(), "0")).toList(),
                lignes -> liste.getItems().setAll(lignes));
    }

    private Utilisateur resoudreUtilisateurRH() {
        if (sessionManager != null) {
            SessionManager.UserSession session = sessionManager.requireSession();
            if (session.role() != Role.RH) {
                throw new AuthorizationException("Accès réservé à l'Agent RH.");
            }
            Utilisateur u = new Utilisateur();
            u.setIdUtilisateur(session.idUtilisateur());
            u.setRole(session.role());
            u.setIdFerme(session.idFerme());
            u.setIdentifiant(session.identifiant());
            u.setNom(session.nom());
            u.setPrenom(session.prenom());
            u.setStatut(session.statut());
            return u;
        }
        if (acteur == null || acteur.getRole() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return acteur;
    }

    private String formatLibelle(String cle) {
        if (cle == null || cle.isBlank()) {
            return "";
        }
        String propre = cle.replace('_', ' ').trim();
        return Character.toUpperCase(propre.charAt(0)) + propre.substring(1);
    }
}
