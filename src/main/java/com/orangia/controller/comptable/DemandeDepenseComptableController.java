
package com.orangia.controller.comptable;

import com.orangia.model.DemandeDepense;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.DemandeDepenseService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Controller du traitement comptable des demandes de dépenses.
 *
 * Architecture :
 * Vue JavaFX -> Controller -> DemandeDepenseService -> DAO
 *
 * Le comptable peut consulter, accepter et refuser les demandes.
 * L'administrateur dispose uniquement d'un accès en lecture.
 */
public class DemandeDepenseComptableController implements TaskScopedController {

    private final DemandeDepenseService demandeService;
    private DatabaseTaskRunner taskRunner;

    public DemandeDepenseComptableController(DemandeDepenseService demandeService) {
        this.demandeService = java.util.Objects.requireNonNull(demandeService, "demandeService obligatoire");
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    private Utilisateur utilisateurConnecte;

    private final ObservableList<DemandeDepense> demandes = FXCollections.observableArrayList();

    // =====================================
    // TABLEAU DES DEMANDES
    // =====================================

    @FXML
    private TableView<DemandeDepense> tableDemandes;

    @FXML
    private TableColumn<DemandeDepense, Long> colId;

    @FXML
    private TableColumn<DemandeDepense, Long> colFerme;

    @FXML
    private TableColumn<DemandeDepense, String> colReference;

    @FXML
    private TableColumn<DemandeDepense, String> colSujet;

    @FXML
    private TableColumn<DemandeDepense, String> colCategorie;

    @FXML
    private TableColumn<DemandeDepense, BigDecimal> colMontant;

    @FXML
    private TableColumn<DemandeDepense, LocalDate> colDateDemande;

    @FXML
    private TableColumn<DemandeDepense, String> colStatut;

    @FXML
    private TableColumn<DemandeDepense, Long> colCreePar;

    // =====================================
    // CHAMPS DE DECISION
    // =====================================

    @FXML
    private TextField txtCommentaireComptable;

    @FXML
    private TextField txtMotifRefus;

    @FXML
    private TextField txtIdFerme;

    // =====================================
    // INITIALISATION
    // =====================================

    @FXML
    public void initialize() {

        if (tableDemandes != null) {
            configurerTableau();
            tableDemandes.setItems(demandes);
        }
    }

    private void configurerTableau() {

        configurerColonne(colId, "idDemande");
        configurerColonne(colFerme, "idFerme");
        configurerColonne(colReference, "reference");
        configurerColonne(colSujet, "sujet");
        configurerColonne(colCategorie, "categorie");
        configurerColonne(colMontant, "montantEstime");
        configurerColonne(colDateDemande, "dateDemande");
        configurerColonne(colStatut, "statut");
        configurerColonne(colCreePar, "creePar");
    }

    private <T> void configurerColonne(
            TableColumn<DemandeDepense, T> colonne,
            String propriete) {

        if (colonne != null) {
            colonne.setCellValueFactory(
                    new PropertyValueFactory<>(propriete));
        }
    }

    // =====================================
    // SESSION UTILISATEUR
    // =====================================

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

    private boolean estAutoriseEnLecture() {

        if (utilisateurConnecte == null) {
            return false;
        }

        Role role = utilisateurConnecte.getRole();

        return role == Role.COMPTABLE
                || role == Role.ADMINISTRATEUR;
    }

    private void verifierAccesLecture() {

        getIdUtilisateurConnecte();

        if (!estAutoriseEnLecture()) {
            throw new IllegalStateException(
                    "Accès réservé au comptable et à l'administrateur.");
        }
    }

    private void verifierAccesDecision() {

        getIdUtilisateurConnecte();

        if (!estComptable()) {
            throw new IllegalStateException(
                    "Seul le comptable peut traiter les demandes.");
        }
    }

    // =====================================
    // AFFICHER TOUTES LES DEMANDES
    // =====================================

    @FXML
    public void chargerDemandes() {

        try {
            verifierAccesLecture();

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> demandeService.getDemandes(utilisateurId), demandes::setAll,
                    e -> afficherErreur("Chargement des demandes", message(e)));

        } catch (Exception e) {
            afficherErreur(
                    "Chargement des demandes",
                    e.getMessage());
        }
    }

    // =====================================
    // AFFICHER LES DEMANDES EN ATTENTE
    // =====================================

