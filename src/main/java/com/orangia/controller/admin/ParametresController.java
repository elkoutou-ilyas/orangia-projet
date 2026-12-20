package com.orangia.controller.admin;

import com.orangia.exception.BusinessException;
import com.orangia.model.ParametreSysteme;
import com.orangia.security.AuthorizationService;
import com.orangia.security.RoleAccess.Permission;
import com.orangia.service.ParametreSystemeService;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.validation.InputValidator;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Gestion des paramètres système ORANGIA pour l'espace Administrateur.
 *
 * <p>Les validations métier (horaires cohérents, au moins un jour de repos,
 * montants positifs) et l'audit sont pris en charge par
 * {@link ParametreSystemeService}. Le contrôleur ne fait que collecter et
 * présenter les valeurs.</p>
 */
public class ParametresController implements TaskScopedController {

    private static final DateTimeFormatter FORMAT_HEURE = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FORMAT_DATE_HEURE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private TextField heureDebutField;

    @FXML
    private TextField heureFinField;

    @FXML
    private CheckBox lundiCheckBox;

    @FXML
    private CheckBox mardiCheckBox;

    @FXML
    private CheckBox mercrediCheckBox;

    @FXML
    private CheckBox jeudiCheckBox;

    @FXML
    private CheckBox vendrediCheckBox;

    @FXML
    private CheckBox samediCheckBox;

    @FXML
    private CheckBox dimancheCheckBox;

    @FXML
    private TextField primeCabranField;

    @FXML
    private TextField absencesMaxField;

    @FXML
    private TextField tauxHoraireField;

    @FXML
    private TextField tauxJournalierField;

    @FXML
    private TextField heuresTravailJourField;

    @FXML
    private Button enregistrerHorairesButton;

    @FXML
    private Button enregistrerJoursReposButton;

    @FXML
    private Button enregistrerPrimeButton;

    @FXML
    private Button enregistrerTauxButton;

    @FXML
    private Button rafraichirButton;

    @FXML
    private TableView<ParametreSysteme> parametresTable;

    @FXML
    private TableColumn<ParametreSysteme, String> cleColumn;

    @FXML
    private TableColumn<ParametreSysteme, String> valeurColumn;

    @FXML
    private TableColumn<ParametreSysteme, String> descriptionColumn;

    @FXML
    private TableColumn<ParametreSysteme, String> dateModificationColumn;

    @FXML
    private Label messageLabel;

    private ParametreSystemeService parametreService;
    private AuthorizationService authorizationService;
    private DatabaseTaskRunner taskRunner;
    private Runnable onOuvrirSauvegardes = () -> { };
    private final ObservableList<ParametreSysteme> parametres = FXCollections.observableArrayList();

    public ParametresController() {
    }

    public ParametresController(ParametreSystemeService parametreService,
                                AuthorizationService authorizationService) {
        setParametreService(parametreService);
        setAuthorizationService(authorizationService);
    }

