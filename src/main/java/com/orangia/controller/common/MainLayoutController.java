package com.orangia.controller.common;

import com.orangia.controller.admin.AdminDashboardController;
import com.orangia.controller.admin.AuditController;
import com.orangia.controller.admin.ParametresController;
import com.orangia.controller.admin.ProfilController;
import com.orangia.controller.admin.UtilisateursController;
import com.orangia.controller.auth.WorkspaceSelectionController;
import com.orangia.model.Role;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuditService;
import com.orangia.service.AuthService;
import com.orangia.service.DashboardService;
import com.orangia.service.ParametreSystemeService;
import com.orangia.service.UtilisateurService;
import com.orangia.util.NavigationManager;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.Objects;

/**
 * Coquille applicative commune : barre latérale, barre supérieure, chargement
 * des écrans et déconnexion.
 *
 * <p>Le contrôleur ne contient aucune règle métier. Il délègue le chargement
 * des vues à {@link NavigationManager} et l'ensemble des traitements aux
 * services injectés. Les écrans enfants sont créés par une fabrique qui
 * injecte leurs dépendances avant l'appel à {@code initialize()}.</p>
 *
 * <p>Vue associée : {@code view/common/main-layout.fxml}.</p>
 */
public class MainLayoutController {

    @FXML
    private Label moduleTitleLabel;

    @FXML
    private Label moduleSubtitleLabel;

    @FXML
    private Label utilisateurLabel;

    @FXML
    private Label roleLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private StackPane contentArea;

    @FXML
    private VBox sidebarAdmin;

    @FXML
    private ToggleButton dashboardButton;

    @FXML
    private ToggleButton utilisateursButton;

    @FXML
    private ToggleButton parametresButton;

    @FXML
    private ToggleButton auditButton;

    @FXML
    private ToggleButton profilButton;

    @FXML
    private Button deconnexionButton;

    private SessionManager sessionManager;
    private AuthorizationService authorizationService;
    private AuthService authService;
    private DashboardService dashboardService;
    private UtilisateurService utilisateurService;
    private ParametreSystemeService parametreSystemeService;
    private AuditService auditService;
    private Runnable onDeconnexion;

    public MainLayoutController() {
    }

    public MainLayoutController(
            SessionManager sessionManager,
            AuthorizationService authorizationService,
            AuthService authService,
            DashboardService dashboardService,
            UtilisateurService utilisateurService,
            ParametreSystemeService parametreSystemeService,
            AuditService auditService
    ) {
        this.sessionManager = Objects.requireNonNull(sessionManager, "SessionManager obligatoire.");
        this.authorizationService = Objects.requireNonNull(
                authorizationService, "AuthorizationService obligatoire.");
        this.authService = Objects.requireNonNull(authService, "AuthService obligatoire.");
        this.dashboardService = Objects.requireNonNull(
                dashboardService, "DashboardService obligatoire.");
        this.utilisateurService = Objects.requireNonNull(
                utilisateurService, "UtilisateurService obligatoire.");
        this.parametreSystemeService = Objects.requireNonNull(
                parametreSystemeService, "ParametreSystemeService obligatoire.");
        this.auditService = Objects.requireNonNull(auditService, "AuditService obligatoire.");
    }

    @FXML
    public void initialize() {
        afficherUtilisateur();
        appliquerPermissions();
        afficherMessage(null, false);
        ouvrirDashboard();
    }

