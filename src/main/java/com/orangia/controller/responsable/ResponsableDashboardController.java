package com.orangia.controller.responsable;

import com.orangia.model.DashboardChartData;
import com.orangia.model.Utilisateur;
import com.orangia.service.DashboardService;
import com.orangia.service.DemandeDepenseService;
import com.orangia.service.ExpeditionService;
import com.orangia.service.FichePresenceService;
import com.orangia.service.RecolteService;
import com.orangia.service.StockService;
import com.orangia.util.DashboardRefreshBus;
import com.orangia.util.ExecutiveDashboardView;
import com.orangia.util.ExecutiveDashboardView.*;
import javafx.fxml.FXML;
import javafx.scene.layout.BorderPane;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ResponsableDashboardController extends BaseResponsable implements AutoCloseable {

    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private BorderPane rootPane;

    private ExecutiveDashboardView view;
    private RecolteService recolteService;
    private ExpeditionService expeditionService;
    private StockService stockService;
    private FichePresenceService ficheService;
    private DemandeDepenseService demandeService;
    private DashboardService dashboardService;
    private AutoCloseable refreshSubscription;

    private record LoadedData(long recoltesJour, long expJour, String stock, long fichesTransmises,
                              long demandesAttente, Map<String, Object> snap) {}

    @FXML
    private void initialize() {
        view = new ExecutiveDashboardView(
                "Tableau de bord Responsable de ferme",
                "Suivi quotidien des récoltes, expéditions, présences et stock de votre ferme.",
                false);
        view.setOnFilterChanged(f -> refresh());
        if (rootPane != null) rootPane.setCenter(view);
        refreshSubscription = DashboardRefreshBus.subscribe(this::refresh);
    }

    @Override
    public void close() {
        if (refreshSubscription != null) {
            try { refreshSubscription.close(); } catch (Exception ignored) {}
            refreshSubscription = null;
        }
    }

    public void init(RecolteService r, ExpeditionService e, StockService s, FichePresenceService f,
                     DemandeDepenseService d, DashboardService dashboardService, Utilisateur u) {
        this.recolteService = r;
        this.expeditionService = e;
        this.stockService = s;
        this.ficheService = f;
        this.demandeService = d;
        this.dashboardService = dashboardService;
        this.acteur = u;
        refresh();
    }

    private void refresh() {
        if (acteur == null || dashboardService == null || view == null) return;
        FilterState filter = view.currentFilter();
        executerEnArrierePlan(() -> {
            Long ferme = acteur.getIdFerme();
            LocalDate jour = LocalDate.now();
            return new LoadedData(
                    recolteService.listerParFerme(ferme, acteur).stream().filter(x -> jour.equals(x.getDateRecolte())).count(),
                    expeditionService.listerParFerme(ferme, acteur).stream().filter(x -> jour.equals(x.getDateExpedition())).count(),
                    String.valueOf(stockService.consulterStockDisponible(ferme, acteur)),
                    ficheService.listerParFerme(ferme).stream().filter(x -> "TRANSMISE".equals(x.getStatut())).count(),
                    demandeService.getDemandesByFerme(acteur.getIdUtilisateur(), ferme).stream().filter(x -> "EN_ATTENTE".equals(x.getStatut())).count(),
                    dashboardService.obtenirSnapshotAnalytique(acteur, ferme, filter.start(), filter.end()));
        }, data -> view.render(buildPayload(data)));
    }

    @SuppressWarnings("unchecked")
    private DashboardPayload buildPayload(LoadedData data) {
        Map<String, Object> snap = data.snap();
        BigDecimal recKg = dec(snap, "recoltesPeriodeKg");
        BigDecimal expKg = dec(snap, "expeditionsPeriodeKg");
        long presJ = lng(snap, "presentsJour");
        long absJ = lng(snap, "absentsJour");
        List<double[]> trend = (List<double[]>) snap.getOrDefault("dailyTrend", List.of());

        double[] recSeries = trend.stream().mapToDouble(r -> r[1]).toArray();
        double[] expSeries = trend.stream().mapToDouble(r -> r[2]).toArray();

        List<SparkCard> sparks = List.of(
                new SparkCard("Récoltes (jour)", fmt(data.recoltesJour()), "Saisies aujourd'hui", "#22C55E", recSeries),
                new SparkCard("Expéditions (jour)", fmt(data.expJour()), "Enregistrées aujourd'hui", "#3B82F6", expSeries),
                new SparkCard("Stock disponible", data.stock() + " kg", "Calculé en direct", "#0EA5E9", recSeries)
        );

        List<GradientTile> tiles = List.of(
                new GradientTile("Récoltes période", fmt(recKg) + " kg", "Validées"),
                new GradientTile("Expéditions période", fmt(expKg) + " kg", "Toutes versions"),
                new GradientTile("Présents aujourd'hui", fmt(presJ), absJ + " absent(s)"),
                new GradientTile("En attente", fmt(data.demandesAttente()), data.fichesTransmises() + " fiches transmises")
        );

        List<DashboardChartData.Point> byParcelle = pts(snap, "byParcelle");
        List<DashboardChartData.Point> byPres = pts(snap, "byStatutPresence");

        return new DashboardPayload(
                "Tableau de bord Responsable de ferme",
                "Suivi opérationnel en direct de votre ferme.",
                "RESPONSABLE FERME",
                List.of(), sparks, tiles,
                List.of(
                        new TabDataset("Par parcelle", fmt(recKg), "kg", byParcelle),
                        new TabDataset("Présences", fmt(presJ + absJ), "pointages", byPres)
                ),
                List.of(
                        new RankDataset("Production kg", "kg", true, byParcelle),
                        new RankDataset("Pointages", "j", false, byPres)
                ),
                "Tendance journalière : Récoltes vs Expéditions (kg)",
                "Récoltes (kg)", "Expéditions (kg)", trend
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
