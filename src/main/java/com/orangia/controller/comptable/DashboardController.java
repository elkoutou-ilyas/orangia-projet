package com.orangia.controller.comptable;

import com.orangia.model.DashboardChartData;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.DashboardService;
import com.orangia.util.AlertUtil;
import com.orangia.util.DashboardRefreshBus;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.ExecutiveDashboardView;
import com.orangia.util.ExecutiveDashboardView.*;
import javafx.fxml.FXML;
import javafx.scene.layout.BorderPane;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class DashboardController implements AutoCloseable {

    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private BorderPane rootPane;

    private final DashboardService dashboardService;
    private final DatabaseTaskRunner taskRunner;
    private Utilisateur utilisateurConnecte;
    private ExecutiveDashboardView view;
    private AutoCloseable refreshSubscription;

    public DashboardController(DashboardService dashboardService, DatabaseTaskRunner taskRunner) {
        this.dashboardService = Objects.requireNonNull(dashboardService, "dashboardService obligatoire");
        this.taskRunner = Objects.requireNonNull(taskRunner, "taskRunner obligatoire");
    }

    @FXML
    public void initialize() {
        view = new ExecutiveDashboardView(
                "Tableau de bord Comptable & Finance",
                "Suivi des revenus confirmés, dépenses, encaissements et rentabilité par ferme.",
                true);
        view.setOnFilterChanged(f -> chargerDashboard());
        if (rootPane != null) rootPane.setCenter(view);
        refreshSubscription = DashboardRefreshBus.subscribe(this::chargerDashboard);
        if (utilisateurConnecte != null) chargerDashboard();
    }

    @Override
    public void close() {
        if (refreshSubscription != null) {
            try { refreshSubscription.close(); } catch (Exception ignored) {}
            refreshSubscription = null;
        }
    }

    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
        chargerDashboard();
    }

    public void chargerDashboard() {
        if (utilisateurConnecte == null || view == null) return;
        Role role = utilisateurConnecte.getRole();
        if (role != Role.COMPTABLE && role != Role.ADMINISTRATEUR && role != Role.RH) return;
        FilterState filter = view.currentFilter();
        taskRunner.submit(
                () -> dashboardService.obtenirSnapshotAnalytique(utilisateurConnecte, filter.farmId(), filter.start(), filter.end()),
                snap -> view.render(buildPayload(snap)),
                err -> AlertUtil.showError("Erreur Dashboard", err == null ? null : err.getMessage()));
    }

    @SuppressWarnings("unchecked")
    private DashboardPayload buildPayload(Map<String, Object> snap) {
        List<Ferme> farms = (List<Ferme>) snap.getOrDefault("farms", List.of());
        BigDecimal revenus = dec(snap, "revenus");
        BigDecimal depenses = dec(snap, "depenses");
        BigDecimal solde = dec(snap, "soldeNet");
        BigDecimal paiements = dec(snap, "paiementsRecus");
        long expConf = lng(snap, "expConfirmees");
        long expAtt = lng(snap, "expAttente");
        List<double[]> trend = (List<double[]>) snap.getOrDefault("dailyTrend", List.of());
        double tauxEnc = revenus.signum() > 0 ? paiements.doubleValue() * 100.0 / revenus.doubleValue() : 0;

        double[] revSeries = trend.stream().mapToDouble(r -> r[1]).toArray();
        double[] depSeries = trend.stream().mapToDouble(r -> r[2]).toArray();
        double[] netSeries = trend.stream().mapToDouble(r -> r[1] - r[2]).toArray();

        List<SparkCard> sparks = List.of(
                new SparkCard("Revenus confirmés", fmt(revenus) + " DH", expConf + " expéditions confirmées", "#3B82F6", revSeries),
                new SparkCard("Dépenses validées", fmt(depenses) + " DH", "Charges enregistrées", "#F59E0B", depSeries),
                new SparkCard("Solde net", fmt(solde) + " DH", "Résultat période", "#22C55E", netSeries)
        );

        List<GradientTile> tiles = List.of(
                new GradientTile("Chiffre d'affaires", fmt(revenus) + " DH", "Confirmé"),
                new GradientTile("Encaissements", fmt(paiements) + " DH", "Paiements reçus"),
                new GradientTile("Taux d'encaissement", String.format(LOCALE, "%.1f%%", tauxEnc), "Recouvrement"),
                new GradientTile("En attente", fmt(expAtt), "Expéditions à confirmer")
        );

        List<DashboardChartData.Point> byCat = pts(snap, "byCategorie");
        List<DashboardChartData.Point> byFerme = pts(snap, "byFerme");
        List<DashboardChartData.Point> topClients = pts(snap, "topClients");

        return new DashboardPayload(
                "Tableau de bord Comptable & Finance",
                "Indicateurs financiers actualisés en temps réel depuis PostgreSQL.",
                "COMPTABILITÉ",
                farms, sparks, tiles,
                List.of(
                        new TabDataset("Dépenses", fmt(depenses), "DH", byCat),
                        new TabDataset("CA Fermes", fmt(revenus), "DH", byFerme)
                ),
                List.of(
                        new RankDataset("Top Clients", "DH", false, topClients),
                        new RankDataset("CA Fermes", "DH", true, byFerme)
                ),
                "Tendance journalière : Revenus confirmés vs Dépenses",
                "Revenus (DH)", "Dépenses (DH)", trend
        );
    }

    @SuppressWarnings("unchecked")
    private static List<DashboardChartData.Point> pts(Map<String, Object> m, String k) {
        return (List<DashboardChartData.Point>) m.getOrDefault(k, List.of());
    }
    private static long lng(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof Number n ? n.longValue() : 0L;
    }
    private static BigDecimal dec(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof BigDecimal b ? b : (v instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : BigDecimal.ZERO);
    }
    private static String fmt(long v) { return NumberFormat.getIntegerInstance(LOCALE).format(v); }
    private static String fmt(BigDecimal v) { return NumberFormat.getNumberInstance(LOCALE).format(v); }
}