    public void setOnDeconnexion(Runnable onDeconnexion) {
        this.onDeconnexion = onDeconnexion;
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    @FXML
    private void handleDashboard() {
        ouvrirDashboard();
    }

    @FXML
    private void handleUtilisateurs() {
        afficherVue(
                "/com/orangia/view/admin/utilisateurs.fxml",
                "Utilisateurs",
                "Création, modification et sécurisation des comptes.",
                utilisateursButton);
    }

    @FXML
    private void handleParametres() {
        afficherVue(
                "/com/orangia/view/admin/parametres.fxml",
                "Paramètres système",
                "Horaires de travail, jours de repos et bonus Cabran.",
                parametresButton);
    }

    @FXML
    private void handleAudit() {
        afficherVue(
                "/com/orangia/view/admin/audit.fxml",
                "Journal d'audit",
                "Consultation en lecture seule de l'historique de sécurité.",
                auditButton);
    }

    @FXML
    private void handleProfil() {
        afficherVue(
                "/com/orangia/view/admin/profil.fxml",
                "Mon profil",
                "Consultation des informations du compte connecté.",
                profilButton);
    }

    @FXML
    private void handleDeconnexion() {
        deconnecter();
    }

    public void ouvrirDashboard() {
        afficherVue(
                "/com/orangia/view/admin/dashboard.fxml",
                "Tableau de bord",
                "Vue globale de l'activité de la plateforme.",
                dashboardButton);
    }

    private void afficherVue(String cheminFxml, String titre, String sousTitre, ToggleButton boutonActif) {
        if (contentArea == null) {
            return;
        }
        try {
            NavigationManager.LoadedView<?> vue =
                    NavigationManager.loadWithController(cheminFxml, this::creerControleur);
            contentArea.getChildren().setAll(vue.root());
            if (moduleTitleLabel != null) {
                moduleTitleLabel.setText(titre);
            }
            if (moduleSubtitleLabel != null) {
                moduleSubtitleLabel.setText(sousTitre);
            }
            selectionner(boutonActif);
            afficherMessage(null, false);
        } catch (IOException | RuntimeException e) {
            afficherMessage("Impossible d'ouvrir l'écran « " + titre + " » : " + messageErreur(e), true);
        }
    }

    private void selectionner(ToggleButton boutonActif) {
        for (ToggleButton bouton : new ToggleButton[]{
                dashboardButton, utilisateursButton, parametresButton, auditButton, profilButton}) {
            if (bouton != null) {
                bouton.setSelected(bouton == boutonActif);
            }
        }
    }

    /**
     * Fabrique de contrôleurs utilisée pour les écrans chargés dans la zone centrale.
     */
    private Object creerControleur(Class<?> type) {
        try {
            if (type == AdminDashboardController.class) {
                return new AdminDashboardController(dashboardService, authorizationService);
            }
            if (type == UtilisateursController.class) {
                return new UtilisateursController(utilisateurService);
            }
            if (type == ParametresController.class) {
                return new ParametresController(parametreSystemeService, authorizationService);
            }
            if (type == AuditController.class) {
                return new AuditController(auditService);
            }
            if (type == ProfilController.class) {
                ProfilController controller = new ProfilController(utilisateurService, authService);
                // ProfilController effectue lui-même l'appel à logout() : on se
                // contente ici de revenir à l'écran d'accueil après succès.
                controller.setOnDeconnexion(onDeconnexion);
                return controller;
            }
            return type.getDeclaredConstructor().newInstance();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Impossible de créer le contrôleur : " + type.getName(), e);
        }
    }

    // ------------------------------------------------------------------
    // Session et déconnexion
    // ------------------------------------------------------------------

    private void afficherUtilisateur() {
        UserSession session = sessionManager == null
                ? null
                : sessionManager.getCurrentSession().orElse(null);
        if (session == null) {
            return;
        }
        if (utilisateurLabel != null) {
            utilisateurLabel.setText(nomComplet(session));
        }
        if (roleLabel != null) {
            roleLabel.setText(WorkspaceSelectionController.libelleEspace(session.role()));
        }
    }

    private void appliquerPermissions() {
        UserSession session = sessionManager == null
                ? null
                : sessionManager.getCurrentSession().orElse(null);
        boolean administrateur = session != null && session.role() == Role.ADMINISTRATEUR;
        if (sidebarAdmin != null) {
            sidebarAdmin.setVisible(administrateur);
            sidebarAdmin.setManaged(administrateur);
        }
        if (utilisateursButton != null) {
            utilisateursButton.setDisable(!administrateur);
        }
        if (parametresButton != null) {
            parametresButton.setDisable(!administrateur);
        }
        if (auditButton != null) {
            auditButton.setDisable(!administrateur);
        }
    }

    private void deconnecter() {
        if (authService == null) {
            afficherMessage("Service d'authentification indisponible.", true);
            return;
        }
        if (deconnexionButton != null) {
            deconnexionButton.setDisable(true);
        }
        afficherMessage("Déconnexion en cours…", false);

        Task<Void> tache = new Task<>() {
            @Override
            protected Void call() {
                authService.logout();
                return null;
            }
        };

        tache.setOnSucceeded(event -> {
            if (deconnexionButton != null) {
                deconnexionButton.setDisable(false);
            }
            if (onDeconnexion != null) {
                onDeconnexion.run();
            }
        });

        tache.setOnFailed(event -> {
            if (deconnexionButton != null) {
                deconnexionButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        Thread thread = new Thread(tache, "orangia-deconnexion");
        thread.setDaemon(true);
        thread.start();
    }

    // ------------------------------------------------------------------
    // Utilitaires d'affichage
    // ------------------------------------------------------------------

    private static String nomComplet(UserSession session) {
        String prenom = session.prenom() == null ? "" : session.prenom().trim();
        String nom = session.nom() == null ? "" : session.nom().trim();
        String complet = (prenom + " " + nom).trim();
        return complet.isEmpty() ? session.identifiant() : complet;
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue.";
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue."
                : message;
    }

    private void afficherMessage(String message, boolean erreur) {
        if (messageLabel == null) {
            return;
        }
        boolean visible = message != null && !message.isBlank();
        messageLabel.setText(visible ? message : "");
        messageLabel.setVisible(visible);
        messageLabel.setManaged(visible);
        messageLabel.getStyleClass().removeAll("message-error", "message-success");
        if (erreur) {
            messageLabel.getStyleClass().add("message-error");
        } else if (visible) {
            messageLabel.getStyleClass().add("message-success");
        }
    }
}