    @FXML
    public void initialize() {
        configurerColonnes();
        if (parametresTable != null) {
            parametresTable.setItems(parametres);
        }
        afficherMessage(null, false);
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    public void setParametreService(ParametreSystemeService parametreService) {
        this.parametreService = Objects.requireNonNull(
                parametreService, "ParametreSystemeService obligatoire.");
    }

    public void setAuthorizationService(AuthorizationService authorizationService) {
        this.authorizationService = Objects.requireNonNull(
                authorizationService, "AuthorizationService obligatoire.");
    }

    public void setOnOuvrirSauvegardes(Runnable action) {
        onOuvrirSauvegardes = action == null ? () -> { } : action;
    }

    @FXML
    private void ouvrirSauvegardes() {
        onOuvrirSauvegardes.run();
    }

    /**
     * Recharge les paramètres typés et la liste complète des paramètres.
     */
    public void charger() {
        if (parametreService == null || authorizationService == null) {
            afficherMessage("Paramètres non configurés : services indisponibles.", true);
            return;
        }

        if (rafraichirButton != null) {
            rafraichirButton.setDisable(true);
        }
        afficherMessage("Chargement des paramètres…", false);

        Task<ParametresCharge> tache = new Task<>() {
            @Override
            protected ParametresCharge call() {
                authorizationService.requirePermission(Permission.PARAMETRES_GERER);
                ParametresTravailSnapshot snapshot = parametreService.getParametresTravailSnapshot();
                List<ParametreSysteme> tous = parametreService.listerTous();
                return new ParametresCharge(snapshot, tous);
            }
        };

        tache.setOnSucceeded(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            ParametresCharge charge = tache.getValue();
            appliquerSnapshot(charge.snapshot());
            parametres.setAll(charge.parametres());
            afficherMessage("Paramètres chargés.", false);
        });

        tache.setOnFailed(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-parametres");
    }

    @FXML
    private void handleEnregistrerHoraires() {
        try {
            LocalTime debut = InputValidator.parseTime(valeur(heureDebutField), "heure de début");
            LocalTime fin = InputValidator.parseTime(valeur(heureFinField), "heure de fin");
            executerMiseAJour(() -> parametreService.updateHorairesTravail(debut, fin),
                    "Horaires de travail enregistrés.");
        } catch (IllegalArgumentException e) {
            afficherMessage(e.getMessage(), true);
        }
    }

    @FXML
    private void handleEnregistrerJoursRepos() {
        try {
            Set<DayOfWeek> jours = lireJoursRepos();
            if (jours.isEmpty()) {
                throw new BusinessException("Au moins un jour de repos doit être sélectionné.");
            }
            executerMiseAJour(() -> parametreService.updateJoursRepos(jours),
                    "Jours de repos enregistrés.");
        } catch (IllegalArgumentException | BusinessException e) {
            afficherMessage(e.getMessage(), true);
        }
    }

    @FXML
    private void handleEnregistrerPrime() {
        try {
            BigDecimal montant = lireMontant(primeCabranField, "montant de la prime Cabran");
            int absencesMax = lireEntier(absencesMaxField, "seuil d'absences injustifiées");
            executerMiseAJour(() -> parametreService.updatePrimeCabran(montant, absencesMax),
                    "Prime Cabran enregistrée.");
        } catch (IllegalArgumentException | BusinessException e) {
            afficherMessage(e.getMessage(), true);
        }
    }

    @FXML
    private void handleEnregistrerTaux() {
        try {
            BigDecimal tauxHoraire = lireMontant(tauxHoraireField, "taux horaire (DH/h)");
            BigDecimal tauxJournalier = lireMontant(tauxJournalierField, "taux journalier (DH/jour)");
            BigDecimal heuresJour = lireMontant(heuresTravailJourField, "heures de travail par jour");
            executerMiseAJour(() -> parametreService.updateTauxRemuneration(tauxHoraire, tauxJournalier, heuresJour),
                    "Taux horaire (" + tauxHoraire.stripTrailingZeros().toPlainString()
                            + " DH/h), taux journalier et heures requises enregistrés.");
        } catch (IllegalArgumentException | BusinessException e) {
            afficherMessage(e.getMessage(), true);
        }
    }

    @FXML
    private void handleRafraichir() {
        charger();
    }

    private void executerMiseAJour(Runnable action, String messageSucces) {
        if (parametreService == null) {
            afficherMessage("Service de paramètres indisponible.", true);
            return;
        }
        desactiverActions(true);
        afficherMessage("Enregistrement en cours…", false);

        Task<Void> tache = new Task<>() {
            @Override
            protected Void call() {
                action.run();
                return null;
            }
        };

        tache.setOnSucceeded(event -> {
            desactiverActions(false);
            afficherMessage(messageSucces, false);
            charger();
        });

        tache.setOnFailed(event -> {
            desactiverActions(false);
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-parametres-maj");
    }

    private void appliquerSnapshot(ParametresTravailSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        if (heureDebutField != null) {
            heureDebutField.setText(formaterHeure(snapshot.heureDebutTravail()));
        }
        if (heureFinField != null) {
            heureFinField.setText(formaterHeure(snapshot.heureFinTravail()));
        }
        appliquerJoursRepos(snapshot.joursRepos());
        if (primeCabranField != null) {
            primeCabranField.setText(snapshot.primeCabran() == null
                    ? ""
                    : snapshot.primeCabran().stripTrailingZeros().toPlainString());
        }
        if (absencesMaxField != null) {
            absencesMaxField.setText(String.valueOf(snapshot.nombreAbsencesMaxPrimeCabran()));
        }
        if (tauxHoraireField != null) {
            tauxHoraireField.setText(snapshot.tauxHoraire() == null
                    ? "" : snapshot.tauxHoraire().stripTrailingZeros().toPlainString());
        }
        if (tauxJournalierField != null) {
            tauxJournalierField.setText(snapshot.tauxJournalier() == null
                    ? "" : snapshot.tauxJournalier().stripTrailingZeros().toPlainString());
        }
        if (heuresTravailJourField != null) {
            heuresTravailJourField.setText(snapshot.heuresTravailJour() == null
                    ? "" : snapshot.heuresTravailJour().stripTrailingZeros().toPlainString());
        }
    }

    private void appliquerJoursRepos(Set<DayOfWeek> jours) {
        Set<DayOfWeek> repos = jours == null ? Set.of() : jours;
        if (lundiCheckBox != null) {
            lundiCheckBox.setSelected(repos.contains(DayOfWeek.MONDAY));
        }
        if (mardiCheckBox != null) {
            mardiCheckBox.setSelected(repos.contains(DayOfWeek.TUESDAY));
        }
        if (mercrediCheckBox != null) {
            mercrediCheckBox.setSelected(repos.contains(DayOfWeek.WEDNESDAY));
        }
        if (jeudiCheckBox != null) {
            jeudiCheckBox.setSelected(repos.contains(DayOfWeek.THURSDAY));
        }
        if (vendrediCheckBox != null) {
            vendrediCheckBox.setSelected(repos.contains(DayOfWeek.FRIDAY));
        }
        if (samediCheckBox != null) {
            samediCheckBox.setSelected(repos.contains(DayOfWeek.SATURDAY));
        }
        if (dimancheCheckBox != null) {
            dimancheCheckBox.setSelected(repos.contains(DayOfWeek.SUNDAY));
        }
    }

    private Set<DayOfWeek> lireJoursRepos() {
        EnumSet<DayOfWeek> jours = EnumSet.noneOf(DayOfWeek.class);
        ajouterJour(jours, lundiCheckBox, DayOfWeek.MONDAY);
        ajouterJour(jours, mardiCheckBox, DayOfWeek.TUESDAY);
        ajouterJour(jours, mercrediCheckBox, DayOfWeek.WEDNESDAY);
        ajouterJour(jours, jeudiCheckBox, DayOfWeek.THURSDAY);
        ajouterJour(jours, vendrediCheckBox, DayOfWeek.FRIDAY);
        ajouterJour(jours, samediCheckBox, DayOfWeek.SATURDAY);
        ajouterJour(jours, dimancheCheckBox, DayOfWeek.SUNDAY);
        return jours;
    }

    private static void ajouterJour(Set<DayOfWeek> jours, CheckBox checkBox, DayOfWeek jour) {
        if (checkBox != null && checkBox.isSelected()) {
            jours.add(jour);
        }
    }

    private void configurerColonnes() {
        if (parametresTable == null) {
            return;
        }
        cleColumn = colonne(cleColumn, "Clé", ParametreSysteme::getCle);
        valeurColumn = colonne(valeurColumn, "Valeur", ParametreSysteme::getValeur);
        descriptionColumn = colonne(descriptionColumn, "Description", ParametreSysteme::getDescription);
        dateModificationColumn = colonne(dateModificationColumn, "Dernière modification",
                p -> formater(p.getDateModification()));
    }

    private TableColumn<ParametreSysteme, String> colonne(
            TableColumn<ParametreSysteme, String> existante,
            String titre,
            Function<ParametreSysteme, String> extracteur) {
        TableColumn<ParametreSysteme, String> colonne = existante != null
                ? existante
                : new TableColumn<>(titre);
        colonne.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                texte(extracteur.apply(cell.getValue()))));
        if (parametresTable != null && !parametresTable.getColumns().contains(colonne)) {
            parametresTable.getColumns().add(colonne);
        }
        return colonne;
    }

    private void desactiverActions(boolean desactiver) {
        if (enregistrerHorairesButton != null) {
            enregistrerHorairesButton.setDisable(desactiver);
        }
        if (enregistrerJoursReposButton != null) {
            enregistrerJoursReposButton.setDisable(desactiver);
        }
        if (enregistrerPrimeButton != null) {
            enregistrerPrimeButton.setDisable(desactiver);
        }
        if (enregistrerTauxButton != null) {
            enregistrerTauxButton.setDisable(desactiver);
        }
        if (rafraichirButton != null) {
            rafraichirButton.setDisable(desactiver);
        }
    }

    private static BigDecimal lireMontant(TextField champ, String libelle) {
        String valeur = valeur(champ);
        if (valeur == null || valeur.isBlank()) {
            throw new BusinessException("Le champ « " + libelle + " » est obligatoire.");
        }
        try {
            return new BigDecimal(valeur.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException("Le champ « " + libelle + " » doit être un montant valide.");
        }
    }

    private static int lireEntier(TextField champ, String libelle) {
        String valeur = valeur(champ);
        if (valeur == null || valeur.isBlank()) {
            throw new BusinessException("Le champ « " + libelle + " » est obligatoire.");
        }
        try {
            return Integer.parseInt(valeur.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException("Le champ « " + libelle + " » doit être un nombre entier.");
        }
    }

    private static String formaterHeure(LocalTime heure) {
        return heure == null ? "" : FORMAT_HEURE.format(heure);
    }

    private static String formater(OffsetDateTime valeur) {
        return valeur == null ? "" : FORMAT_DATE_HEURE.format(valeur);
    }

    private static String valeur(TextField champ) {
        return champ == null ? null : champ.getText();
    }

    private static String texte(String valeur) {
        return valeur == null ? "" : valeur;
    }

    private void demarrer(Task<?> tache, String nom) {
        taskRunner.execute(tache);
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue lors de la gestion des paramètres.";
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
                ? "Une erreur inattendue est survenue lors de la gestion des paramètres."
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

    private record ParametresCharge(ParametresTravailSnapshot snapshot,
                                    List<ParametreSysteme> parametres) {
    }
}
