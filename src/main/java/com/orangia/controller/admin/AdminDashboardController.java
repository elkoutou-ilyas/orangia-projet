package com.orangia.controller.admin;

import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.DashboardService;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

/**
 * Tableau de bord de l'espace Administrateur.
 *
 * <p>Le contrôleur se contente d'afficher les indicateurs fournis par
 * {@link DashboardService}. Aucune requête SQL ni règle métier n'est écrite ici.
 * L'accès est vérifié en amont par {@link AuthorizationService}.</p>
 */
public class AdminDashboardController {

    @FXML
    private Label administrateurLabel;

    @FXML
    private Label nombreFermesLabel;

    @FXML
    private Label nombreOuvriersLabel;

    @FXML
    private Label nombreUtilisateursActifsLabel;

    @FXML
    private Label totalRecoltesLabel;

    @FXML
    private Label totalExpeditionsLabel;

    @FXML
    private Label totalDepensesLabel;

    @FXML
    private Label demandesDepenseEnAttenteLabel;

    @FXML
    private Label stockGlobalLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private Button rafraichirButton;

    private DashboardService dashboardService;
    private AuthorizationService authorizationService;

    public AdminDashboardController() {
    }

    public AdminDashboardController(DashboardService dashboardService,
                                    AuthorizationService authorizationService) {
        setDashboardService(dashboardService);
        setAuthorizationService(authorizationService);
    }

    @FXML
    public void initialize() {
        afficherMessage(null, false);
        rafraichir();
    }

    public void setDashboardService(DashboardService dashboardService) {
        this.dashboardService = Objects.requireNonNull(
                dashboardService, "DashboardService obligatoire.");
    }

    public void setAuthorizationService(AuthorizationService authorizationService) {
        this.authorizationService = Objects.requireNonNull(
                authorizationService, "AuthorizationService obligatoire.");
    }

    /**
     * Recharge les indicateurs du tableau de bord depuis la couche Service.
     */
    public void rafraichir() {
        if (dashboardService == null || authorizationService == null) {
            afficherMessage("Tableau de bord non configuré : services indisponibles.", true);
            return;
        }

        if (rafraichirButton != null) {
            rafraichirButton.setDisable(true);
        }
        afficherMessage("Chargement des indicateurs…", false);

        Task<DashboardCharge> tache = new Task<>() {
            @Override
            protected DashboardCharge call() {
                UserSession session = authorizationService.requireAdmin();
                Utilisateur acteur = acteurDepuisSession(session);
                Map<String, Object> indicateurs =
                        dashboardService.obtenirDashboardAdministrateur(acteur);
                return new DashboardCharge(acteur, indicateurs);
            }
        };

        tache.setOnSucceeded(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            DashboardCharge charge = tache.getValue();
            Map<String, Object> indicateurs = charge == null ? null : charge.indicateurs();
            if (indicateurs == null || indicateurs.isEmpty()) {
                afficherMessage("Aucun indicateur n'a été retourné.", true);
                return;
            }
            if (administrateurLabel != null) {
                administrateurLabel.setText(libelleUtilisateur(charge.acteur()));
            }
            appliquerIndicateurs(indicateurs);
            afficherMessage("Indicateurs actualisés.", false);
        });

        tache.setOnFailed(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-dashboard-admin");
    }

    @FXML
    private void handleRafraichir() {
        rafraichir();
    }

    private void appliquerIndicateurs(Map<String, Object> kpi) {
        if (nombreFermesLabel != null) {
            nombreFermesLabel.setText(valeur(kpi.get("nombre_fermes")));
        }
        if (nombreOuvriersLabel != null) {
            nombreOuvriersLabel.setText(valeur(kpi.get("nombre_ouvriers")));
        }
        if (nombreUtilisateursActifsLabel != null) {
            nombreUtilisateursActifsLabel.setText(valeur(kpi.get("nombre_utilisateurs_actifs")));
        }
        if (totalRecoltesLabel != null) {
            totalRecoltesLabel.setText(valeur(kpi.get("total_recoltes_kg")) + " kg");
        }
        if (totalExpeditionsLabel != null) {
            totalExpeditionsLabel.setText(valeur(kpi.get("total_expeditions_kg")) + " kg");
        }
        if (totalDepensesLabel != null) {
            totalDepensesLabel.setText(valeur(kpi.get("total_depenses")) + " DH");
        }
        if (demandesDepenseEnAttenteLabel != null) {
            demandesDepenseEnAttenteLabel.setText(valeur(kpi.get("demandes_depense_en_attente")));
        }
        if (stockGlobalLabel != null) {
            stockGlobalLabel.setText(valeur(kpi.get("stock_global")));
        }
    }

    private static Utilisateur acteurDepuisSession(UserSession session) {
        Utilisateur acteur = new Utilisateur();
        acteur.setIdUtilisateur(session.idUtilisateur());
        acteur.setIdentifiant(session.identifiant());
        acteur.setRole(session.role());
        acteur.setIdFerme(session.idFerme());
        acteur.setStatut(session.statut());
        acteur.setNom(session.nom());
        acteur.setPrenom(session.prenom());
        return acteur;
    }

    private static String libelleUtilisateur(Utilisateur utilisateur) {
        if (utilisateur == null) {
            return "";
        }
        String prenom = utilisateur.getPrenom() == null ? "" : utilisateur.getPrenom().trim();
        String nom = utilisateur.getNom() == null ? "" : utilisateur.getNom().trim();
        String complet = (prenom + " " + nom).trim();
        return complet.isEmpty() ? utilisateur.getIdentifiant() : complet;
    }

    private static String valeur(Object valeur) {
        if (valeur == null) {
            return "—";
        }
        if (valeur instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(valeur);
    }

    private static void demarrer(Task<?> tache, String nom) {
        Thread thread = new Thread(tache, nom);
        thread.setDaemon(true);
        thread.start();
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue lors du chargement du tableau de bord.";
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue lors du chargement du tableau de bord."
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
        messageLabel.setStyle(erreur ? "-fx-text-fill: #b00020;" : "-fx-text-fill: #1b5e20;");
    }

    private record DashboardCharge(Utilisateur acteur, Map<String, Object> indicateurs) {
    }
}
