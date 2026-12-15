
package com.orangia.controller.comptable;

import com.orangia.model.Depense;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.DepenseService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Controller de gestion des dépenses du module Comptabilité.
 *
 * Architecture :
 * Vue JavaFX -> DepenseController -> DepenseService -> DAO
 *
 * Le contrôleur ne communique jamais directement avec les DAO.
 */
public class DepenseController implements TaskScopedController {
    private record CategorieOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }

    private final DepenseService depenseService;
    private DatabaseTaskRunner taskRunner;

    public DepenseController(DepenseService depenseService) {
        this.depenseService = java.util.Objects.requireNonNull(depenseService, "depenseService obligatoire");
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    private Utilisateur utilisateurConnecte;

    private final ObservableList<Depense> depenses = FXCollections.observableArrayList();

    // =========================
    // TABLEAU DES DEPENSES
    // =========================

    @FXML
    private TableView<Depense> tableDepenses;

    @FXML
    private TableColumn<Depense, Long> colId;

    @FXML
    private TableColumn<Depense, Long> colFerme;

    @FXML
    private TableColumn<Depense, String> colReference;

    @FXML
    private TableColumn<Depense, String> colCategorie;

    @FXML
    private TableColumn<Depense, String> colDescription;

    @FXML
    private TableColumn<Depense, String> colFournisseur;

    @FXML
    private TableColumn<Depense, BigDecimal> colMontant;

    @FXML
    private TableColumn<Depense, LocalDate> colDate;

    @FXML
    private TableColumn<Depense, String> colModePaiement;

    @FXML
    private TableColumn<Depense, String> colStatut;

    // =========================
    // CHAMPS DU FORMULAIRE
    // =========================

    @FXML
    private TextField txtIdFerme;

    @FXML
    private TextField txtIdDemande;

    @FXML
    private TextField txtReference;

    @FXML
    private ComboBox<CategorieOption> txtCategorie;

    @FXML
    private TextField txtDescription;

    @FXML
    private TextField txtFournisseur;

    @FXML
    private TextField txtMontant;

    @FXML
    private ComboBox<String> txtModePaiement;

    @FXML
    private TextField txtMotifAnnulation;

    @FXML
    private DatePicker dateDepense;

    // =========================
    // FILTRES PAR PERIODE
    // =========================

    @FXML
    private DatePicker dateDebut;

    @FXML
    private DatePicker dateFin;

    // =========================
    // INITIALISATION
    // =========================

    @FXML
    public void initialize() {
        if (txtCategorie != null) {
            txtCategorie.setItems(FXCollections.observableArrayList(
                    new CategorieOption("Main-d'œuvre", "MAIN_OEUVRE"),
                    new CategorieOption("Matériel et équipements", "MATERIEL"),
                    new CategorieOption("Carburant et transport", "CARBURANT"),
                    new CategorieOption("Entretien et réparation", "ENTRETIEN"),
                    new CategorieOption("Irrigation et eau", "IRRIGATION"),
                    new CategorieOption("Engrais", "ENGRAIS"),
                    new CategorieOption("Électricité", "ELECTRICITE"),
                    new CategorieOption("Autres", "AUTRES")));
        }
        if (txtModePaiement != null) {
            txtModePaiement.setItems(FXCollections.observableArrayList(
                    "Espèces", "Virement bancaire", "Chèque", "Autre"));
        }

        if (tableDepenses != null) {
            configurerTableau();
            tableDepenses.setItems(depenses);
        }
    }

    private void configurerTableau() {

        configurerColonne(colId, "idDepense");
        configurerColonne(colFerme, "idFerme");
        configurerColonne(colReference, "reference");
        configurerColonne(colCategorie, "categorie");
        configurerColonne(colDescription, "description");
        configurerColonne(colFournisseur, "fournisseur");
        configurerColonne(colMontant, "montant");
        configurerColonne(colDate, "dateDepense");
        configurerColonne(colModePaiement, "modePaiement");
        configurerColonne(colStatut, "statut");
    }

    private <T> void configurerColonne(
            TableColumn<Depense, T> colonne,
            String propriete) {

        if (colonne != null) {
            colonne.setCellValueFactory(
                    new PropertyValueFactory<>(propriete));
        }
    }

    // =========================
    // SESSION UTILISATEUR
    // =========================

    public void setUtilisateurConnecte(Utilisateur utilisateur) {

        if (utilisateur == null) {
            throw new IllegalArgumentException(
                    "Utilisateur connecté obligatoire.");
        }

        this.utilisateurConnecte = utilisateur;
    }

    private Long getIdUtilisateurConnecte() {

        if (utilisateurConnecte == null
                || utilisateurConnecte.getIdUtilisateur() == null) {

            throw new IllegalStateException(
                    "Aucun utilisateur connecté.");
        }

        return utilisateurConnecte.getIdUtilisateur();
    }

    private boolean estComptable() {

        return utilisateurConnecte != null
                && utilisateurConnecte.getRole() == Role.COMPTABLE;
    }

    private void verifierSession() {
        getIdUtilisateurConnecte();
    }

    // =========================
    // CHARGER TOUTES LES DEPENSES
    // =========================

    @FXML
    public void chargerDepenses() {

        try {
            verifierSession();

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> depenseService.getAllDepenses(utilisateurId), depenses::setAll,
                    e -> afficherErreur("Chargement des dépenses", message(e)));

        } catch (Exception e) {
            afficherErreur("Chargement des dépenses", e.getMessage());
        }
    }

    // =========================
    // CHARGER LES DEPENSES D'UNE FERME
    // =========================

    @FXML
    public void rechercherParFerme() {

        try {
            verifierSession();

            Long idFerme = lireIdentifiant(
                    txtIdFerme,
                    "Identifiant de la ferme");

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> depenseService.getDepensesByFerme(utilisateurId, idFerme), depenses::setAll,
                    e -> afficherErreur("Recherche par ferme", message(e)));

        } catch (Exception e) {
            afficherErreur("Recherche par ferme", e.getMessage());
        }
    }

    // =========================
    // FILTRER PAR PERIODE
    // =========================

    @FXML
    public void rechercherParPeriode() {

        try {
            verifierSession();

            if (dateDebut == null || dateFin == null
                    || dateDebut.getValue() == null
                    || dateFin.getValue() == null) {

                afficherAvertissement(
                        "Veuillez sélectionner les deux dates.");
                return;
            }

            LocalDate debut = dateDebut.getValue();
            LocalDate fin = dateFin.getValue();

            if (debut.isAfter(fin)) {
                afficherAvertissement(
                        "La date de début doit précéder la date de fin.");
                return;
            }

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> depenseService.getDepensesByPeriod(utilisateurId, debut, fin), depenses::setAll,
                    e -> afficherErreur("Recherche par période", message(e)));

        } catch (Exception e) {
            afficherErreur("Recherche par période", e.getMessage());
        }
    }

    // =========================
    // ENREGISTRER UNE DEPENSE
    // =========================

    @FXML
    public void ajouterDepense() {

        try {
            verifierSession();

            if (!estComptable()) {
                afficherAvertissement(
                        "Seul le comptable peut enregistrer une dépense.");
                return;
            }

            Long idFerme = lireIdentifiant(
                    txtIdFerme,
                    "Identifiant de la ferme");

            Long idDemande = lireIdentifiantOptionnel(txtIdDemande);

            BigDecimal montant = lireMontant();

            Depense nouvelleDepense = new Depense();

            nouvelleDepense.setIdFerme(idFerme);
            nouvelleDepense.setIdDemande(idDemande);

            nouvelleDepense.setReference(
                    lireTexteOptionnel(txtReference));

            if (txtCategorie == null || txtCategorie.getValue() == null) {
                throw new IllegalArgumentException("Catégorie de dépense obligatoire.");
            }
            nouvelleDepense.setCategorie(txtCategorie.getValue().valeurBase());

            nouvelleDepense.setDescription(
                    lireTexteOptionnel(txtDescription));

            nouvelleDepense.setFournisseur(
                    lireTexteOptionnel(txtFournisseur));

            nouvelleDepense.setMontant(montant);

            nouvelleDepense.setDateDepense(
                    dateDepense != null
                            ? dateDepense.getValue()
                            : LocalDate.now());

            if (txtModePaiement == null || txtModePaiement.getValue() == null
                    || txtModePaiement.getValue().isBlank()) {
                throw new IllegalArgumentException("Mode de paiement obligatoire.");
            }
            nouvelleDepense.setModePaiement(txtModePaiement.getValue());

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> {
                depenseService.enregistrerDepense(utilisateurId, nouvelleDepense);
                return depenseService.getAllDepenses(utilisateurId);
            }, lignes -> {
                afficherInformation("La dépense a été enregistrée avec succès.");
                viderFormulaire();
                depenses.setAll(lignes);
            }, e -> afficherErreur("Enregistrement de la dépense", message(e)));

        } catch (Exception e) {
            afficherErreur("Enregistrement de la dépense", e.getMessage());
        }
    }

    // =========================
    // ANNULER UNE DEPENSE
    // =========================

    @FXML
    public void annulerDepense() {

        try {
            verifierSession();

            if (!estComptable()) {
                afficherAvertissement(
                        "Seul le comptable peut annuler une dépense.");
                return;
            }

            if (tableDepenses == null
                    || tableDepenses.getSelectionModel().getSelectedItem() == null) {

                afficherAvertissement(
                        "Veuillez sélectionner une dépense.");
                return;
            }

            Depense selectionnee = tableDepenses.getSelectionModel().getSelectedItem();

            String motif = lireTexte(
                    txtMotifAnnulation,
                    "Motif d'annulation");

            Optional<ButtonType> confirmation = afficherConfirmation(
                    "Voulez-vous vraiment annuler cette dépense ?");

            if (confirmation.isEmpty()
                    || confirmation.get() != ButtonType.OK) {
                return;
            }

            Long utilisateurId = getIdUtilisateurConnecte();
            Long depenseId = selectionnee.getIdDepense();
            taskRunner.submit(() -> {
                depenseService.annulerDepense(utilisateurId, depenseId, motif);
                return depenseService.getAllDepenses(utilisateurId);
            }, lignes -> {
                afficherInformation("La dépense a été annulée. Son historique est conservé.");
                if (txtMotifAnnulation != null) txtMotifAnnulation.clear();
                depenses.setAll(lignes);
            }, e -> afficherErreur("Annulation de la dépense", message(e)));

        } catch (Exception e) {
            afficherErreur("Annulation de la dépense", e.getMessage());
        }
    }

    // =========================
    // VIDER LE FORMULAIRE
    // =========================

    @FXML
    public void viderFormulaire() {

        vider(txtIdFerme);
        vider(txtIdDemande);
        vider(txtReference);
        if (txtCategorie != null) txtCategorie.setValue(null);
        vider(txtDescription);
        vider(txtFournisseur);
        vider(txtMontant);
        if (txtModePaiement != null) txtModePaiement.setValue(null);
        vider(txtMotifAnnulation);

        if (dateDepense != null) {
            dateDepense.setValue(null);
        }
    }

    private void vider(TextField champ) {
        if (champ != null) {
            champ.clear();
        }
    }

    // =========================
    // VALIDATION DES CHAMPS
    // =========================

    private Long lireIdentifiant(
            TextField champ,
            String libelle) {

        String valeur = lireTexte(champ, libelle);

        try {
            Long id = Long.parseLong(valeur);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    libelle + " doit être un entier positif.");
        }
    }

    private Long lireIdentifiantOptionnel(TextField champ) {

        String valeur = lireTexteOptionnel(champ);

        if (valeur == null) {
            return null;
        }

        try {
            Long id = Long.parseLong(valeur);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "L'identifiant de la demande doit être positif.");
        }
    }

    private BigDecimal lireMontant() {

        String valeur = lireTexte(txtMontant, "Montant")
                .replace(",", ".");

        try {
            BigDecimal montant = new BigDecimal(valeur);

            if (montant.compareTo(BigDecimal.ZERO) <= 0) {
                throw new NumberFormatException();
            }

            return montant;

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Le montant doit être un nombre positif.");
        }
    }

    private String lireTexte(
            TextField champ,
            String libelle) {

        if (champ == null
                || champ.getText() == null
                || champ.getText().isBlank()) {

            throw new IllegalArgumentException(
                    libelle + " obligatoire.");
        }

        return champ.getText().trim();
    }

    private String lireTexteOptionnel(TextField champ) {

        if (champ == null
                || champ.getText() == null
                || champ.getText().isBlank()) {

            return null;
        }

        return champ.getText().trim();
    }

    // =========================
    // MESSAGES JAVA FX
    // =========================

    private void afficherInformation(String message) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Comptabilité - Dépenses");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void afficherAvertissement(String message) {

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Attention");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void afficherErreur(String titre, String message) {

        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(titre);
        alert.setHeaderText("Une erreur est survenue.");
        alert.setContentText(
                message != null ? message : "Erreur inconnue.");
        alert.showAndWait();
    }

    private Optional<ButtonType> afficherConfirmation(String message) {

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Confirmation");
        alert.setHeaderText(null);
        alert.setContentText(message);

        return alert.showAndWait();
    }

    private static String message(Throwable erreur) {
        return erreur == null || erreur.getMessage() == null ? "Erreur inconnue." : erreur.getMessage();
    }
}
