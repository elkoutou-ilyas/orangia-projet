package com.orangia.controller.auth;

import com.orangia.model.Ferme;
import com.orangia.model.Ouvrier;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.FermeService;
import com.orangia.service.OuvrierService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * Supervision globale en lecture seule de l'espace Administrateur.
 *
 * <p>Les fermes et les ouvriers sont fournis par {@link FermeService} et
 * {@link OuvrierService}. Le contrôleur ne réalise aucune écriture et se limite
 * à filtrer et afficher les données reçues.</p>
 */
public class SupervisionController implements TaskScopedController {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private TableView<Ferme> fermesTable;

    @FXML
    private TableColumn<Ferme, String> fermeCodeColumn;

    @FXML
    private TableColumn<Ferme, String> fermeNomColumn;

    @FXML
    private TableColumn<Ferme, String> fermeLocalisationColumn;

    @FXML
    private TableColumn<Ferme, String> fermeSuperficieColumn;

    @FXML
    private TableColumn<Ferme, String> fermeStatutColumn;

    @FXML
    private TableView<Ouvrier> ouvriersTable;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierCodeColumn;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierNomColumn;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierPrenomColumn;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierPosteColumn;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierCategorieColumn;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierStatutColumn;

    @FXML
    private TableColumn<Ouvrier, String> ouvrierEmbaucheColumn;

    @FXML
    private TextField rechercheField;

    @FXML
    private Label nombreFermesLabel;

    @FXML
    private Label nombreOuvriersLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private Button rafraichirButton;

    private FermeService fermeService;
    private OuvrierService ouvrierService;
    private AuthorizationService authorizationService;
    private DatabaseTaskRunner taskRunner;

    private final ObservableList<Ferme> fermes = FXCollections.observableArrayList();
    private final ObservableList<Ouvrier> ouvriers = FXCollections.observableArrayList();
    private final FilteredList<Ferme> fermesFiltrees = new FilteredList<>(fermes, f -> true);
    private final FilteredList<Ouvrier> ouvriersFiltres = new FilteredList<>(ouvriers, o -> true);

    public SupervisionController() {
    }

    public SupervisionController(FermeService fermeService,
                                 OuvrierService ouvrierService,
                                 AuthorizationService authorizationService) {
        setFermeService(fermeService);
        setOuvrierService(ouvrierService);
        setAuthorizationService(authorizationService);
    }

    @FXML
    public void initialize() {
        configurerTables();
        if (rechercheField != null) {
            rechercheField.textProperty().addListener((observable, ancien, nouveau) -> appliquerFiltre());
        }
        afficherMessage(null, false);
    }

    public void setFermeService(FermeService fermeService) {
        this.fermeService = Objects.requireNonNull(fermeService, "FermeService obligatoire.");
    }

    public void setOuvrierService(OuvrierService ouvrierService) {
        this.ouvrierService = Objects.requireNonNull(ouvrierService, "OuvrierService obligatoire.");
    }

    public void setAuthorizationService(AuthorizationService authorizationService) {
        this.authorizationService = Objects.requireNonNull(
                authorizationService, "AuthorizationService obligatoire.");
    }

