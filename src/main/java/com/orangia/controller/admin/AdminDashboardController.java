package com.orangia.controller.admin;

import com.orangia.model.Utilisateur;
import com.orangia.model.DashboardChartData;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.DashboardService;
import com.orangia.util.DashboardChartFactory;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Tableau de bord de l'espace Administrateur.
 *
 * <p>Le contrôleur se contente d'afficher les indicateurs fournis par
 * {@link DashboardService}. Aucune requête SQL ni règle métier n'est écrite ici.
 * L'accès est vérifié en amont par {@link AuthorizationService}.</p>
 */
public class AdminDashboardController implements TaskScopedController {

    @FXML
    private Label administrateurLabel;

    @FXML
    private Label nombreFermesLabel;

    @FXML
    private Label nombreOuvriersLabel;

    @FXML
    private Label nombreUtilisateursActifsLabel;

    @FXML
    private Label totalRecoltesLabel;

    @FXML
    private Label totalExpeditionsLabel;

    @FXML
    private Label totalDepensesLabel;

    @FXML
    private Label demandesDepenseEnAttenteLabel;

    @FXML
    private Label stockGlobalLabel;

    @FXML private Label totalUtilisateursLabel;
    @FXML private Label utilisateursInactifsLabel;
    @FXML private Label totalParcellesLabel;

    @FXML
    private Label messageLabel;

    @FXML private GridPane chartsContainer;

    @FXML
    private Button rafraichirButton;

    @FXML
    private FlowPane kpiContainer;

    @FXML
    private VBox mainChartCard;

    @FXML
    private GridPane subChartsGrid;

    @FXML
    private VBox summaryTableCard;

    @FXML
    private LineChart<String, Number> performanceChart;

    @FXML
    private AreaChart<String, Number> recoltesAreaChart;

    @FXML
    private AreaChart<String, Number> depensesAreaChart;

    @FXML
    private PieChart repartitionPieChart;

    @FXML
    private TableView<IndicateurLigne> resumeTable;

    @FXML
    private TableColumn<IndicateurLigne, String> colModule;

    @FXML
    private TableColumn<IndicateurLigne, String> colIndicateur;

    @FXML
    private TableColumn<IndicateurLigne, String> colValeur;

    @FXML
    private TableColumn<IndicateurLigne, String> colStatut;

    private DashboardService dashboardService;
    private AuthorizationService authorizationService;
    private DatabaseTaskRunner taskRunner;

    public AdminDashboardController() {
    }

    public AdminDashboardController(DashboardService dashboardService,
                                    AuthorizationService authorizationService) {
        setDashboardService(dashboardService);
        setAuthorizationService(authorizationService);
    }

