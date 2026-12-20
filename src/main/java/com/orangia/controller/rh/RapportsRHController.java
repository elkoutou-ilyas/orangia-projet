package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import com.orangia.util.AlertUtil;
import com.orangia.util.CsvGenerator;
import com.orangia.util.PdfGenerator;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

public class RapportsRHController extends BaseRH {
    private record Rapport(List<Salaire> salaires, BigDecimal total, BigDecimal primes, BigDecimal moyenne) {}

    @FXML private TableView<Salaire> table;
    @FXML private DatePicker debut, fin;
    @FXML private Label stats, kpiCount, kpiTotal, kpiPrimes, kpiMoyenne;

    private RapportRHService service;
    private Rapport rapportActuel;
    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private void initialize() {
        YearMonth ym = YearMonth.now();
        debut.setValue(ym.atDay(1));
        fin.setValue(ym.atEndOfMonth());
        col(table, "Ouvrier", s -> "#" + s.getIdOuvrier());
        col(table, "Ferme", s -> "Ferme #" + s.getIdFerme());
        col(table, "Du", Salaire::getPeriodeDebut);
        col(table, "Au", Salaire::getPeriodeFin);
        col(table, "Base (DH)", s -> formatNum(s.getMontantBase()));
        col(table, "Prime (DH)", s -> formatNum(s.getMontantPrime()));
        col(table, "Total (DH)", s -> formatNum(s.getMontantTotal()));
        col(table, "Statut", Salaire::getStatut);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    public void init(RapportRHService s, Utilisateur u) { service = s; acteur = u; }

    @FXML private void generer() {
        LocalDate dateDebut = debut.getValue();
        LocalDate dateFin = fin.getValue();
        executerEnArrierePlan(() -> {
            List<Salaire> salaires = service.genererRapportSalairesPeriode(dateDebut, dateFin, acteur.getRole());
            BigDecimal total = salaires.stream().map(Salaire::getMontantTotal)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal primes = salaires.stream().map(Salaire::getMontantPrime)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal moyenne = salaires.isEmpty() ? BigDecimal.ZERO
                    : total.divide(BigDecimal.valueOf(salaires.size()), 2, RoundingMode.HALF_UP);
            return new Rapport(salaires, total, primes, moyenne);
        }, rapport -> {
            rapportActuel = rapport;
            table.getItems().setAll(rapport.salaires());
            kpiCount.setText(String.valueOf(rapport.salaires().size()));
            kpiTotal.setText(formatNum(rapport.total()) + " DH");
            kpiPrimes.setText(formatNum(rapport.primes()) + " DH");
            kpiMoyenne.setText(formatNum(rapport.moyenne()) + " DH");
            stats.setText(rapport.salaires().size() + " salaire(s) · Total : " + formatNum(rapport.total()) + " DH");
        });
    }

    @FXML private void exporterPdf() {
        executer(() -> {
            if (table.getItems().isEmpty()) throw new IllegalStateException("Générez d'abord le rapport.");
            FileChooser choix = new FileChooser();
            choix.setInitialFileName("rapport-rh-dashboard.pdf");
            var fichier = choix.showSaveDialog(table.getScene().getWindow());
            if (fichier == null) return;

            Map<String, Double> parFerme = new LinkedHashMap<>();
            Map<String, double[]> parPeriode = new TreeMap<>();
            for (Salaire s : table.getItems()) {
                double tot = s.getMontantTotal() == null ? 0 : s.getMontantTotal().doubleValue();
                double pri = s.getMontantPrime() == null ? 0 : s.getMontantPrime().doubleValue();
                parFerme.merge("Ferme #" + s.getIdFerme(), tot, Double::sum);
                String pKey = s.getPeriodeDebut() == null ? "N/A" : s.getPeriodeDebut().toString();
                double[] acc = parPeriode.computeIfAbsent(pKey, k -> new double[2]);
                acc[0] += tot;
                acc[1] += pri;
            }

            List<PdfGenerator.ChartItem> farmItems = parFerme.entrySet().stream()
                    .map(e -> new PdfGenerator.ChartItem(e.getKey(), e.getValue())).toList();
            List<PdfGenerator.TrendPoint> trend = parPeriode.entrySet().stream()
                    .map(e -> new PdfGenerator.TrendPoint(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();

            PdfGenerator.DashboardReportSpec spec = new PdfGenerator.DashboardReportSpec(
                    "Rapport Analytique RH & Masse Salariale",
                    "Synthèse complète des salaires, primes d'assiduité et répartition par ferme",
                    "ESPACE RH · ANALYTIQUE",
                    "Période : " + debut.getValue() + " → " + fin.getValue(),
                    List.of(
                            new PdfGenerator.KpiCard("Fiches de salaire", kpiCount.getText(), "Enregistrées"),
                            new PdfGenerator.KpiCard("Masse salariale", kpiTotal.getText(), "Total période"),
                            new PdfGenerator.KpiCard("Primes Cabran", kpiPrimes.getText(), "Assiduité"),
                            new PdfGenerator.KpiCard("Salaire moyen", kpiMoyenne.getText(), "Par ouvrier")
                    ),
                    "Répartition de la masse par ferme", kpiCount.getText(), "Fiches", farmItems,
                    "Classement des fermes (DH)", farmItems, "DH",
                    "Évolution de la masse salariale et des primes", "Masse salariale (DH)", "Primes (DH)", trend,
                    "Détail des salaires de la période",
                    table.getColumns().stream().map(TableColumn::getText).toList(),
                    table.getItems().stream().map(s -> table.getColumns().stream()
                            .map(c -> Objects.toString(c.getCellData(s), "")).toList()).toList(),
                    "TOTAL MASSE SALARIALE : " + kpiTotal.getText() + "   |   PRIMES : " + kpiPrimes.getText()
            );
            PdfGenerator.generateDashboardReport(fichier.toPath(), spec);
            AlertUtil.showInfo("Export PDF", "Rapport RH coloré avec tableau de bord généré avec succès.");
        });
    }

    @FXML private void exporterCsv() {
        if (rapportActuel == null || rapportActuel.salaires().isEmpty()) {
            AlertUtil.showError("Export RH", "Générez d'abord un rapport contenant des salaires.");
            return;
        }
        FileChooser choix = new FileChooser();
        choix.setInitialFileName("rapport-rh.csv");
        var fichier = choix.showSaveDialog(table.getScene().getWindow());
        if (fichier == null) return;
        try {
            CsvGenerator.generate(fichier.toPath(),
                    table.getColumns().stream().map(TableColumn::getText).toList(),
                    rapportActuel.salaires().stream().map(s -> table.getColumns().stream()
                            .map(c -> {
                                Object valeur = c.getCellData(s);
                                return valeur == null ? "" : valeur.toString();
                            }).toList()).toList());
        } catch (java.io.IOException e) {
            AlertUtil.showError("Export RH", e.getMessage());
        }
    }

    private static String formatNum(BigDecimal v) {
        return NumberFormat.getNumberInstance(LOCALE).format(v == null ? BigDecimal.ZERO : v);
    }
}
