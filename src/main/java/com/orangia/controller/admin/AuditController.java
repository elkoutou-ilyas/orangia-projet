package com.orangia.controller.admin;

import com.orangia.exception.BusinessException;
import com.orangia.model.JournalAction;
import com.orangia.model.Utilisateur;
import com.orangia.service.AuditService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Consultation du journal d'audit pour l'espace Administrateur.
 *
 * <p>Le journal est strictement en lecture seule. Toute la recherche, le contrôle
 * de permission et la limitation du nombre de résultats sont appliqués par
 * {@link AuditService}.</p>
 */
public class AuditController implements TaskScopedController {

    private static final DateTimeFormatter FORMAT_DATE_HEURE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private TextField idUtilisateurField;

    @FXML
    private TextField moduleField;

    @FXML
    private TextField typeOperationField;

    @FXML
    private TextField idOperationField;

    @FXML
    private TextField idFermeField;

    @FXML
    private DatePicker debutPicker;

    @FXML
    private DatePicker finPicker;

    @FXML
    private TextField limiteField;

    @FXML
    private TableView<JournalAction> historiqueTable;

    @FXML
    private TableColumn<JournalAction, String> dateColumn;

    @FXML
    private TableColumn<JournalAction, String> actionColumn;

    @FXML
    private TableColumn<JournalAction, String> moduleColumn;

    @FXML
    private TableColumn<JournalAction, String> typeOperationColumn;

    @FXML
    private TableColumn<JournalAction, String> utilisateurColumn;

    @FXML
    private TableColumn<JournalAction, String> descriptionColumn;

    @FXML
    private TableColumn<JournalAction, String> resultatColumn;

    @FXML
    private TableColumn<JournalAction, String> motifColumn;

    @FXML
    private Label resultatsLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private Button rechercherButton;

    @FXML
    private Button reinitialiserButton;

    private AuditService auditService;
    private DatabaseTaskRunner taskRunner;
    private final ObservableList<JournalAction> entrees = FXCollections.observableArrayList();

    public AuditController() {
    }

    public AuditController(AuditService auditService) {
        setAuditService(auditService);
    }