    @FXML
    public void initialize() {
        initialiserTableResume();
        installerAnimationsHover();
        afficherMessage(null, false);
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    public void setDashboardService(DashboardService dashboardService) {
        this.dashboardService = Objects.requireNonNull(
                dashboardService, "DashboardService obligatoire.");
    }

    public void setAuthorizationService(AuthorizationService authorizationService) {
        this.authorizationService = Objects.requireNonNull(
                authorizationService, "AuthorizationService obligatoire.");
    }

    /**
     * Recharge les indicateurs du tableau de bord depuis la couche Service.
     */
    public void rafraichir() {
        if (dashboardService == null || authorizationService == null) {
            afficherMessage("Tableau de bord non configuré : services indisponibles.", true);
            return;
        }

        if (rafraichirButton != null) {
            rafraichirButton.setDisable(true);
        }
        afficherMessage("Chargement des indicateurs…", false);

        Task<DashboardCharge> tache = new Task<>() {
            @Override
            protected DashboardCharge call() {
                UserSession session = authorizationService.requireAdmin();
                Utilisateur acteur = acteurDepuisSession(session);
                Map<String, Object> indicateurs =
                        dashboardService.obtenirDashboardAdministrateur(acteur);
                return new DashboardCharge(acteur, indicateurs, dashboardService.obtenirGraphiques(acteur));
            }
        };

        tache.setOnSucceeded(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            DashboardCharge charge = tache.getValue();
            Map<String, Object> indicateurs = charge == null ? null : charge.indicateurs();
            if (indicateurs == null || indicateurs.isEmpty()) {
                afficherMessage("Aucun indicateur n'a été retourné.", true);
                return;
            }
            if (administrateurLabel != null) {
                administrateurLabel.setText(libelleUtilisateur(charge.acteur()));
            }
            appliquerIndicateurs(indicateurs);
            if (chartsContainer != null) chartsContainer.getChildren().setAll(DashboardChartFactory.createUnified(
                    charge.graphiques(), List.of(
                            new DashboardChartFactory.UnitGroup("Activité plateforme", "Actions / mois", List.of(
                                    new DashboardChartFactory.Metric("monthly_activity", "Actions enregistrées", "Actions"))),
                            new DashboardChartFactory.UnitGroup("Finances", "Montant (DH) / mois", List.of(
                                    new DashboardChartFactory.Metric("monthly_finance", "Chiffre d’affaires confirmé (DH)", "Chiffre d’affaires"),
                                    new DashboardChartFactory.Metric("monthly_finance", "Dépenses enregistrées (DH)", "Dépenses"),
                                    new DashboardChartFactory.Metric("monthly_finance", "Salaires calculés (DH)", "Salaires"),
                                    new DashboardChartFactory.Metric("monthly_finance", "Résultat estimé (DH)", "Résultat estimé"))),
                            new DashboardChartFactory.UnitGroup("Expéditions et stock", "Quantité (kg) / mois", List.of(
                                    new DashboardChartFactory.Metric("monthly_logistics", "Expéditions confirmées (kg)", "Expéditions"),
                                    new DashboardChartFactory.Metric("monthly_logistics", "Stock théorique cumulé (kg)", "Stock estimé"))),
                            new DashboardChartFactory.UnitGroup("Créations", "Éléments / mois", List.of(
                                    new DashboardChartFactory.Metric("monthly_users", "Comptes créés", "Comptes"),
                                    new DashboardChartFactory.Metric("monthly_farms", "Fermes créées", "Fermes"))),
                            new DashboardChartFactory.UnitGroup("Utilisateurs actifs", "Utilisateurs / mois", List.of(
                                    new DashboardChartFactory.Metric("monthly_active_users", "Utilisateurs actifs", "Utilisateurs actifs"))))));
            afficherMessage("Indicateurs actualisés.", false);
        });

        tache.setOnFailed(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-dashboard-admin");
    }

    @FXML
    private void handleRafraichir() {
        rafraichir();
    }

    private void appliquerIndicateurs(Map<String, Object> kpi) {
        if (nombreFermesLabel != null) {
            nombreFermesLabel.setText(valeur(kpi.get("nombre_fermes")));
        }
        if (nombreOuvriersLabel != null) {
            nombreOuvriersLabel.setText(valeur(kpi.get("nombre_ouvriers")));
        }
        if (nombreUtilisateursActifsLabel != null) {
            nombreUtilisateursActifsLabel.setText(valeur(kpi.get("nombre_utilisateurs_actifs")));
        }
        if (totalRecoltesLabel != null) {
            totalRecoltesLabel.setText(valeur(kpi.get("total_recoltes_kg")) + " kg");
        }
        if (totalExpeditionsLabel != null) {
            totalExpeditionsLabel.setText(valeur(kpi.get("total_expeditions_kg")) + " kg");
        }
        if (totalDepensesLabel != null) {
            totalDepensesLabel.setText(valeur(kpi.get("total_depenses")) + " DH");
        }
        if (demandesDepenseEnAttenteLabel != null) {
            demandesDepenseEnAttenteLabel.setText(valeur(kpi.get("demandes_depense_en_attente")));
        }
        if (stockGlobalLabel != null) {
            stockGlobalLabel.setText(valeur(kpi.get("stock_global")));
        }
        if (totalUtilisateursLabel != null) totalUtilisateursLabel.setText(valeur(kpi.get("total_utilisateurs")));
        if (utilisateursInactifsLabel != null) utilisateursInactifsLabel.setText(valeur(kpi.get("utilisateurs_inactifs")));
        if (totalParcellesLabel != null) totalParcellesLabel.setText(valeur(kpi.get("total_parcelles")));
        alimenterGraphiques();
        alimenterTableResume(kpi);
        animerEntreeDashboard();
    }

    private void initialiserTableResume() {
        if (resumeTable == null) {
            return;
        }
        if (colModule != null) {
            colModule.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().module()));
        }
        if (colIndicateur != null) {
            colIndicateur.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().indicateur()));
        }
        if (colValeur != null) {
            colValeur.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().valeur()));
        }
        if (colStatut != null) {
            colStatut.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().statut()));
        }
    }

    private void alimenterGraphiques() {
        // Aucun historique agrégé par période n'est fourni par DashboardDAO.
        // Cacher les anciens graphiques évite de présenter des ratios synthétiques
        // comme s'il s'agissait de mesures réellement persistées.
        if (performanceChart != null) performanceChart.getData().clear();
        if (recoltesAreaChart != null) recoltesAreaChart.getData().clear();
        if (depensesAreaChart != null) depensesAreaChart.getData().clear();
        if (repartitionPieChart != null) repartitionPieChart.getData().clear();
        if (mainChartCard != null) {
            mainChartCard.setVisible(false);
            mainChartCard.setManaged(false);
        }
        if (subChartsGrid != null) {
            subChartsGrid.setVisible(false);
            subChartsGrid.setManaged(false);
        }
    }

    private void alimenterTableResume(Map<String, Object> kpi) {
        if (resumeTable == null) {
            return;
        }
        long enAttente = (long) nombre(kpi.get("demandes_depense_en_attente"));
        resumeTable.setItems(FXCollections.observableArrayList(
                new IndicateurLigne("Exploitation", "Fermes actives", valeur(kpi.get("nombre_fermes")), "Actif"),
                new IndicateurLigne("Ressources Humaines", "Ouvriers actifs", valeur(kpi.get("nombre_ouvriers")), "Actif"),
                new IndicateurLigne("Sécurité & Accès", "Utilisateurs actifs", valeur(kpi.get("nombre_utilisateurs_actifs")), "Actif"),
                new IndicateurLigne("Production", "Récoltes enregistrées", valeur(kpi.get("total_recoltes_kg")) + " kg", "Suivi continu"),
                new IndicateurLigne("Logistique", "Expéditions confirmées", valeur(kpi.get("total_expeditions_kg")) + " kg", "Validé"),
                new IndicateurLigne("Stock", "Stock global disponible", valeur(kpi.get("stock_global")) + " kg", "Disponible"),
                new IndicateurLigne("Finance", "Dépenses enregistrées", valeur(kpi.get("total_depenses")) + " DH", "Enregistré"),
                new IndicateurLigne("Finance", "Demandes de dépense en attente", String.valueOf(enAttente),
                        enAttente > 0 ? "À traiter" : "À jour")
        ));
    }

    private void installerAnimationsHover() {
        if (kpiContainer == null) {
            return;
        }
        for (Node card : kpiContainer.getChildren()) {
            card.setOnMouseEntered(e -> animerScale(card, 1.03, 140));
            card.setOnMouseExited(e -> animerScale(card, 1.0, 140));
        }
    }

    private void animerEntreeDashboard() {
        List<Node> cibles = new ArrayList<>();
        if (kpiContainer != null) {
            cibles.addAll(kpiContainer.getChildren());
        }
        if (mainChartCard != null) {
            cibles.add(mainChartCard);
        }
        if (subChartsGrid != null) {
            cibles.add(subChartsGrid);
        }
        if (summaryTableCard != null) {
            cibles.add(summaryTableCard);
        }

        int index = 0;
        for (Node node : cibles) {
            node.setOpacity(0);
            node.setTranslateY(16);

            FadeTransition fade = new FadeTransition(Duration.millis(340), node);
            fade.setFromValue(0);
            fade.setToValue(1);
            fade.setInterpolator(Interpolator.EASE_OUT);

            TranslateTransition slide = new TranslateTransition(Duration.millis(340), node);
            slide.setFromY(16);
            slide.setToY(0);
            slide.setInterpolator(Interpolator.EASE_OUT);

            ParallelTransition anim = new ParallelTransition(fade, slide);
            anim.setDelay(Duration.millis(index * 45L));
            anim.play();
            index++;
        }
    }

    private static void animerScale(Node node, double scale, double ms) {
        ScaleTransition st = new ScaleTransition(Duration.millis(ms), node);
        st.setToX(scale);
        st.setToY(scale);
        st.setInterpolator(Interpolator.EASE_BOTH);
        st.play();
    }

    private static double nombre(Object valeur) {
        if (valeur instanceof Number n) {
            return n.doubleValue();
        }
        if (valeur != null) {
            try {
                return Double.parseDouble(String.valueOf(valeur).trim());
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private record IndicateurLigne(String module, String indicateur, String valeur, String statut) {
    }

    private static Utilisateur acteurDepuisSession(UserSession session) {
        Utilisateur acteur = new Utilisateur();
        acteur.setIdUtilisateur(session.idUtilisateur());
        acteur.setIdentifiant(session.identifiant());
        acteur.setRole(session.role());
        acteur.setIdFerme(session.idFerme());
        acteur.setStatut(session.statut());
        acteur.setNom(session.nom());
        acteur.setPrenom(session.prenom());
        return acteur;
    }

    private static String libelleUtilisateur(Utilisateur utilisateur) {
        if (utilisateur == null) {
            return "";
        }
        String prenom = utilisateur.getPrenom() == null ? "" : utilisateur.getPrenom().trim();
        String nom = utilisateur.getNom() == null ? "" : utilisateur.getNom().trim();
        String complet = (prenom + " " + nom).trim();
        return complet.isEmpty() ? utilisateur.getIdentifiant() : complet;
    }

    private static String valeur(Object valeur) {
        if (valeur == null) {
            return "—";
        }
        if (valeur instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(valeur);
    }

    private void demarrer(Task<?> tache, String nom) {
        taskRunner.execute(tache);
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue lors du chargement du tableau de bord.";
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue lors du chargement du tableau de bord."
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

    private record DashboardCharge(Utilisateur acteur, Map<String, Object> indicateurs, DashboardChartData graphiques) {
    }
}
