
package com.orangia.controller.comptable;

import com.orangia.model.Document;
import com.orangia.model.Utilisateur;
import com.orangia.service.DocumentService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public class DocumentController implements TaskScopedController {

    private final DocumentService documentService;
    private DatabaseTaskRunner taskRunner;

    public DocumentController(DocumentService documentService) {
        this.documentService = java.util.Objects.requireNonNull(documentService, "documentService obligatoire");
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    private Utilisateur utilisateurConnecte;

    @FXML
    private TableView<Document> tableDocuments;

    @FXML
    private TableColumn<Document, Long> colIdDocument;

    @FXML
    private TableColumn<Document, String> colNomFichier;

    @FXML
    private TableColumn<Document, String> colExtension;

    @FXML
    private TableColumn<Document, String> colTypeOperation;

    @FXML
    private TableColumn<Document, Long> colIdOperation;

    @FXML
    private TableColumn<Document, Long> colTaille;

    @FXML
    private TableColumn<Document, String> colDateCreation;

    @FXML
    private TextField txtTypeDocument;

    @FXML
    private TextField txtIdOperation;

    @FXML
    private ComboBox<String> cmbTypeOperation;

    @FXML
    private Label lblFichierSelectionne;

    @FXML
    private Label lblNombreDocuments;

    @FXML
    private Button btnChoisirFichier;

    @FXML
    private Button btnAjouterDocument;

    @FXML
    private Button btnActualiser;

    @FXML
    private Button btnOuvrirDocument;

    private File fichierSelectionne;

    private final ObservableList<Document> documents = FXCollections.observableArrayList();

    @FXML
    public void initialize() {

        configurerColonnes();

        if (cmbTypeOperation != null) {
            cmbTypeOperation.setItems(FXCollections.observableArrayList(
                    "EXPEDITION",
                    "DEMANDE_DEPENSE",
                    "DEPENSE",
                    "PAIEMENT_EXPEDITION",
                    "FICHE_PRESENCE",
                    "PAIEMENT_SALAIRE",
                    "CIN_OUVRIER",
                    "CONTRAT_OUVRIER",
                    "PHOTO_PROFIL",
                    "RAPPORT_GENERE"));
            cmbTypeOperation.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(String valeurBase) {
                    if (valeurBase == null) return "";
                    return switch (valeurBase) {
                        case "EXPEDITION" -> "Expédition";
                        case "DEMANDE_DEPENSE" -> "Demande de dépense";
                        case "DEPENSE" -> "Dépense";
                        case "PAIEMENT_EXPEDITION" -> "Paiement d'expédition";
                        case "FICHE_PRESENCE" -> "Fiche de présence";
                        case "PAIEMENT_SALAIRE" -> "Paiement de salaire";
                        case "CIN_OUVRIER" -> "Carte d'identité d'un ouvrier";
                        case "CONTRAT_OUVRIER" -> "Contrat d'un ouvrier";
                        case "PHOTO_PROFIL" -> "Photo de profil";
                        case "RAPPORT_GENERE" -> "Rapport généré";
                        default -> valeurBase;
                    };
                }
                @Override public String fromString(String libelle) { return libelle; }
            });
        }

        if (tableDocuments != null) {
            tableDocuments.setItems(documents);
        }

        viderFormulaire();
    }

    /**
     * Injection de l'utilisateur connecté.
     */
    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
        chargerDocuments();
    }

    /**
     * Configuration des colonnes du tableau.
     */
    private void configurerColonnes() {

        if (colIdDocument != null) {
            colIdDocument.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleObjectProperty<>(
                            data.getValue().getIdDocument()));
        }

        if (colNomFichier != null) {
            colNomFichier.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleStringProperty(
                            data.getValue().getNomFichier()));
        }

        if (colExtension != null) {
            colExtension.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleStringProperty(
                            data.getValue().getExtension()));
        }

        if (colTypeOperation != null) {
            colTypeOperation.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleStringProperty(
                            data.getValue().getTypeOperation()));
        }

        if (colIdOperation != null) {
            colIdOperation.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleObjectProperty<>(
                            data.getValue().getIdOperation()));
        }

        if (colTaille != null) {
            colTaille.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleObjectProperty<>(
                            data.getValue().getTailleOctets()));
        }

        if (colDateCreation != null) {
            colDateCreation.setCellValueFactory(
                    data -> new javafx.beans.property.SimpleStringProperty(
                            data.getValue().getDateCreation() == null
                                    ? ""
                                    : data.getValue().getDateCreation().toString()));
        }
    }

    /**
     * Charger les documents accessibles à l'utilisateur connecté.
     */
    @FXML
    public void chargerDocuments() {

        if (utilisateurConnecte == null) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Session",
                    "Aucun utilisateur connecté.");
            return;
        }

        try {
            Long utilisateurId = utilisateurConnecte.getIdUtilisateur();
            taskRunner.submit(() -> documentService.getAllDocuments(utilisateurId), resultat -> {
                documents.setAll(resultat);
                if (lblNombreDocuments != null) lblNombreDocuments.setText("Nombre de documents : " + documents.size());
            }, e -> afficherErreur("Erreur lors du chargement des documents.", exception(e)));

        } catch (Exception e) {
            afficherErreur("Erreur lors du chargement des documents.", e);
        }
    }

    /**
     * Ouvrir le sélecteur de fichiers.
     */
    @FXML
    public void choisirFichier() {

        FileChooser fileChooser = new FileChooser();

        fileChooser.setTitle("Sélectionner un document");

        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "Documents autorisés",
                        "*.pdf", "*.png", "*.jpg", "*.jpeg", "*.csv"));

        File fichier = fileChooser.showOpenDialog(
                btnChoisirFichier != null
                        ? btnChoisirFichier.getScene().getWindow()
                        : null);

        if (fichier != null) {
            fichierSelectionne = fichier;

            if (lblFichierSelectionne != null) {
                lblFichierSelectionne.setText(fichier.getName());
            }
        }
    }

    /**
     * Ajouter un document associé à une opération.
     */
    @FXML
    public void ajouterDocument() {

        if (utilisateurConnecte == null) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Session",
                    "Veuillez vous connecter avant d'ajouter un document.");
            return;
        }

        if (fichierSelectionne == null) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Fichier obligatoire",
                    "Veuillez sélectionner un fichier.");
            return;
        }

        String typeDocument = txtTypeDocument == null
                ? ""
                : txtTypeDocument.getText().trim();

        String typeOperation = cmbTypeOperation == null
                ? null
                : cmbTypeOperation.getValue();

        String idTexte = txtIdOperation == null
                ? ""
                : txtIdOperation.getText().trim();

        if (typeDocument.isBlank()
                || typeOperation == null
                || idTexte.isBlank()) {

            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Champs obligatoires",
                    "Veuillez remplir tous les champs.");
            return;
        }

        Long idOperation;

        try {
            idOperation = Long.parseLong(idTexte);

            if (idOperation <= 0) {
                throw new NumberFormatException();
            }

        } catch (NumberFormatException e) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Identifiant invalide",
                    "L'identifiant de l'opération doit être un nombre positif.");
            return;
        }

        try {
            Path cheminSource = fichierSelectionne.toPath();
            Long utilisateurId = utilisateurConnecte.getIdUtilisateur();
            taskRunner.submit(() -> {
                documentService.attachDocument(utilisateurId, cheminSource, typeDocument, typeOperation, idOperation);
                return documentService.getAllDocuments(utilisateurId);
            }, resultat -> {
                documents.setAll(resultat);
                if (lblNombreDocuments != null) lblNombreDocuments.setText("Nombre de documents : " + documents.size());
                afficherAlerte(Alert.AlertType.INFORMATION, "Succès", "Le document a été ajouté avec succès.");
                viderFormulaire();
            }, e -> afficherErreur("Impossible d'ajouter le document.", exception(e)));

        } catch (Exception e) {
            afficherErreur("Impossible d'ajouter le document.", e);
        }
    }

    /**
     * Ouvrir le document sélectionné.
     */
    @FXML
    public void ouvrirDocument() {

        if (utilisateurConnecte == null) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Session",
                    "Aucun utilisateur connecté.");
            return;
        }

        Document document = tableDocuments == null
                ? null
                : tableDocuments.getSelectionModel().getSelectedItem();

        if (document == null) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Sélection",
                    "Veuillez sélectionner un document.");
            return;
        }

        try {
            Long utilisateurId = utilisateurConnecte.getIdUtilisateur();
            Long documentId = document.getIdDocument();
            taskRunner.submit(() -> documentService.getDocumentPath(utilisateurId, documentId), chemin -> {
            if (chemin.isEmpty()) {
                afficherAlerte(
                        Alert.AlertType.WARNING,
                        "Document introuvable",
                        "Le fichier associé à ce document est introuvable.");
                return;
            }

            if (!Desktop.isDesktopSupported()) {
                afficherAlerte(
                        Alert.AlertType.WARNING,
                        "Ouverture impossible",
                        "L'ouverture automatique des fichiers n'est pas disponible.");
                return;
            }

            try { Desktop.getDesktop().open(chemin.get().toFile()); }
            catch (IOException e) { afficherErreur("Impossible d'ouvrir le document.", e); }
            }, e -> afficherErreur("Impossible d'ouvrir le document.", exception(e)));
        } catch (RuntimeException e) {
            afficherErreur("Impossible d'ouvrir le document.", e);
        }
    }

    /**
     * Vider le formulaire.
     */
    @FXML
    public void viderFormulaire() {

        fichierSelectionne = null;

        if (txtTypeDocument != null) {
            txtTypeDocument.clear();
        }

        if (txtIdOperation != null) {
            txtIdOperation.clear();
        }

        if (cmbTypeOperation != null) {
            cmbTypeOperation.getSelectionModel().clearSelection();
        }

        if (lblFichierSelectionne != null) {
            lblFichierSelectionne.setText("Aucun fichier sélectionné");
        }
    }

    private void afficherErreur(String message, Exception e) {
        afficherAlerte(
                Alert.AlertType.ERROR,
                "Erreur",
                message + "\n" + e.getMessage());
    }

    private void afficherAlerte(
            Alert.AlertType type,
            String titre,
            String message) {

        Alert alert = new Alert(type);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private static Exception exception(Throwable throwable) {
        return throwable instanceof Exception e ? e : new RuntimeException(throwable);
    }
}