    @FXML
    public void initialize() {
        configurerColonnes();
        if (historiqueTable != null) {
            historiqueTable.setItems(entrees);
        }
        if (limiteField != null && (limiteField.getText() == null || limiteField.getText().isBlank())) {
            limiteField.setText(String.valueOf(AuditService.DEFAULT_LIMIT));
        }
        afficherMessage(null, false);
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    public void setAuditService(AuditService auditService) {
        this.auditService = Objects.requireNonNull(auditService, "AuditService obligatoire.");
    }

    /**
     * Exécute une recherche avec les critères actuellement saisis.
     */
    public void rechercher() {
        if (auditService == null) {
            afficherMessage("Historique non configuré : service d'audit indisponible.", true);
            return;
        }

        final Long idUtilisateur;
        final Long idOperation;
        final Long idFerme;
        final int limite;
        try {
            idUtilisateur = lireLong(idUtilisateurField, "identifiant utilisateur");
            idOperation = lireLong(idOperationField, "identifiant d'opération");
            idFerme = lireLong(idFermeField, "identifiant de ferme");
            limite = lireLimite();
        } catch (BusinessException e) {
            afficherMessage(e.getMessage(), true);
            return;
        }

        final String module = valeur(moduleField);
        final String typeOperation = valeur(typeOperationField);
        final OffsetDateTime debut = debutPeriode(debutPicker == null ? null : debutPicker.getValue());
        final OffsetDateTime fin = finPeriode(finPicker == null ? null : finPicker.getValue());

        if (debut != null && fin != null && !debut.isBefore(fin)) {
            afficherMessage("La période sélectionnée est invalide.", true);
            return;
        }

        if (rechercherButton != null) {
            rechercherButton.setDisable(true);
        }
        afficherMessage("Recherche dans le journal d'audit…", false);

        Task<List<JournalAction>> tache = new Task<>() {
            @Override
            protected List<JournalAction> call() {
                return auditService.rechercher(
                        idUtilisateur, module, typeOperation, idOperation, idFerme,
                        debut, fin, limite);
            }
        };

        tache.setOnSucceeded(event -> {
            if (rechercherButton != null) {
                rechercherButton.setDisable(false);
            }
            List<JournalAction> resultats = tache.getValue();
            entrees.setAll(resultats == null ? List.of() : resultats);
            if (resultatsLabel != null) {
                resultatsLabel.setText(entrees.size() + " entrée(s) affichée(s).");
            }
            afficherMessage("Recherche terminée.", false);
        });

        tache.setOnFailed(event -> {
            if (rechercherButton != null) {
                rechercherButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-historique-admin");
    }

    @FXML
    private void handleRechercher() {
        rechercher();
    }

    @FXML
    private void handleReinitialiser() {
        if (idUtilisateurField != null) {
            idUtilisateurField.clear();
        }
        if (moduleField != null) {
            moduleField.clear();
        }
        if (typeOperationField != null) {
            typeOperationField.clear();
        }
        if (idOperationField != null) {
            idOperationField.clear();
        }
        if (idFermeField != null) {
            idFermeField.clear();
        }
        if (debutPicker != null) {
            debutPicker.setValue(null);
        }
        if (finPicker != null) {
            finPicker.setValue(null);
        }
        if (limiteField != null) {
            limiteField.setText(String.valueOf(AuditService.DEFAULT_LIMIT));
        }
        rechercher();
    }

    private void configurerColonnes() {
        if (historiqueTable == null) {
            return;
        }
        dateColumn = colonne(dateColumn, "Date", a -> formater(a.getDateAction()));
        actionColumn = colonne(actionColumn, "Action", JournalAction::getAction);
        moduleColumn = colonne(moduleColumn, "Module", JournalAction::getModule);
        typeOperationColumn = colonne(
                typeOperationColumn, "Type d'opération", JournalAction::getTypeOperation);
        utilisateurColumn = colonne(
                utilisateurColumn, "Utilisateur", AuditController::libelleUtilisateur);
        descriptionColumn = colonne(descriptionColumn, "Description", JournalAction::getDescription);
        resultatColumn = colonne(resultatColumn, "Résultat", JournalAction::getResultat);
        motifColumn = colonne(motifColumn, "Motif", JournalAction::getMotif);
    }

    private TableColumn<JournalAction, String> colonne(
            TableColumn<JournalAction, String> existante,
            String titre,
            Function<JournalAction, String> extracteur) {
        TableColumn<JournalAction, String> colonne = existante != null
                ? existante
                : new TableColumn<>(titre);
        colonne.setCellValueFactory(cell -> new ReadOnlyStringWrapper(texte(extracteur.apply(cell.getValue()))));
        if (historiqueTable != null && !historiqueTable.getColumns().contains(colonne)) {
            historiqueTable.getColumns().add(colonne);
        }
        return colonne;
    }

    private static String libelleUtilisateur(JournalAction action) {
        if (action == null) {
            return "—";
        }
        Utilisateur utilisateur = action.getUtilisateur();
        if (utilisateur != null) {
            String prenom = utilisateur.getPrenom() == null ? "" : utilisateur.getPrenom().trim();
            String nom = utilisateur.getNom() == null ? "" : utilisateur.getNom().trim();
            String complet = (prenom + " " + nom).trim();
            if (!complet.isEmpty()) {
                return complet;
            }
            if (utilisateur.getIdentifiant() != null) {
                return utilisateur.getIdentifiant();
            }
            if (utilisateur.getIdUtilisateur() != null) {
                return "Utilisateur #" + utilisateur.getIdUtilisateur();
            }
        }
        return action.getIdentifiantTente() == null || action.getIdentifiantTente().isBlank()
                ? "—"
                : action.getIdentifiantTente();
    }

    private static OffsetDateTime debutPeriode(LocalDate date) {
        return date == null
                ? null
                : date.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
    }

    private static OffsetDateTime finPeriode(LocalDate date) {
        return date == null
                ? null
                : date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
    }

    private static Long lireLong(TextField champ, String libelle) {
        String valeur = valeur(champ);
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        try {
            long resultat = Long.parseLong(valeur.trim());
            if (resultat <= 0) {
                throw new NumberFormatException("Valeur non positive");
            }
            return resultat;
        } catch (NumberFormatException e) {
            throw new BusinessException(
                    "Le champ « " + libelle + " » doit être un nombre entier positif.");
        }
    }

    private int lireLimite(TextField champ) {
        String valeur = valeur(champ);
        if (valeur == null || valeur.isBlank()) {
            return AuditService.DEFAULT_LIMIT;
        }
        try {
            int resultat = Integer.parseInt(valeur.trim());
            if (resultat <= 0) {
                throw new NumberFormatException("Valeur non positive");
            }
            return resultat;
        } catch (NumberFormatException e) {
            throw new BusinessException("La limite doit être un nombre entier strictement positif.");
        }
    }

    private int lireLimite() {
        return lireLimite(limiteField);
    }

    private static String valeur(TextField champ) {
        return champ == null ? null : champ.getText();
    }

    private static String texte(String valeur) {
        return valeur == null ? "" : valeur;
    }

    private static String formater(OffsetDateTime valeur) {
        return valeur == null ? "" : FORMAT_DATE_HEURE.format(valeur);
    }

    private void demarrer(Task<?> tache, String nom) {
        taskRunner.execute(tache);
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue lors de la consultation de l'historique.";
        }
        if (erreur instanceof BusinessException && erreur.getMessage() != null) {
            return erreur.getMessage();
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue lors de la consultation de l'historique."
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
}
