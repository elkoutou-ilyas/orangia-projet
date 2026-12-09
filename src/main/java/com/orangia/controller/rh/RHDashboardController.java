package com.orangia.controller.rh;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager;
import com.orangia.service.DashboardService;
import com.orangia.util.AlertUtil;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.ListView;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public class RHDashboardController extends BaseRH {

    @FXML
    private ListView<String> liste;

    private DashboardService dashboardService;
    private SessionManager sessionManager;

    /** Constructeur par défaut requis par FXMLLoader (si pas de ControllerFactory). */
    public RHDashboardController() {
        this.dashboardService = new DashboardService();
    }

    /** Constructeur recommandé avec ControllerFactory dans Main.java. */
    public RHDashboardController(DashboardService dashboardService, SessionManager sessionManager) {
        this.dashboardService = Objects.requireNonNull(dashboardService, "dashboardService obligatoire");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager obligatoire");
    }

    public void init(DashboardService service, SessionManager sessionManager) {
        this.dashboardService = Objects.requireNonNull(service, "dashboardService obligatoire");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager obligatoire");
        actualiser();
    }

    /** Compatibilité avec l'ancienne signature. */
    public void init(DashboardService service, Utilisateur utilisateur) {
        this.dashboardService = Objects.requireNonNull(service, "dashboardService obligatoire");
        this.acteur = utilisateur;
        actualiser();
    }

    @FXML
    private void initialize() {
        if (liste != null && (sessionManager != null || acteur != null)) {
            actualiser();
        }
    }

    @FXML
    private void actualiser() {
        if (dashboardService == null) {
            dashboardService = new DashboardService();
        }

        Utilisateur utilisateurRH;
        try {
            utilisateurRH = resoudreUtilisateurRH();
        } catch (RuntimeException ex) {
            AlertUtil.showError("Accès refusé", ex.getMessage());
            return;
        }

        liste.getItems().setAll("Chargement des indicateurs RH...");

        Task<List<String>> task = new Task<>() {
            @Override
            protected List<String> call() {
                Map<String, Object> indicateurs = dashboardService.obtenirDashboardRH(utilisateurRH);
                return indicateurs.entrySet().stream()
                        .map(e -> formatLibelle(e.getKey()) + " : " + Objects.toString(e.getValue(), "0"))
                        .toList();
            }
        };

        task.setOnSucceeded(e -> liste.getItems().setAll(task.getValue()));
        task.setOnFailed(e -> {
            Throwable err = task.getException();
            liste.getItems().setAll("Erreur lors du chargement des données.");
            AlertUtil.showError("Erreur RH", err != null ? err.getMessage() : "Erreur inconnue.");
        });

        Thread t = new Thread(task, "rh-dashboard-loader");
        t.setDaemon(true);
        t.start();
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