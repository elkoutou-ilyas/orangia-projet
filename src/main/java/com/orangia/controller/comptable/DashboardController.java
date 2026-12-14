
package com.orangia.controller.comptable;

import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.DashboardService;
import com.orangia.util.DatabaseTaskRunner;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

public class DashboardController {

    @FXML
    private Label lblTitre;

    @FXML
    private Label lblMessage;

    @FXML
    private VBox conteneurIndicateurs;

    private final DashboardService dashboardService;
    private final DatabaseTaskRunner taskRunner;

    public DashboardController(DashboardService dashboardService, DatabaseTaskRunner taskRunner) {
        this.dashboardService = java.util.Objects.requireNonNull(dashboardService, "dashboardService obligatoire");
        this.taskRunner = java.util.Objects.requireNonNull(taskRunner, "taskRunner obligatoire");
    }

    private Utilisateur utilisateurConnecte;

    @FXML
    public void initialize() {
        if (lblTitre != null) {
            lblTitre.setText("Tableau de bord");
        }

        if (lblMessage != null) {
            lblMessage.setText("Aucun tableau de bord chargé.");
        }

        if (utilisateurConnecte != null) {
            chargerDashboard();
        }
    }

    /**
     * Injection de l'utilisateur connecté.
     */
    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
        chargerDashboard();
    }

    /**
     * Charge le dashboard selon le rôle de l'utilisateur.
     */
    @FXML
    public void chargerDashboard() {

        if (utilisateurConnecte == null) {
            afficherMessage("Aucun utilisateur connecté.");
            return;
        }

        Utilisateur demandeur = utilisateurConnecte;
        Role role = demandeur.getRole();
        if (role != Role.COMPTABLE && role != Role.ADMINISTRATEUR && role != Role.RH) {
            afficherMessage("Votre rôle ne permet pas d'accéder au dashboard.");
            return;
        }
        afficherMessage("Chargement des indicateurs...");
        taskRunner.submit(() -> switch (role) {
                    case COMPTABLE -> dashboardService.obtenirDashboardComptable(demandeur);
                    case ADMINISTRATEUR -> dashboardService.obtenirDashboardAdministrateur(demandeur);
                    case RH -> dashboardService.obtenirDashboardRH(demandeur);
                    default -> Map.<String, Object>of();
                }, indicateurs -> {
            if (lblTitre != null) lblTitre.setText(switch (role) {
                case COMPTABLE -> "Dashboard Comptable";
                case ADMINISTRATEUR -> "Dashboard Administrateur";
                case RH -> "Dashboard Ressources Humaines";
                default -> "Tableau de bord";
            });
            afficherIndicateurs(indicateurs);
        }, erreur -> {
            afficherMessage("Erreur lors du chargement du dashboard.");
            afficherErreur("Erreur Dashboard", erreur == null ? null : erreur.getMessage());
        });
    }

    /**
     * Affiche dynamiquement les indicateurs retournés par le Service.
     */
    private void afficherIndicateurs(Map<String, Object> indicateurs) {

        if (conteneurIndicateurs == null) {
            afficherMessage("Le conteneur des indicateurs n'est pas configuré dans le FXML.");
            return;
        }

        conteneurIndicateurs.getChildren().clear();

        if (indicateurs == null || indicateurs.isEmpty()) {
            afficherMessage("Aucun indicateur disponible.");
            return;
        }

        for (Entry<String, Object> entry : indicateurs.entrySet()) {

            String nomIndicateur = formaterNomIndicateur(entry.getKey());
            String valeurIndicateur = formaterValeur(entry.getValue());

            Label titre = new Label(nomIndicateur);
            titre.setStyle(
                    "-fx-font-size: 14px;" +
                            "-fx-font-weight: bold;" +
                            "-fx-text-fill: #555555;");

            Label valeur = new Label(valeurIndicateur);
            valeur.setStyle(
                    "-fx-font-size: 22px;" +
                            "-fx-font-weight: bold;" +
                            "-fx-text-fill: #e67e22;");

            VBox carte = new VBox(8);
            carte.getChildren().addAll(titre, valeur);

            carte.setStyle(
                    "-fx-background-color: white;" +
                            "-fx-padding: 15px;" +
                            "-fx-background-radius: 10px;" +
                            "-fx-border-color: #eeeeee;" +
                            "-fx-border-radius: 10px;");

            conteneurIndicateurs.getChildren().add(carte);
        }

        afficherMessage(
                indicateurs.size() + " indicateur(s) chargé(s) avec succès.");
    }

    /**
     * Transforme le nom technique de la colonne en texte lisible.
     */
    private String formaterNomIndicateur(String nom) {

        if (nom == null || nom.isBlank()) {
            return "Indicateur";
        }

        String resultat = nom
                .replace("_", " ")
                .toLowerCase(Locale.FRENCH);

        return resultat.substring(0, 1).toUpperCase(Locale.FRENCH)
                + resultat.substring(1);
    }

    /**
     * Formate les valeurs numériques et les autres types de données.
     */
    private String formaterValeur(Object valeur) {

        if (valeur == null) {
            return "N/A";
        }

        if (valeur instanceof BigDecimal) {
            return NumberFormat.getNumberInstance(Locale.FRANCE)
                    .format(valeur);
        }

        if (valeur instanceof Number) {
            return NumberFormat.getNumberInstance(Locale.FRANCE)
                    .format(valeur);
        }

        return valeur.toString();
    }

    private void afficherMessage(String message) {

        if (lblMessage != null) {
            lblMessage.setText(message);
        }
    }

    private void afficherErreur(String titre, String message) {

        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(
                message == null ? "Une erreur inconnue est survenue." : message);
        alert.showAndWait();
    }

    /**
     * Actualisation des données du dashboard.
     */
    @FXML
    public void actualiserDashboard() {
        chargerDashboard();
    }
}