    @Override
    public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) {
        this.taskRunner = Objects.requireNonNull(taskRunner, "DatabaseTaskRunner obligatoire.");
    }

    /**
     * Recharge les données de supervision.
     */
    public void rafraichir() {
        if (fermeService == null || ouvrierService == null || authorizationService == null) {
            afficherMessage("Supervision non configurée : services indisponibles.", true);
            return;
        }

        if (rafraichirButton != null) {
            rafraichirButton.setDisable(true);
        }
        afficherMessage("Chargement des données de supervision…", false);

        Task<DonneesSupervision> tache = new Task<>() {
            @Override
            protected DonneesSupervision call() {
                UserSession session = authorizationService.requireAdmin();
                List<Ferme> listeFermes = fermeService.consulterFermes(
                        session.role(), session.idFerme());
                List<Ouvrier> listeOuvriers = ouvrierService.listerTous();
                return new DonneesSupervision(listeFermes, listeOuvriers);
            }
        };

        tache.setOnSucceeded(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            DonneesSupervision donnees = tache.getValue();
            fermes.setAll(donnees.fermes());
            ouvriers.setAll(donnees.ouvriers());
            appliquerFiltre();
            mettreAJourTotaux();
            afficherMessage("Supervision actualisée.", false);
        });

        tache.setOnFailed(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        if (taskRunner == null) {
            if (rafraichirButton != null) rafraichirButton.setDisable(false);
            afficherMessage("Supervision non configurée : exécuteur indisponible.", true);
            return;
        }
        taskRunner.execute(tache);
    }

    @FXML
    private void handleRafraichir() {
        rafraichir();
    }

    private void configurerTables() {
        if (fermesTable != null) {
            fermeCodeColumn = colonneFerme(fermeCodeColumn, "Code", Ferme::getCodeFerme);
            fermeNomColumn = colonneFerme(fermeNomColumn, "Nom", Ferme::getNomFerme);
            fermeLocalisationColumn = colonneFerme(
                    fermeLocalisationColumn, "Localisation", Ferme::getLocalisation);
            fermeSuperficieColumn = colonneFerme(
                    fermeSuperficieColumn, "Superficie (ha)", f -> decimal(f.getSuperficie()));
            fermeStatutColumn = colonneFerme(fermeStatutColumn, "Statut", Ferme::getStatut);
            fermesTable.setItems(fermesFiltrees);
        }

        if (ouvriersTable != null) {
            ouvrierCodeColumn = colonneOuvrier(ouvrierCodeColumn, "Code", Ouvrier::getCodeOuvrier);
            ouvrierNomColumn = colonneOuvrier(ouvrierNomColumn, "Nom", Ouvrier::getNom);
            ouvrierPrenomColumn = colonneOuvrier(ouvrierPrenomColumn, "Prénom", Ouvrier::getPrenom);
            ouvrierPosteColumn = colonneOuvrier(ouvrierPosteColumn, "Poste", Ouvrier::getPoste);
            ouvrierCategorieColumn = colonneOuvrier(
                    ouvrierCategorieColumn, "Catégorie", Ouvrier::getCategorieOuvrier);
            ouvrierStatutColumn = colonneOuvrier(ouvrierStatutColumn, "Statut", Ouvrier::getStatut);
            ouvrierEmbaucheColumn = colonneOuvrier(
                    ouvrierEmbaucheColumn, "Embauche", o -> date(o.getDateEmbauche()));
            ouvriersTable.setItems(ouvriersFiltres);
        }
    }

    private TableColumn<Ferme, String> colonneFerme(
            TableColumn<Ferme, String> existante,
            String titre,
            Function<Ferme, String> extracteur) {
        TableColumn<Ferme, String> colonne = existante != null ? existante : new TableColumn<>(titre);
        colonne.setCellValueFactory(cell -> new ReadOnlyStringWrapper(texte(extracteur.apply(cell.getValue()))));
        if (fermesTable != null && !fermesTable.getColumns().contains(colonne)) {
            fermesTable.getColumns().add(colonne);
        }
        return colonne;
    }

    private TableColumn<Ouvrier, String> colonneOuvrier(
            TableColumn<Ouvrier, String> existante,
            String titre,
            Function<Ouvrier, String> extracteur) {
        TableColumn<Ouvrier, String> colonne = existante != null ? existante : new TableColumn<>(titre);
        colonne.setCellValueFactory(cell -> new ReadOnlyStringWrapper(texte(extracteur.apply(cell.getValue()))));
        if (ouvriersTable != null && !ouvriersTable.getColumns().contains(colonne)) {
            ouvriersTable.getColumns().add(colonne);
        }
        return colonne;
    }

    private void appliquerFiltre() {
        String requete = rechercheField == null ? null : rechercheField.getText();
        String filtre = requete == null ? "" : requete.trim().toLowerCase(Locale.ROOT);

        fermesFiltrees.setPredicate(ferme -> filtre.isEmpty()
                || contient(ferme.getCodeFerme(), filtre)
                || contient(ferme.getNomFerme(), filtre)
                || contient(ferme.getLocalisation(), filtre)
                || contient(ferme.getStatut(), filtre));

        ouvriersFiltres.setPredicate(ouvrier -> filtre.isEmpty()
                || contient(ouvrier.getCodeOuvrier(), filtre)
                || contient(ouvrier.getNom(), filtre)
                || contient(ouvrier.getPrenom(), filtre)
                || contient(ouvrier.getPoste(), filtre)
                || contient(ouvrier.getCategorieOuvrier(), filtre)
                || contient(ouvrier.getStatut(), filtre));

        mettreAJourTotaux();
    }

    private void mettreAJourTotaux() {
        if (nombreFermesLabel != null) {
            nombreFermesLabel.setText(String.valueOf(fermesFiltrees.size()));
        }
        if (nombreOuvriersLabel != null) {
            nombreOuvriersLabel.setText(String.valueOf(ouvriersFiltres.size()));
        }
    }

    private static String decimal(BigDecimal valeur) {
        return valeur == null ? "" : valeur.stripTrailingZeros().toPlainString();
    }

    private static String date(LocalDate valeur) {
        return valeur == null ? "" : FORMAT_DATE.format(valeur);
    }

    private static boolean contient(String valeur, String filtre) {
        return valeur != null && valeur.toLowerCase(Locale.ROOT).contains(filtre);
    }

    private static String texte(String valeur) {
        return valeur == null ? "" : valeur;
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue lors du chargement de la supervision.";
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue lors du chargement de la supervision."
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

    private record DonneesSupervision(List<Ferme> fermes, List<Ouvrier> ouvriers) {
    }
}
