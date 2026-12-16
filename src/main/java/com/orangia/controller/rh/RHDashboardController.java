package com.orangia.controller.rh;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.DashboardChartData;
import com.orangia.model.RHDashboardDetails;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager;
import com.orangia.service.DashboardService;
import com.orangia.util.AlertUtil;
import com.orangia.util.DashboardChartFactory;
import com.orangia.util.DatabaseTaskRunner;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class RHDashboardController extends BaseRH {

    private static final Locale LOCALE = Locale.FRANCE;
    private static final String[] PIE_COLORS = {"#F97316", "#0FA968", "#168BEB", "#A855F7", "#EC4899", "#14B8A6"};

    @FXML private ComboBox<String> periodeSelector;
    @FXML private Label effectifValue;
    @FXML private Label presenceValue;
    @FXML private Label presenceFootnote;
    @FXML private Label masseValue;
    @FXML private Label masseTrend;
    @FXML private Label recrutementValue;
    @FXML private Label recrutementTrend;
    @FXML private Label chartPeriodLabel;
    @FXML private Label chartEmpty;
    @FXML private Label historyNotice;
    @FXML private Label donutTotal;
    @FXML private Label distributionEmpty;
    @FXML private CategoryAxis monthAxis;
    @FXML private LineChart<String, Number> evolutionChart;
    @FXML private PieChart fermeChart;
    @FXML private VBox farmsLegend;
    @FXML private VBox positionsLegend;

    private final DashboardService dashboardService;
    private final SessionManager sessionManager;
    private Map<String, Object> indicateurs = Map.of();
    private DashboardChartData graphiques = new DashboardChartData(Map.of());
    private RHDashboardDetails details = new RHDashboardDetails(List.of(), List.of());

    public RHDashboardController(DashboardService dashboardService, SessionManager sessionManager,
                                 DatabaseTaskRunner taskRunner) {
        this.dashboardService = Objects.requireNonNull(dashboardService, "dashboardService obligatoire");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager obligatoire");
        this.taskRunner = Objects.requireNonNull(taskRunner, "taskRunner obligatoire");
    }

    @FXML
    private void initialize() {
        if (periodeSelector != null) {
            periodeSelector.setItems(FXCollections.observableArrayList("1 mois", "6 mois", "12 mois"));
            periodeSelector.getSelectionModel().select("6 mois");
        }
        if (evolutionChart != null) {
            evolutionChart.setAnimated(false);
            evolutionChart.setCreateSymbols(true);
            evolutionChart.setLegendVisible(true);
            evolutionChart.setMinHeight(300);
            evolutionChart.setPrefHeight(380);
            evolutionChart.setMaxWidth(Double.MAX_VALUE);
        }
        if (fermeChart != null) {
            fermeChart.setAnimated(false);
            fermeChart.setLabelsVisible(false);
            fermeChart.setLegendVisible(false);
            fermeChart.setMinSize(230, 230);
            fermeChart.setPrefSize(270, 270);
        }
        actualiser();
    }

    @FXML
    private void actualiser() {
        final Utilisateur utilisateurRH;
        try {
            utilisateurRH = resoudreUtilisateurRH();
        } catch (RuntimeException ex) {
            AlertUtil.showError("Accès refusé", ex.getMessage());
            return;
        }

        executerEnArrierePlan(() -> new ChargeRH(
                dashboardService.obtenirDashboardRH(utilisateurRH),
                dashboardService.obtenirGraphiques(utilisateurRH),
                dashboardService.obtenirDetailsDashboardRH(utilisateurRH)), charge -> {
            indicateurs = charge.indicateurs();
            graphiques = charge.graphiques();
            details = charge.details();
            afficherIndicateurs();
            afficherGraphique();
            afficherRepartition();
        });
    }

    @FXML
    private void changerPeriode() {
        afficherGraphique();
    }

    private void afficherIndicateurs() {
        long actifs = valeurLongue("total_ouvriers_actifs");
        long presents = valeurLongue("presents_aujourdhui") + valeurLongue("retards_aujourdhui");
        BigDecimal masse = valeurDecimal("masse_salariale_mois_courant");
        long recrutements = graphiques.chart("monthly_hires").stream()
                .filter(point -> YearMonth.now().toString().equals(point.category()))
                .map(DashboardChartData.Point::value).mapToLong(BigDecimal::longValue).sum();

        effectifValue.setText(nombre(actifs));
        presenceValue.setText(nombre(presents));
        presenceFootnote.setText("Aujourd'hui · " + nombre(valeurLongue("absents_aujourdhui")) + " absences");
        masseValue.setText(nombreDecimal(masse) + " DH");
        recrutementValue.setText(nombre(recrutements));
        afficherVariation(recrutementTrend, "monthly_hires", "Recrutements");
        afficherVariation(masseTrend, "monthly_payroll", "Masse salariale (DH)");
        if (donutTotal != null) donutTotal.setText(nombre(actifs));
    }

    private void afficherVariation(Label badge, String key, String series) {
        YearMonth currentMonth = YearMonth.now();
        BigDecimal current = graphiques.chart(key).stream()
                .filter(point -> series.equals(point.series()) && currentMonth.toString().equals(point.category()))
                .map(DashboardChartData.Point::value).findFirst().orElse(null);
        BigDecimal previous = graphiques.chart(key).stream()
                .filter(point -> series.equals(point.series()) && currentMonth.minusMonths(1).toString().equals(point.category()))
                .map(DashboardChartData.Point::value).findFirst().orElse(null);
        boolean available = current != null && previous != null && previous.signum() > 0;
        badge.setVisible(available);
        badge.setManaged(available);
        if (!available) return;
        double variation = current.subtract(previous).multiply(BigDecimal.valueOf(100))
                .divide(previous, 0, java.math.RoundingMode.HALF_UP).doubleValue();
        badge.setText((variation >= 0 ? "↗ +" : "↘ ") + nombre((long) variation) + "%");
        badge.setTooltip(new Tooltip("Comparaison avec le mois précédent"));
        badge.getStyleClass().removeAll("rh-trend-up", "rh-trend-down");
        badge.getStyleClass().add(variation >= 0 ? "rh-trend-up" : "rh-trend-down");
    }

    private void afficherGraphique() {
        if (evolutionChart == null) return;
        int nbMois = periodeSelector == null || periodeSelector.getValue() == null ? 6
                : periodeSelector.getValue().startsWith("1") ? 1
                : periodeSelector.getValue().startsWith("12") ? 12 : 6;
        YearMonth debut = YearMonth.now().minusMonths(nbMois - 1L);
        List<YearMonth> mois = new ArrayList<>();
        for (int index = 0; index < nbMois; index++) mois.add(debut.plusMonths(index));
        DateTimeFormatter monthFormat = DateTimeFormatter.ofPattern("MMM yyyy", LOCALE);
        List<String> categories = mois.stream().map(m -> m.atDay(1).format(monthFormat)).toList();
        monthAxis.setCategories(FXCollections.observableArrayList(categories));
        evolutionChart.getData().clear();
        ajouterSerie("monthly_hires", "Recrutements", mois, monthFormat);
        ajouterSerie("monthly_attendance", "Présences", mois, monthFormat);
        ajouterSerie("monthly_attendance", "Absences", mois, monthFormat);

        boolean hasPoints = evolutionChart.getData().stream().anyMatch(series -> !series.getData().isEmpty());
        evolutionChart.setVisible(hasPoints);
        evolutionChart.setManaged(hasPoints);
        chartEmpty.setVisible(!hasPoints);
        chartEmpty.setManaged(!hasPoints);
        chartPeriodLabel.setText(nbMois + (nbMois == 1 ? " dernier mois" : " derniers mois"));
        historyNotice.setText("L’historique des effectifs actifs n’est pas conservé par la base de données. Le total actuel reste affiché dans la carte ci-dessus.");
        historyNotice.setManaged(true);
    }

    private void ajouterSerie(String cle, String nomSerie, List<YearMonth> mois, DateTimeFormatter format) {
        Map<YearMonth, BigDecimal> points = graphiques.chart(cle).stream()
                .filter(point -> nomSerie.equals(point.series()))
                .collect(java.util.stream.Collectors.toMap(point -> YearMonth.parse(point.category()),
                        DashboardChartData.Point::value, (first, ignored) -> first));
        if (points.isEmpty()) return;
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName(nomSerie);
        for (YearMonth month : mois) {
            BigDecimal value = points.get(month);
            if (value != null) {
                XYChart.Data<String, Number> point = new XYChart.Data<>(month.atDay(1).format(format), value.doubleValue());
                point.nodeProperty().addListener((obs, oldNode, node) -> {
                    if (node != null) Tooltip.install(node, new Tooltip(nomSerie + " · "
                            + month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", LOCALE)) + " : "
                            + nombreDecimal(value)));
                });
                serie.getData().add(point);
            }
        }
        evolutionChart.getData().add(serie);
    }

    private void afficherRepartition() {
        List<DashboardChartData.Point> farms = details.parFerme();
        List<DashboardChartData.Point> postes = details.parPoste();
        fermeChart.getData().clear();
        farmsLegend.getChildren().clear();
        positionsLegend.getChildren().clear();
        long totalFerme = farms.stream().map(DashboardChartData.Point::value).mapToLong(BigDecimal::longValue).sum();
        if (farms.isEmpty() && postes.isEmpty()) {
            distributionEmpty.setVisible(true);
            distributionEmpty.setManaged(true);
            fermeChart.setVisible(false);
            fermeChart.setManaged(false);
            return;
        }
        distributionEmpty.setVisible(false);
        distributionEmpty.setManaged(false);
        fermeChart.setVisible(!farms.isEmpty());
        fermeChart.setManaged(!farms.isEmpty());
        for (int index = 0; index < farms.size(); index++) {
            DashboardChartData.Point item = farms.get(index);
            PieChart.Data part = new PieChart.Data(item.category(), item.value().doubleValue());
            fermeChart.getData().add(part);
            String color = PIE_COLORS[index % PIE_COLORS.length];
            part.nodeProperty().addListener((obs, before, node) -> {
                if (node != null) node.setStyle("-fx-pie-color: " + color + ";");
            });
            double percent = totalFerme == 0 ? 0 : item.value().doubleValue() * 100.0 / totalFerme;
            farmsLegend.getChildren().add(creerLigneRepartition(item.category(),
                    String.format(LOCALE, "%.0f%%", percent), color));
        }
        for (int index = 0; index < postes.size(); index++) {
            DashboardChartData.Point item = postes.get(index);
            positionsLegend.getChildren().add(creerLigneRepartition(item.category(), nombre(item.value().longValue()),
                    PIE_COLORS[index % PIE_COLORS.length]));
        }
    }

    private HBox creerLigneRepartition(String nom, String valeur, String couleur) {
        Label dot = new Label("●");
        dot.setStyle("-fx-text-fill: " + couleur + ";");
        Label label = new Label(nom);
        label.getStyleClass().add("rh-breakdown-label");
        label.setWrapText(true);
        Label count = new Label(valeur);
        count.getStyleClass().add("rh-breakdown-count");
        HBox row = new HBox(7, dot, label, count);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return row;
    }

    private Utilisateur resoudreUtilisateurRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) throw new AuthorizationException("Accès réservé à l'Agent RH.");
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(session.idUtilisateur());
        utilisateur.setRole(session.role());
        utilisateur.setIdFerme(session.idFerme());
        utilisateur.setIdentifiant(session.identifiant());
        utilisateur.setNom(session.nom());
        utilisateur.setPrenom(session.prenom());
        utilisateur.setStatut(session.statut());
        return utilisateur;
    }

    private long valeurLongue(String cle) {
        Object value = indicateurs.get(cle);
        if (value instanceof Number number) return number.longValue();
        try { return value == null ? 0 : Long.parseLong(value.toString()); }
        catch (NumberFormatException ignored) { return 0; }
    }

    private BigDecimal valeurDecimal(String cle) {
        Object value = indicateurs.get(cle);
        if (value instanceof BigDecimal decimal) return decimal;
        if (value instanceof Number number) return BigDecimal.valueOf(number.doubleValue());
        try { return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString()); }
        catch (NumberFormatException ignored) { return BigDecimal.ZERO; }
    }

    private String nombre(long value) { return NumberFormat.getIntegerInstance(LOCALE).format(value); }
    private String nombreDecimal(BigDecimal value) { return NumberFormat.getNumberInstance(LOCALE).format(value); }

    private record ChargeRH(Map<String, Object> indicateurs, DashboardChartData graphiques,
                            RHDashboardDetails details) { }
}
