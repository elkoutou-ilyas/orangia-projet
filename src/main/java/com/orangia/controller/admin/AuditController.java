package com.orangia.controller.admin;

import com.orangia.exception.BusinessException;
import com.orangia.model.JournalAction;
import com.orangia.model.Utilisateur;
import com.orangia.service.AuditService;
import com.orangia.service.UtilisateurService;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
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
import javafx.scene.control.ComboBox;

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

    private record UtilisateurOption(Long id, String libelle) {
        @Override public String toString() { return libelle; }
    }

    private static final DateTimeFormatter FORMAT_DATE_HEURE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private ComboBox<UtilisateurOption> utilisateurCombo;

    @FXML
    private DatePicker debutPicker;

    @FXML
    private DatePicker finPicker;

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
    private UtilisateurService utilisateurService;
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
        afficherMessage(null, false);
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    public void setAuditService(AuditService auditService) {
        this.auditService = Objects.requireNonNull(auditService, "AuditService obligatoire.");
    }

    public void setUtilisateurService(UtilisateurService utilisateurService) {
        this.utilisateurService = Objects.requireNonNull(utilisateurService, "UtilisateurService obligatoire.");
        if (taskRunner == null) {
            afficherMessage("Chargement des utilisateurs impossible : tâches de base de données indisponibles.", true);
            return;
        }
        taskRunner.submit(utilisateurService::listerUtilisateurs, profils -> {
            if (utilisateurCombo == null) return;
            List<UtilisateurOption> options = profils.stream().map(AuditController::optionUtilisateur).toList();
            utilisateurCombo.getItems().setAll(options);
        }, erreur -> afficherMessage("Chargement des utilisateurs impossible : "
                + messageErreur(erreur), true));
    }

    /**
     * Exécute une recherche avec les critères actuellement saisis.
     */
    public void rechercher() {
        if (auditService == null) {
            afficherMessage("Historique non configuré : service d'audit indisponible.", true);
            return;
        }

        UtilisateurOption selection = utilisateurCombo == null ? null : utilisateurCombo.getValue();
        final Long idUtilisateur = selection == null ? null : selection.id();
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
                        idUtilisateur, null, null, null, null, debut, fin, AuditService.DEFAULT_LIMIT);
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
        if (utilisateurCombo != null) utilisateurCombo.getSelectionModel().clearSelection();
        if (debutPicker != null) {
            debutPicker.setValue(null);
        }
        if (finPicker != null) {
            finPicker.setValue(null);
        }
        rechercher();
    }

    private static UtilisateurOption optionUtilisateur(ProfilUtilisateur profil) {
        String nom = ((profil.prenom() == null ? "" : profil.prenom().trim()) + " "
                + (profil.nom() == null ? "" : profil.nom().trim())).trim();
        String identifiant = Objects.toString(profil.identifiant(), "");
        String role = profil.role() == null ? "" : profil.role().name();
        String libelle = nom.isEmpty() ? identifiant : nom + " — " + identifiant;
        if (!role.isBlank()) libelle += " · " + role;
        return new UtilisateurOption(profil.idUtilisateur(), libelle);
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