    @FXML
    public void chargerDemandesEnAttente() {

        try {
            verifierAccesLecture();

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> demandeService.getPendingDemandes(utilisateurId), demandes::setAll,
                    e -> afficherErreur("Demandes en attente", message(e)));

        } catch (Exception e) {
            afficherErreur(
                    "Demandes en attente",
                    e.getMessage());
        }
    }

    // =====================================
    // RECHERCHER PAR FERME
    // =====================================

    @FXML
    public void rechercherParFerme() {

        try {
            verifierAccesLecture();

            Long idFerme = lireIdentifiantOptionnel(txtIdFerme);

            Long utilisateurId = getIdUtilisateurConnecte();
            taskRunner.submit(() -> demandeService.getDemandesByFerme(utilisateurId, idFerme), demandes::setAll,
                    e -> afficherErreur("Recherche par ferme", message(e)));

        } catch (Exception e) {
            afficherErreur(
                    "Recherche par ferme",
                    e.getMessage());
        }
    }

    // =====================================
    // ACCEPTER UNE DEMANDE
    // =====================================

    @FXML
    public void accepterDemande() {

        try {
            verifierAccesDecision();

            DemandeDepense selectionnee = getDemandeSelectionnee();

            if (selectionnee == null) {
                return;
            }

            String commentaire = lireTexteOptionnel(txtCommentaireComptable);

            Optional<ButtonType> confirmation = afficherConfirmation(
                    "Voulez-vous accepter cette demande ?");

            if (confirmation.isEmpty()
                    || confirmation.get() != ButtonType.OK) {
                return;
            }

            Long utilisateurId = getIdUtilisateurConnecte();
            Long demandeId = selectionnee.getIdDemande();
            taskRunner.submit(() -> {
                demandeService.acceptDemande(utilisateurId, demandeId, commentaire);
                return demandeService.getPendingDemandes(utilisateurId);
            }, resultat -> {
                afficherInformation("La demande a été acceptée avec succès.");
                viderChampsDecision();
                demandes.setAll(resultat);
            }, e -> afficherErreur("Acceptation de la demande", message(e)));

        } catch (Exception e) {
            afficherErreur(
                    "Acceptation de la demande",
                    e.getMessage());
        }
    }

    // =====================================
    // REFUSER UNE DEMANDE
    // =====================================

    @FXML
    public void refuserDemande() {

        try {
            verifierAccesDecision();

            DemandeDepense selectionnee = getDemandeSelectionnee();

            if (selectionnee == null) {
                return;
            }

            String motif = lireTexte(
                    txtMotifRefus,
                    "Motif de refus");

            Optional<ButtonType> confirmation = afficherConfirmation(
                    "Voulez-vous vraiment refuser cette demande ?");

            if (confirmation.isEmpty()
                    || confirmation.get() != ButtonType.OK) {
                return;
            }

            Long utilisateurId = getIdUtilisateurConnecte();
            Long demandeId = selectionnee.getIdDemande();
            taskRunner.submit(() -> {
                demandeService.refuseDemande(utilisateurId, demandeId, motif);
                return demandeService.getPendingDemandes(utilisateurId);
            }, resultat -> {
                afficherInformation("La demande a été refusée.");
                viderChampsDecision();
                demandes.setAll(resultat);
            }, e -> afficherErreur("Refus de la demande", message(e)));

        } catch (Exception e) {
            afficherErreur(
                    "Refus de la demande",
                    e.getMessage());
        }
    }

    // =====================================
    // RECUPERER LA DEMANDE SELECTIONNEE
    // =====================================

    private DemandeDepense getDemandeSelectionnee() {

        if (tableDemandes == null) {
            afficherAvertissement(
                    "Le tableau des demandes n'est pas initialisé.");
            return null;
        }

        DemandeDepense selectionnee = tableDemandes.getSelectionModel().getSelectedItem();

        if (selectionnee == null) {
            afficherAvertissement(
                    "Veuillez sélectionner une demande.");
            return null;
        }

        if (!"EN_ATTENTE".equals(selectionnee.getStatut())) {
            afficherAvertissement(
                    "Seules les demandes en attente peuvent être traitées.");
            return null;
        }

        return selectionnee;
    }

    // =====================================
    // VIDER LES CHAMPS
    // =====================================

    @FXML
    public void viderChampsDecision() {

        if (txtCommentaireComptable != null) {
            txtCommentaireComptable.clear();
        }

        if (txtMotifRefus != null) {
            txtMotifRefus.clear();
        }
    }

    // =====================================
    // VALIDATION
    // =====================================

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
                    "L'identifiant de la ferme doit être un entier positif.");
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

    // =====================================
    // ALERTES
    // =====================================

    private void afficherInformation(String message) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Comptabilité - Demandes de dépenses");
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
