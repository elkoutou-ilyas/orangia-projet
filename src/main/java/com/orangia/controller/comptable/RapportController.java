
package com.orangia.controller.comptable;

import com.orangia.dao.impl.DepenseDAOImpl;
import com.orangia.dao.impl.ExpeditionDAOImpl;
import com.orangia.dao.impl.RecolteDAOImpl;
import com.orangia.model.Utilisateur;
import com.orangia.service.RapportService;
import com.orangia.service.RapportService.RapportActivite;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class RapportController {

    // ========== SERVICE ==========

    private final RapportService rapportService = new RapportService(
            new RecolteDAOImpl(),
            new ExpeditionDAOImpl(),
            new DepenseDAOImpl());

    private Utilisateur utilisateurConnecte;

    // ========== FXML COMPONENTS ==========

    @FXML
    private DatePicker dateDebutPicker;

    @FXML
    private DatePicker dateFinPicker;

    @FXML
    private Label nombreRecoltesLabel;

    @FXML
    private Label totalRecolteKgLabel;

    @FXML
    private Label nombreExpeditionsLabel;

    @FXML
    private Label totalExpedieKgLabel;

    @FXML
    private Label chiffreAffairesLabel;

    @FXML
    private Label nombreDepensesLabel;

    @FXML
    private Label totalDepensesLabel;

    @FXML
    private Label resultatBrutLabel;

    @FXML
    private Label periodeLabel;

    @FXML
    private Label messageLabel;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // ========== SESSION ==========

    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
    }

    // ========== INITIALISATION ==========

    @FXML
    public void initialize() {

        LocalDate aujourdHui = LocalDate.now();

        if (dateDebutPicker != null && dateDebutPicker.getValue() == null) {
            dateDebutPicker.setValue(aujourdHui.withDayOfMonth(1));
        }

        if (dateFinPicker != null && dateFinPicker.getValue() == null) {
            dateFinPicker.setValue(aujourdHui);
        }

        viderResultats();
    }

    // ========== GENERATION DU RAPPORT ==========

    @FXML
    public void genererRapport() {

        try {
            // Vérifier la session
            if (utilisateurConnecte == null) {
                afficherErreur("Aucun utilisateur connecté.");
                return;
            }

            // Récupérer la période
            if (dateDebutPicker == null || dateFinPicker == null) {
                afficherErreur("Les champs de période ne sont pas configurés.");
                return;
            }

            LocalDate debut = dateDebutPicker.getValue();
            LocalDate fin = dateFinPicker.getValue();

            // Vérifier les dates
            if (debut == null || fin == null) {
                afficherErreur("Veuillez sélectionner les deux dates.");
                return;
            }

            if (fin.isBefore(debut)) {
                afficherErreur(
                        "La date de fin doit être supérieure ou égale à la date de début.");
                return;
            }

            // Appeler le service
            RapportActivite rapport = rapportService.genererRapportActivite(
                    debut,
                    fin,
                    utilisateurConnecte);

            // Afficher les résultats
            afficherRapport(rapport);

            afficherSucces("Rapport généré avec succès.");

        } catch (Exception e) {
            afficherErreur(
                    e.getMessage() != null
                            ? e.getMessage()
                            : "Erreur lors de la génération du rapport.");
        }
    }

    // ========== AFFICHAGE DES RESULTATS ==========

    private void afficherRapport(RapportActivite rapport) {

        if (rapport == null) {
            afficherErreur("Aucun résultat disponible.");
            return;
        }

        setLabel(
                nombreRecoltesLabel,
                String.valueOf(rapport.getNombreRecoltes()));

        setLabel(
                totalRecolteKgLabel,
                formatNombre(rapport.getTotalRecolteKg()) + " kg");

        setLabel(
                nombreExpeditionsLabel,
                String.valueOf(rapport.getNombreExpeditionsConfirmees()));

        setLabel(
                totalExpedieKgLabel,
                formatNombre(rapport.getTotalExpedieKg()) + " kg");

        setLabel(
                chiffreAffairesLabel,
                formatMontant(rapport.getChiffreAffaires()));

        setLabel(
                nombreDepensesLabel,
                String.valueOf(rapport.getNombreDepenses()));

        setLabel(
                totalDepensesLabel,
                formatMontant(rapport.getTotalDepenses()));

        setLabel(
                resultatBrutLabel,
                formatMontant(rapport.getResultatBrut()));

        setLabel(
                periodeLabel,
                rapport.getDateDebut().format(DATE_FORMAT)
                        + " - "
                        + rapport.getDateFin().format(DATE_FORMAT));

    }

    // ========== VIDER LES RESULTATS ==========

    @FXML
    public void viderResultats() {

        setLabel(nombreRecoltesLabel, "0");
        setLabel(totalRecolteKgLabel, "0 kg");

        setLabel(nombreExpeditionsLabel, "0");
        setLabel(totalExpedieKgLabel, "0 kg");

        setLabel(chiffreAffairesLabel, "0.00 DH");

        setLabel(nombreDepensesLabel, "0");
        setLabel(totalDepensesLabel, "0.00 DH");

        setLabel(resultatBrutLabel, "0.00 DH");
        setLabel(periodeLabel, "-");

        setLabel(messageLabel, "");
    }

    // ========== FORMATAGE ==========

    private String formatMontant(BigDecimal montant) {

        if (montant == null) {
            montant = BigDecimal.ZERO;
        }

        return montant.setScale(
                2,
                java.math.RoundingMode.HALF_UP).toPlainString() + " DH";
    }

    private String formatNombre(BigDecimal nombre) {

        if (nombre == null) {
            nombre = BigDecimal.ZERO;
        }

        return nombre.stripTrailingZeros().toPlainString();
    }

    private void setLabel(Label label, String valeur) {

        if (label != null) {
            label.setText(valeur);
        }
    }

    // ========== ALERTES ==========

    private void afficherErreur(String message) {

        setLabel(messageLabel, message);

        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Erreur");
        alert.setHeaderText("Génération du rapport");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void afficherSucces(String message) {

        setLabel(messageLabel, message);

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Succès");
        alert.setHeaderText("Rapport d'activité");
        alert.setContentText(message);
        alert.showAndWait();
    }
}
