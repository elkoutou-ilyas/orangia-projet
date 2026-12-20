package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import com.orangia.util.AlertUtil;
import com.orangia.util.PdfGenerator;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class SalairesController extends BaseRH {
    private record Ligne(Ouvrier ouvrier, TarifOuvrier tarif, String mode, BigDecimal heures,
                         BigDecimal heuresReq, long joursPresents, long absencesInjust, Salaire salaire) {}

    @FXML private TableView<Ligne> table;
    @FXML private ComboBox<Ferme> ferme;
    @FXML private ComboBox<String> typeFiltre, modePeriode;
    @FXML private Button periodeButton;
    @FXML private Label kpiMasse, kpiPrimes, kpiHeures, kpiEffectif;

    private SalaireService service;
    private OuvrierService ouvriers;
    private FermeService fermes;
    private TarifService tarifs;
    private LocalDate dateReference = LocalDate.now();
    private List<Ligne> toutesLignes = List.of();
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private void initialize() {
        typeFiltre.setItems(FXCollections.observableArrayList("Tous les types", "Journalier", "Horaire", "Mensuel / Caporal"));
        typeFiltre.getSelectionModel().selectFirst();
        modePeriode.setItems(FXCollections.observableArrayList("Quinzaine", "Mois complet"));
        modePeriode.getSelectionModel().select("Mois complet");
        mettreAJourTextePeriode();

        col(table, "Code", l -> l.ouvrier().getCodeOuvrier());
        col(table, "Ouvrier", l -> l.ouvrier().getNom() + " " + l.ouvrier().getPrenom());
        col(table, "Type", l -> libelleMode(l.mode()));
        col(table, "Catégorie", l -> l.ouvrier().getCategorieOuvrier());
        col(table, "Prés./Abs.", l -> l.joursPresents() + " j / " + l.absencesInjust() + " abs");
        col(table, "Heures (faites / req.)", l -> "HORAIRE".equalsIgnoreCase(l.mode())
                ? l.heures() + "h / " + l.heuresReq() + "h" : "—");
        col(table, "Tarif", l -> l.tarif() == null ? "Auto" : l.tarif().getMontant() + " DH");
        col(table, "Base (DH)", l -> formatNum(l.salaire().getMontantBase()));
        col(table, "Prime (DH)", l -> formatNum(l.salaire().getMontantPrime()));
        col(table, "Total (DH)", l -> formatNum(l.salaire().getMontantTotal()));
        col(table, "Paiement", l -> "VIREMENT_RIB".equalsIgnoreCase(l.ouvrier().getModePaiementDefaut()) ? "Virement RIB" : "Espèces");
        col(table, "Statut", l -> l.salaire().getStatut());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        ferme.valueProperty().addListener((o, a, b) -> charger());
        typeFiltre.valueProperty().addListener((o, a, b) -> appliquerFiltre());
        modePeriode.valueProperty().addListener((o, a, b) -> {
            mettreAJourTextePeriode();
            charger();
        });
    }

    public void init(SalaireService s, OuvrierService o, FermeService f, TarifService t, Utilisateur u) {
        service = s; ouvriers = o; fermes = f; tarifs = t; acteur = u;
        executerEnArrierePlan(() -> fermes.consulterFermes(Role.RH, null), liste -> {
            ferme.setItems(FXCollections.observableArrayList(liste));
            if (!liste.isEmpty()) ferme.getSelectionModel().selectFirst();
        });
    }

    @FXML private void choisirPeriode() {
        DatePicker picker = new DatePicker(dateReference);
        Dialog<LocalDate> dialog = new Dialog<>();
        dialog.setTitle("Période de paie");
        dialog.setHeaderText("Choisissez une date de référence pour la période.");
        dialog.getDialogPane().setContent(picker);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(button -> button == ButtonType.OK ? picker.getValue() : null);
        dialog.showAndWait().ifPresent(date -> {
            dateReference = date;
            mettreAJourTextePeriode();
            charger();
        });
    }

    private void mettreAJourTextePeriode() {
        LocalDate[] p = periodeSelectionnee();
        periodeButton.setText("📅 " + p[0].format(FORMAT) + " → " + p[1].format(FORMAT));
    }

    private LocalDate[] periodeSelectionnee() {
        YearMonth mois = YearMonth.from(dateReference);
        if ("Mois complet".equals(modePeriode.getValue())) {
            return new LocalDate[]{mois.atDay(1), mois.atEndOfMonth()};
        }
        if (dateReference.getDayOfMonth() <= 15) return new LocalDate[]{mois.atDay(1), mois.atDay(15)};
        return new LocalDate[]{mois.atDay(16), mois.atEndOfMonth()};
    }

    private static String libelleMode(String mode) {
        if (mode == null) return "Journalier";
        return switch (mode.toUpperCase(Locale.ROOT)) {
            case "HORAIRE" -> "Horaire";
            case "JOURNALIER" -> "Journalier";
            case "MENSUEL" -> "Mensuel / Caporal";
            default -> mode;
        };
    }

    @FXML private void charger() {
        Ferme selected = ferme.getValue();
        LocalDate[] periode = periodeSelectionnee();
        LocalDate d = periode[0], finPeriode = periode[1];
        if (service == null || selected == null) return;
        executerEnArrierePlan(() -> {
            List<Ligne> lignes = new ArrayList<>();
            Map<Long, Salaire> dejaCalcules = new HashMap<>();
            for (Salaire s : service.listerParFerme(selected.getIdFerme())) {
                if (d.equals(s.getPeriodeDebut()) && finPeriode.equals(s.getPeriodeFin())) {
                    dejaCalcules.put(s.getIdOuvrier(), s);
                }
            }
            BigDecimal hReq = service.heuresRequisesJour();
            List<Ouvrier> roster = ouvriers.listerParFerme(selected.getIdFerme()).stream()
                    .filter(o -> "ACTIF".equalsIgnoreCase(o.getStatut()))
                    .sorted(Comparator.comparing(Ouvrier::getNom, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .toList();
            for (Ouvrier o : roster) {
                try {
                    Salaire salaire = dejaCalcules.get(o.getIdOuvrier());
                    if (salaire == null) salaire = service.calculerSalairePeriode(o.getIdOuvrier(), d, finPeriode);
                    BigDecimal heures = service.heuresValideesPeriode(o.getIdOuvrier(), d, finPeriode);
                    Map<String, Long> statsPres = service.resumePresencesPeriode(o.getIdOuvrier(), d, finPeriode);
                    TarifOuvrier tarif = tarifs.consulterTarifApplicable(o.getIdOuvrier(), d, acteur.getRole()).orElse(null);
                    String mode = tarif != null && tarif.getModeRemuneration() != null
                            ? tarif.getModeRemuneration()
                            : (o.getTypeRemuneration() != null ? o.getTypeRemuneration() : "JOURNALIER");
                    lignes.add(new Ligne(o, tarif, mode, heures, hReq,
                            statsPres.getOrDefault("presents", 0L),
                            statsPres.getOrDefault("absencesInjustifiees", 0L), salaire));
                } catch (RuntimeException ignored) {
                    // Ignore workers missing configuration so others still render cleanly
                }
            }
            return lignes;
        }, lignes -> {
            toutesLignes = lignes;
            appliquerFiltre();
        });
    }

    private void appliquerFiltre() {
        String tf = typeFiltre.getValue();
        List<Ligne> filtres = toutesLignes.stream()
                .filter(l -> tf == null || "Tous les types".equals(tf)
                        || ("Journalier".equals(tf) && "JOURNALIER".equalsIgnoreCase(l.mode()))
                        || ("Horaire".equals(tf) && "HORAIRE".equalsIgnoreCase(l.mode()))
                        || ("Mensuel / Caporal".equals(tf) && "MENSUEL".equalsIgnoreCase(l.mode())))
                .toList();
        table.getItems().setAll(filtres);

        BigDecimal total = filtres.stream().map(l -> nonNull(l.salaire().getMontantTotal())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal primes = filtres.stream().map(l -> nonNull(l.salaire().getMontantPrime())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal heures = filtres.stream().map(l -> nonNull(l.heures())).reduce(BigDecimal.ZERO, BigDecimal::add);
        kpiMasse.setText(formatNum(total) + " DH");
        kpiPrimes.setText(formatNum(primes) + " DH");
        kpiHeures.setText(formatNum(heures) + " h");
        kpiEffectif.setText(String.valueOf(filtres.size()));
    }

    @FXML private void exporterPdf() {
        if (table.getItems().isEmpty()) {
            AlertUtil.showError("Export PDF", "Aucun salaire affiché à exporter.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setInitialFileName("salaires-orangia.pdf");
        var file = fc.showSaveDialog(table.getScene().getWindow());
        if (file == null) return;
        List<Ligne> items = List.copyOf(table.getItems());
        Ferme f = ferme.getValue();
        LocalDate[] p = periodeSelectionnee();

        Map<String, Double> parType = new LinkedHashMap<>();
        List<PdfGenerator.ChartItem> ranking = new ArrayList<>();
        for (Ligne l : items) {
            parType.merge(libelleMode(l.mode()), nonNull(l.salaire().getMontantTotal()).doubleValue(), Double::sum);
            ranking.add(new PdfGenerator.ChartItem(l.ouvrier().getNom() + " " + l.ouvrier().getPrenom(),
                    nonNull(l.salaire().getMontantTotal()).doubleValue()));
        }
        ranking.sort(Comparator.comparingDouble(PdfGenerator.ChartItem::value).reversed());

        PdfGenerator.DashboardReportSpec spec = new PdfGenerator.DashboardReportSpec(
                "État des Salaires — " + (f == null ? "Toutes fermes" : f.getNomFerme()),
                "Calcul certifié selon les présences validées et les paramètres système Admin",
                "ESPACE RH · PAIE",
                "Période : " + p[0].format(FORMAT) + " au " + p[1].format(FORMAT),
                List.of(
                        new PdfGenerator.KpiCard("Masse salariale", kpiMasse.getText(), "Total période"),
                        new PdfGenerator.KpiCard("Primes accordées", kpiPrimes.getText(), "Assiduité Cabran"),
                        new PdfGenerator.KpiCard("Heures validées", kpiHeures.getText(), "Total pointages"),
                        new PdfGenerator.KpiCard("Ouvriers", kpiEffectif.getText(), "Actifs rémunérés")
                ),
                "Répartition par type", kpiEffectif.getText(), "Ouvriers",
                parType.entrySet().stream().map(e -> new PdfGenerator.ChartItem(e.getKey(), e.getValue())).toList(),
                "Top rémunérations", ranking.stream().limit(7).toList(), "DH",
                null, null, null, List.of(),
                "Détail des salaires calculés",
                table.getColumns().stream().map(TableColumn::getText).toList(),
                items.stream().map(s -> table.getColumns().stream()
                        .map(c -> Objects.toString(c.getCellData(s), "")).toList()).toList(),
                "TOTAL MASSE SALARIALE : " + kpiMasse.getText() + "   |   TOTAL PRIMES : " + kpiPrimes.getText()
        );
        PdfGenerator.generateDashboardReport(file.toPath(), spec);
        AlertUtil.showInfo("Export PDF", "Rapport des salaires généré avec succès.");
    }

    private static BigDecimal nonNull(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static String formatNum(BigDecimal v) {
        return NumberFormat.getNumberInstance(LOCALE).format(nonNull(v));
    }
}
