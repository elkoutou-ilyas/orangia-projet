package com.orangia.controller.admin;

import com.orangia.model.DashboardChartData;
import com.orangia.model.Ferme;
import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.DashboardService;
import com.orangia.util.DashboardRefreshBus;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.ExecutiveDashboardView;
import com.orangia.util.ExecutiveDashboardView.*;
import com.orangia.util.TaskScopedController;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.layout.BorderPane;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class AdminDashboardController implements TaskScopedController, AutoCloseable {

    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private BorderPane rootPane;

    private DashboardService dashboardService;
    private AuthorizationService authorizationService;
    private DatabaseTaskRunner taskRunner;
    private ExecutiveDashboardView view;
    private AutoCloseable refreshSubscription;

    public AdminDashboardController() {}

    public AdminDashboardController(DashboardService dashboardService,
                                    AuthorizationService authorizationService) {
        setDashboardService(dashboardService);
        setAuthorizationService(authorizationService);
    }

    @FXML
    public void initialize() {
        view = new ExecutiveDashboardView(
                "Tableau de bord Administrateur",
                "Supervision globale des fermes, récoltes, finances et utilisateurs ORANGIA.",
                true);
        view.setOnFilterChanged(f -> rafraichir());
        if (rootPane != null) rootPane.setCenter(view);
        refreshSubscription = DashboardRefreshBus.subscribe(this::rafraichir);
    }

    @Override
    public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) {
        this.taskRunner = taskRunner;
    }

    public void setDashboardService(DashboardService dashboardService) {
        this.dashboardService = Objects.requireNonNull(dashboardService);
    }

    public void setAuthorizationService(AuthorizationService authorizationService) {
        this.authorizationService = Objects.requireNonNull(authorizationService);
    }

    @Override
    public void close() {
        if (refreshSubscription != null) {
            try { refreshSubscription.close(); } catch (Exception ignored) {}
            refreshSubscription = null;
        }
    }

    public void rafraichir() {
        if (dashboardService == null || authorizationService == null || taskRunner == null || view == null) return;
        FilterState filter = view.currentFilter();
        Task<Map<String, Object>> task = new Task<>() {
            @Override protected Map<String, Object> call() {
                UserSession s = authorizationService.requireAdmin();
                Utilisateur acteur = new Utilisateur();
                acteur.setIdUtilisateur(s.idUtilisateur());
                acteur.setIdentifiant(s.identifiant());
                acteur.setRole(s.role());
                acteur.setIdFerme(s.idFerme());
                return dashboardService.obtenirSnapshotAnalytique(acteur, filter.farmId(), filter.start(), filter.end());
            }
        };
        task.setOnSucceeded(e -> view.render(buildPayload(task.getValue())));
        taskRunner.execute(task);
    }

    @SuppressWarnings("unchecked")
    private DashboardPayload buildPayload(Map<String, Object> snap) {
        List<Ferme> farms = (List<Ferme>) snap.getOrDefault("farms", List.of());
        long nbFermes = lng(snap, "nbFermes");
        long nbOuvriers = lng(snap, "nbOuvriers");
        long nbUsers = lng(snap, "nbUsersActifs");
        long nbParcelles = lng(snap, "nbParcelles");
        BigDecimal ca = dec(snap, "caConfirme");
        BigDecimal depenses = dec(snap, "totalDepenses");
        BigDecimal recoltes = dec(snap, "totalRecoltes");
        long demandes = lng(snap, "demandesAttente");
        List<double[]> trend = (List<double[]>) snap.getOrDefault("dailyTrend", List.of());

        double[] caSeries = trend.stream().mapToDouble(r -> r[1]).toArray();
        double[] depSeries = trend.stream().mapToDouble(r -> r[2]).toArray();

        List<SparkCard> sparks = List.of(
                new SparkCard("Fermes actives", fmt(nbFermes), nbParcelles + " parcelles enregistrées", "#3B82F6", caSeries),
                new SparkCard("Ouvriers actifs", fmt(nbOuvriers), "Personnel agricole", "#22C55E", caSeries),
                new SparkCard("Utilisateurs actifs", fmt(nbUsers), "Comptes autorisés", "#0EA5E9", depSeries)
        );

        List<GradientTile> tiles = List.of(
                new GradientTile("Chiffre d'affaires", fmt(ca) + " DH", "Expéditions confirmées"),
                new GradientTile("Dépenses totales", fmt(depenses) + " DH", "Enregistrées"),
                new GradientTile("Récoltes (kg)", fmt(recoltes) + " kg", "Production validée"),
                new GradientTile("Demandes en attente", fmt(demandes), "À traiter")
        );

        List<DashboardChartData.Point> byRole = pts(snap, "byRole");
        List<DashboardChartData.Point> byFerme = pts(snap, "byFerme");
        List<DashboardChartData.Point> actFerme = pts(snap, "activityByFerme");

        return new DashboardPayload(
                "Tableau de bord Administrateur",
                "Indicateurs globaux mis à jour en direct depuis PostgreSQL.",
                "ADMINISTRATION",
                farms, sparks, tiles,
                List.of(
                        new TabDataset("CA par ferme", fmt(nbFermes), "Fermes", byFerme),
                        new TabDataset("Par rôle", fmt(nbUsers), "Comptes", byRole)
                ),
                List.of(
                        new RankDataset("CA Fermes", "DH", false, byFerme),
                        new RankDataset("Activité", "act.", true, actFerme)
                ),
                "Tendance journalière : Chiffre d'affaires vs Dépenses",
                "CA confirmé (DH)", "Dépenses (DH)", trend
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
