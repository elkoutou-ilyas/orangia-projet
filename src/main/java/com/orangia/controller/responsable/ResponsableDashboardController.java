package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import com.orangia.util.DashboardChartFactory;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class ResponsableDashboardController extends BaseResponsable {
    @FXML private Label recoltes, expeditions, stock, presences, demandes;
    @FXML private GridPane chartsContainer;
    private record DashboardData(long recoltes, long expeditions, String stock, long presences, long demandes,
                                 DashboardChartData charts) {}
    public void init(RecolteService r, ExpeditionService e, StockService s, FichePresenceService f,
                     DemandeDepenseService d, DashboardService dashboardService, Utilisateur u) {
        acteur = u;
        executerEnArrierePlan(() -> {
            Long ferme = u.getIdFerme();
            LocalDate jour = LocalDate.now();
            return new DashboardData(
                    r.listerParFerme(ferme, u).stream().filter(x -> jour.equals(x.getDateRecolte())).count(),
                    e.listerParFerme(ferme, u).stream().filter(x -> jour.equals(x.getDateExpedition())).count(),
                    String.valueOf(s.consulterStockDisponible(ferme, u)),
                    f.listerParFerme(ferme).stream().filter(x -> "TRANSMISE".equals(x.getStatut())).count(),
                    d.getDemandesByFerme(u.getIdUtilisateur(), ferme).stream().filter(x -> "EN_ATTENTE".equals(x.getStatut())).count(),
                    dashboardService.obtenirGraphiques(u));
        }, data -> {
            recoltes.setText(Long.toString(data.recoltes()));
            expeditions.setText(Long.toString(data.expeditions()));
            stock.setText(data.stock());
            presences.setText(Long.toString(data.presences()));
            demandes.setText(Long.toString(data.demandes()));
            if (chartsContainer != null) chartsContainer.getChildren().setAll(DashboardChartFactory.createUnified(
                    data.charts(), java.util.List.of(
                            new DashboardChartFactory.UnitGroup("Récoltes", "Kilogrammes / mois", java.util.List.of(
                                    new DashboardChartFactory.Metric("monthly_production", "Récoltes (kg)", "Récoltes"))),
                            new DashboardChartFactory.UnitGroup("Dépenses", "DH / mois", java.util.List.of(
                                    new DashboardChartFactory.Metric("monthly_expenses", "Dépenses (DH)", "Dépenses"))),
                            new DashboardChartFactory.UnitGroup("Présences", "Pointages / mois", java.util.List.of(
                                    new DashboardChartFactory.Metric("monthly_attendance", "Présents", "Présents"),
                                    new DashboardChartFactory.Metric("monthly_attendance", "Absents", "Absents"))))));
        });
    }
}
