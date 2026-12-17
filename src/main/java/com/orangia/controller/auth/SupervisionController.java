package com.orangia.controller.auth;

import com.orangia.model.Ferme;
import com.orangia.model.Ouvrier;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.FermeService;
import com.orangia.service.OuvrierService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TextField;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Supervision globale en lecture seule de l'espace Administrateur.
 *
 * <p>Les fermes et les ouvriers sont fournis par {@link FermeService} et
 * {@link OuvrierService}. Le contrôleur ne réalise aucune écriture et se limite
 * à filtrer et afficher les données reçues.</p>
 */
public class SupervisionController implements TaskScopedController {

    @FXML private LineChart<String, Number> fermesChart;
    @FXML private CategoryAxis fermeAxis;
    @FXML private NumberAxis fermeValueAxis;
    @FXML private Label fermesEmptyLabel;

    @FXML private LineChart<String, Number> ouvriersChart;
    @FXML private CategoryAxis ouvrierAxis;
    @FXML private NumberAxis ouvrierValueAxis;
    @FXML private Label ouvriersEmptyLabel;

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
        configurerGraphiques();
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
            fermes.setAll(donnees == null ? List.of() : donnees.fermes());
            ouvriers.setAll(donnees == null ? List.of() : donnees.ouvriers());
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

    private void configurerGraphiques() {
        configurerGraphique(fermesChart, fermeValueAxis, false);
        configurerGraphique(ouvriersChart, ouvrierValueAxis, true);
    }

    private void configurerGraphique(LineChart<String, Number> chart, NumberAxis valueAxis, boolean legende) {
        if (chart == null) return;
        chart.setAnimated(false);
        chart.setCreateSymbols(true);
        chart.setLegendVisible(legende);
        chart.setMinHeight(250);
        chart.setPrefHeight(330);
        chart.setMaxWidth(Double.MAX_VALUE);
        if (valueAxis != null) valueAxis.setForceZeroInRange(true);
    }

    private void appliquerFiltre() {
        String requete = rechercheField == null ? null : rechercheField.getText();
        String filtre = requete == null ? "" : requete.trim().toLowerCase(Locale.ROOT);

        fermesFiltrees.setPredicate(ferme -> ferme != null && (filtre.isEmpty()
                || contient(ferme.getCodeFerme(), filtre)
                || contient(ferme.getNomFerme(), filtre)
                || contient(ferme.getLocalisation(), filtre)
                || contient(ferme.getStatut(), filtre)));

        ouvriersFiltres.setPredicate(ouvrier -> ouvrier != null && (filtre.isEmpty()
                || contient(ouvrier.getCodeOuvrier(), filtre)
                || contient(ouvrier.getNom(), filtre)
                || contient(ouvrier.getPrenom(), filtre)
                || contient(ouvrier.getPoste(), filtre)
                || contient(ouvrier.getCategorieOuvrier(), filtre)
                || contient(ouvrier.getStatut(), filtre)));

        mettreAJourTotaux();
        mettreAJourGraphiques();
    }

    private void mettreAJourGraphiques() {
        afficherGraphiqueFermes();
        afficherGraphiqueOuvriers();
    }

    private void afficherGraphiqueFermes() {
        if (fermesChart == null) return;
        fermesChart.getData().clear();
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName("Superficie (ha)");
        List<Ferme> ordonnees = fermesFiltrees.stream()
                .filter(ferme -> ferme.getSuperficie() != null)
                .sorted(Comparator.comparing(ferme -> texte(ferme.getNomFerme()), String.CASE_INSENSITIVE_ORDER))
                .toList();
        for (Ferme ferme : ordonnees) {
            String nom = texte(ferme.getNomFerme());
            XYChart.Data<String, Number> point = new XYChart.Data<>(nom, ferme.getSuperficie().doubleValue());
            point.nodeProperty().addListener((observable, before, node) -> {
                if (node != null) {
                    String details = texte(ferme.getCodeFerme()) + " · " + texte(ferme.getLocalisation())
                            + " · " + texte(ferme.getStatut());
                    Tooltip.install(node, new Tooltip(nom + "\n" + details + "\nSuperficie : "
                            + formatNombre(ferme.getSuperficie()) + " ha"));
                }
            });
            serie.getData().add(point);
        }
        if (!serie.getData().isEmpty()) fermesChart.getData().add(serie);
        boolean hasData = !serie.getData().isEmpty();
        fermesChart.setVisible(hasData);
        fermesChart.setManaged(hasData);
        fermesEmptyLabel.setVisible(!hasData);
        fermesEmptyLabel.setManaged(!hasData);
        if (!hasData) fermesEmptyLabel.setText(fermesFiltrees.isEmpty()
                ? "Aucune ferme ne correspond à votre recherche."
                : "La superficie n’est pas renseignée pour les fermes filtrées.");
    }

    private void afficherGraphiqueOuvriers() {
        if (ouvriersChart == null) return;
        ouvriersChart.getData().clear();
        List<String> categories = ouvriersFiltres.stream()
                .map(ouvrier -> texte(ouvrier.getCategorieOuvrier()).isBlank()
                        ? "Non renseignée" : texte(ouvrier.getCategorieOuvrier()))
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        String[] statuts = {"ACTIF", "INACTIF"};
        String[] libelles = {"Actifs", "Inactifs"};
        for (int index = 0; index < statuts.length; index++) {
            String statut = statuts[index];
            String libelle = libelles[index];
            XYChart.Series<String, Number> serie = new XYChart.Series<>();
            serie.setName(libelle);
            for (String categorie : categories) {
                long effectif = ouvriersFiltres.stream().filter(ouvrier -> {
                    String cat = texte(ouvrier.getCategorieOuvrier()).isBlank()
                            ? "Non renseignée" : texte(ouvrier.getCategorieOuvrier());
                    return cat.equals(categorie) && statut.equalsIgnoreCase(texte(ouvrier.getStatut()));
                }).count();
                XYChart.Data<String, Number> point = new XYChart.Data<>(categorie, effectif);
                point.nodeProperty().addListener((observable, before, node) -> {
                    if (node != null) Tooltip.install(node,
                            new Tooltip(categorie + " · " + libelle + " : " + effectif));
                });
                serie.getData().add(point);
            }
            if (!serie.getData().isEmpty()) ouvriersChart.getData().add(serie);
        }
        boolean hasData = !categories.isEmpty();
        ouvriersChart.setVisible(hasData);
        ouvriersChart.setManaged(hasData);
        ouvriersEmptyLabel.setVisible(!hasData);
        ouvriersEmptyLabel.setManaged(!hasData);
        if (!hasData) ouvriersEmptyLabel.setText("Aucun ouvrier ne correspond à votre recherche.");
    }

    private void mettreAJourTotaux() {
        if (nombreFermesLabel != null) {
            nombreFermesLabel.setText(String.valueOf(fermesFiltrees.size()));
        }
        if (nombreOuvriersLabel != null) {
            nombreOuvriersLabel.setText(String.valueOf(ouvriersFiltres.size()));
        }
    }

    private static String formatNombre(BigDecimal valeur) {
        return NumberFormat.getNumberInstance(Locale.FRANCE).format(valeur);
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
        private DonneesSupervision {
            fermes = fermes == null ? List.of() : fermes.stream().filter(Objects::nonNull).toList();
            ouvriers = ouvriers == null ? List.of() : ouvriers.stream().filter(Objects::nonNull).toList();
        }
    }
}
