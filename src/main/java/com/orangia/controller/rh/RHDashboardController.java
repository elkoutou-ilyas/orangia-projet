package com.orangia.controller.rh;

import com.orangia.exception.AuthorizationException;
import com.orangia.model.DashboardChartData;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager;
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

public class RHDashboardController extends BaseRH implements AutoCloseable {

    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private BorderPane rootPane;

    private final DashboardService dashboardService;
    private final SessionManager sessionManager;
    private ExecutiveDashboardView view;
    private AutoCloseable refreshSubscription;

    public RHDashboardController(DashboardService dashboardService, SessionManager sessionManager,
                                 DatabaseTaskRunner taskRunner) {
        this.dashboardService = Objects.requireNonNull(dashboardService, "dashboardService obligatoire");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager obligatoire");
        this.taskRunner = Objects.requireNonNull(taskRunner, "taskRunner obligatoire");
    }

    @FXML
    private void initialize() {
        view = new ExecutiveDashboardView(
                "Tableau de bord RH & Main-d'œuvre",
                "Analyse temps réel des présences, types d'ouvriers, salaires et virements RIB.",
                true);
        view.setOnFilterChanged(filter -> actualiser(filter));
        rootPane.setCenter(view);
        refreshSubscription = DashboardRefreshBus.subscribe(() -> actualiser(view.currentFilter()));
        actualiser(view.currentFilter());
    }

    @Override
    public void close() {
        if (refreshSubscription != null) {
            try { refreshSubscription.close(); } catch (Exception ignored) {}
            refreshSubscription = null;
        }
    }

    private void actualiser(FilterState filter) {
        final Utilisateur rh;
        try {
            rh = resoudreUtilisateurRH();
        } catch (RuntimeException ex) {
            AlertUtil.showError("Accès refusé", ex.getMessage());
            return;
        }
        executerEnArrierePlan(
                () -> dashboardService.obtenirSnapshotAnalytique(rh, filter.farmId(), filter.start(), filter.end()),
                snap -> view.render(buildPayload(snap)));
    }

    @SuppressWarnings("unchecked")
    private DashboardPayload buildPayload(Map<String, Object> snap) {
        List<Ferme> farms = (List<Ferme>) snap.getOrDefault("farms", List.of());
        long effectif = lng(snap, "effectifActif");
        long presP = lng(snap, "presentsPeriode");
        long absP = lng(snap, "absentsPeriode");
        long presJour = lng(snap, "presentsJour");
        long absJour = lng(snap, "absentsJour");
        BigDecimal masse = dec(snap, "masseSalariale");
        BigDecimal primes = dec(snap, "totalPrimes");
        BigDecimal totalPaye = dec(snap, "totalPaye");
        BigDecimal totalRib = dec(snap, "totalRib");
        List<double[]> trend = (List<double[]>) snap.getOrDefault("dailyTrend", List.of());

        double tauxPresence = (presP + absP) > 0 ? presP * 100.0 / (presP + absP) : 0;
        double pctRib = totalPaye.signum() > 0 ? totalRib.doubleValue() * 100.0 / totalPaye.doubleValue() : 0;

        double[] presSeries = trend.stream().mapToDouble(r -> r[1]).toArray();
        double[] absSeries = trend.stream().mapToDouble(r -> r[2]).toArray();
        double[] ratioSeries = trend.stream().mapToDouble(r -> (r[1] + r[2]) > 0 ? r[1] * 100.0 / (r[1] + r[2]) : 0).toArray();

        List<SparkCard> sparks = List.of(
                new SparkCard("Taux de présence", String.format(LOCALE, "%.1f%%", tauxPresence),
                        presP + " présences · " + absP + " absences", "#3B82F6", ratioSeries),
                new SparkCard("Absences (période)", fmt(absP),
                        "Aujourd'hui : " + absJour + " absent(s)", "#0EA5E9", absSeries),
                new SparkCard("Effectif actif", fmt(effectif),
                        "Aujourd'hui : " + presJour + " présent(s)", "#22C55E", presSeries)
        );

        List<GradientTile> tiles = List.of(
                new GradientTile("Taux de présence", String.format(LOCALE, "%.1f%%", tauxPresence), "Sur la période"),
                new GradientTile("Masse salariale", fmt(masse) + " DH", "Salaires calculés"),
                new GradientTile("Primes Cabran", fmt(primes) + " DH", "Assiduité validée"),
                new GradientTile("Part Virement RIB", String.format(LOCALE, "%.0f%%", pctRib), fmt(totalRib) + " DH virés")
        );

        List<DashboardChartData.Point> byType = pts(snap, "byType");
        List<DashboardChartData.Point> byFerme = pts(snap, "byFerme");
        List<DashboardChartData.Point> byPoste = pts(snap, "byPoste");
        List<DashboardChartData.Point> masseFerme = pts(snap, "masseByFerme");
        List<DashboardChartData.Point> rateFerme = pts(snap, "presenceRateByFerme");

        List<TabDataset> donutTabs = List.of(
                new TabDataset("Type d'ouvrier", fmt(effectif), "Ouvriers", byType),
                new TabDataset("Par ferme", fmt(effectif), "Actifs", byFerme),
                new TabDataset("Par poste", fmt(effectif), "Actifs", byPoste)
        );
        List<RankDataset> rankTabs = List.of(
                new RankDataset("Présence %", "%", false, rateFerme),
                new RankDataset("Masse DH", "DH", true, masseFerme)
        );

        return new DashboardPayload(
                "Tableau de bord RH & Main-d'œuvre",
                "Statistiques actualisées en direct depuis PostgreSQL sur chaque action quotidienne.",
                "ESPACE RH",
                farms, sparks, tiles, donutTabs, rankTabs,
                "Tendance journalière des présences et absences",
                "Présents", "Absents", trend
        );
    }

    private Utilisateur resoudreUtilisateurRH() {
        SessionManager.UserSession s = sessionManager.requireSession();
        if (s.role() != Role.RH) throw new AuthorizationException("Accès réservé à l'Agent RH.");
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(s.idUtilisateur()); u.setRole(s.role()); u.setIdFerme(s.idFerme());
        u.setIdentifiant(s.identifiant()); u.setNom(s.nom()); u.setPrenom(s.prenom()); u.setStatut(s.statut());
        return u;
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
