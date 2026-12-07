
package com.orangia.controller.comptable;

import com.orangia.model.PaiementExpedition;
import com.orangia.model.Utilisateur;
import com.orangia.service.PaiementExpeditionService;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class PaiementController {

    private final PaiementExpeditionService paiementService = new PaiementExpeditionService();

    private Utilisateur utilisateurConnecte;

    @FXML
    private TableView<PaiementExpedition> tablePaiements;

    @FXML
    private TableColumn<PaiementExpedition, Long> colId;

    @FXML
    private TableColumn<PaiementExpedition, Long> colExpedition;

    @FXML
    private TableColumn<PaiementExpedition, String> colType;

    @FXML
    private TableColumn<PaiementExpedition, BigDecimal> colMontant;

    @FXML
    private TableColumn<PaiementExpedition, LocalDate> colDate;

    @FXML
    private TableColumn<PaiementExpedition, String> colMode;

    @FXML
    private TableColumn<PaiementExpedition, String> colReference;

    @FXML
    private TextField txtIdExpedition;

    @FXML
    private TextField txtMontant;

    @FXML
    private TextField txtModePaiement;

    @FXML
    private TextField txtReference;

    @FXML
    private TextField txtObservation;

    @FXML
    private DatePicker datePaiement;

    private final ObservableList<PaiementExpedition> paiements = FXCollections.observableArrayList();

    /**
     * Définit l'utilisateur connecté.
     */
    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
    }

    /**
     * Vérifie la session et récupère l'identifiant utilisateur.
     */
    private Long getIdUtilisateur() {
        if (utilisateurConnecte == null
                || utilisateurConnecte.getIdUtilisateur() == null) {
            throw new IllegalStateException(
                    "Aucun utilisateur connecté.");
        }

        return utilisateurConnecte.getIdUtilisateur();
    }

    /**
     * Initialise les colonnes du tableau.
     */
    @FXML
    public void initialize() {
        if (tablePaiements != null) {
            colId.setCellValueFactory(
                    new PropertyValueFactory<>("idPaiement"));

            colExpedition.setCellValueFactory(
                    new PropertyValueFactory<>("idExpedition"));

            colType.setCellValueFactory(
                    new PropertyValueFactory<>("typeOperation"));

            colMontant.setCellValueFactory(
                    new PropertyValueFactory<>("montantPaye"));

            colDate.setCellValueFactory(
                    new PropertyValueFactory<>("datePaiement"));

            colMode.setCellValueFactory(
                    new PropertyValueFactory<>("modePaiement"));

            colReference.setCellValueFactory(
                    new PropertyValueFactory<>("reference"));

            tablePaiements.setItems(paiements);
        }

        if (datePaiement != null) {
            datePaiement.setValue(LocalDate.now());
        }
    }

    /**
     * Affiche toutes les opérations financières.
     */
    @FXML
    public void chargerPaiements() {
        try {
            List<PaiementExpedition> resultat = paiementService.getAllOperations(getIdUtilisateur());

            paiements.setAll(resultat);

        } catch (Exception e) {
            afficherErreur(
                    "Erreur de chargement",
                    e.getMessage());
        }
    }

    /**
     * Enregistre un paiement sur une expédition.
     */
    @FXML
    public void enregistrerPaiement() {
        try {
            Long idExpedition = lireIdExpedition();
            BigDecimal montant = lireMontant();

            LocalDate date = datePaiement != null
                    ? datePaiement.getValue()
                    : LocalDate.now();

            String mode = lireModePaiement();
            String reference = lireReference();
            String observation = lireObservation();

            paiementService.enregistrerPaiement(
                    getIdUtilisateur(),
                    idExpedition,
                    montant,
                    date,
                    mode,
                    reference,
                    observation);

            afficherInformation(
                    "Le paiement a été enregistré avec succès.");

            viderChamps();
            chargerPaiements();

        } catch (Exception e) {
            afficherErreur(
                    "Impossible d'enregistrer le paiement",
                    e.getMessage());
        }
    }

    /**
     * Enregistre un remboursement.
     */
    @FXML
    public void rembourser() {
        try {
            Long idExpedition = lireIdExpedition();
            BigDecimal montant = lireMontant();

            LocalDate date = datePaiement != null
                    ? datePaiement.getValue()
                    : LocalDate.now();

            paiementService.rembourser(
                    getIdUtilisateur(),
                    idExpedition,
                    montant,
                    date,
                    lireModePaiement(),
                    lireReference(),
                    lireObservation());

            afficherInformation(
                    "Le remboursement a été enregistré avec succès.");

            viderChamps();
            chargerPaiements();

        } catch (Exception e) {
            afficherErreur(
                    "Impossible d'enregistrer le remboursement",
                    e.getMessage());
        }
    }

    /**
     * Traite une annulation financière.
     */
    @FXML
    public void traiterAnnulationFinanciere() {
        try {
            Long idExpedition = lireIdExpedition();
            BigDecimal montant = lireMontant();

            LocalDate date = datePaiement != null
                    ? datePaiement.getValue()
                    : LocalDate.now();

            paiementService.traiterAnnulationFinanciere(
                    getIdUtilisateur(),
                    idExpedition,
                    montant,
                    date,
                    lireModePaiement(),
                    lireReference(),
                    lireObservation());

            afficherInformation(
                    "L'annulation financière a été enregistrée.");

            viderChamps();
            chargerPaiements();

        } catch (Exception e) {
            afficherErreur(
                    "Erreur lors de l'annulation financière",
                    e.getMessage());
        }
    }

    /**
     * Consulte l'historique financier d'une expédition.
     */
    @FXML
    public void consulterHistorique() {
        try {
            Long idExpedition = lireIdExpedition();

            List<PaiementExpedition> resultat = paiementService.getOperationsByExpedition(
                    getIdUtilisateur(),
                    idExpedition);

            paiements.setAll(resultat);

            afficherInformation(
                    "Historique chargé : "
                            + resultat.size()
                            + " opération(s).");

        } catch (Exception e) {
            afficherErreur(
                    "Erreur de consultation",
                    e.getMessage());
        }
    }

    /**
     * Calcule le solde net d'une expédition.
     */
    @FXML
    public void consulterSoldeNet() {
        try {
            Long idExpedition = lireIdExpedition();

            BigDecimal solde = paiementService.getSoldeNet(
                    getIdUtilisateur(),
                    idExpedition);

            afficherInformation(
                    "Le solde net de l'expédition est : "
                            + solde.toPlainString()
                            + " DH");

        } catch (Exception e) {
            afficherErreur(
                    "Erreur de calcul du solde",
                    e.getMessage());
        }
    }

    private Long lireIdExpedition() {
        if (txtIdExpedition == null
                || txtIdExpedition.getText().isBlank()) {
            throw new IllegalArgumentException(
                    "L'identifiant de l'expédition est obligatoire.");
        }

        return Long.parseLong(txtIdExpedition.getText().trim());
    }

    private BigDecimal lireMontant() {
        if (txtMontant == null
                || txtMontant.getText().isBlank()) {
            throw new IllegalArgumentException(
                    "Le montant est obligatoire.");
        }

        return new BigDecimal(txtMontant.getText().trim());
    }

    private String lireModePaiement() {
        if (txtModePaiement == null
                || txtModePaiement.getText().isBlank()) {
            throw new IllegalArgumentException(
                    "Le mode de paiement est obligatoire.");
        }

        return txtModePaiement.getText().trim();
    }

    private String lireReference() {
        return txtReference == null
                ? null
                : txtReference.getText().trim();
    }

    private String lireObservation() {
        return txtObservation == null
                ? null
                : txtObservation.getText().trim();
    }

    private void viderChamps() {
        if (txtIdExpedition != null)
            txtIdExpedition.clear();
        if (txtMontant != null)
            txtMontant.clear();
        if (txtModePaiement != null)
            txtModePaiement.clear();
        if (txtReference != null)
            txtReference.clear();
        if (txtObservation != null)
            txtObservation.clear();

        if (datePaiement != null) {
            datePaiement.setValue(LocalDate.now());
        }
    }

    private void afficherInformation(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Gestion des paiements");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void afficherErreur(String titre, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(
                message == null
                        ? "Une erreur est survenue."
                        : message);
        alert.showAndWait();
    }
}
