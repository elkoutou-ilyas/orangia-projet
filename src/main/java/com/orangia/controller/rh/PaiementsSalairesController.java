package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import com.orangia.util.AlertUtil;
import com.orangia.util.DashboardRefreshBus;
import com.orangia.util.PdfGenerator;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

public class PaiementsSalairesController extends BaseRH {
    private record Ligne(Salaire salaire, Ouvrier ouvrier, BigDecimal dejaPaye, BigDecimal reste,
                         String methode, String rib, String statutVirement, String referenceVirement) {}

    @FXML private TableView<Ligne> table;
    @FXML private ComboBox<Ferme> ferme;
    @FXML private ComboBox<String> filtreStatut;
    @FXML private DatePicker date;
    @FXML private Label kpiTotalDu, kpiVirementsRib, kpiEspeces, kpiReste, infoLabel;

    private PaiementService service;
    private OuvrierService ouvriers;
    private List<Ligne> toutesLignes = List.of();
    private static final Locale LOCALE = Locale.FRANCE;

    @FXML private void initialize() {
        date.setValue(LocalDate.now());
        filtreStatut.setItems(FXCollections.observableArrayList("Tous", "À payer", "Payé", "Virement RIB effectué"));
        filtreStatut.getSelectionModel().selectFirst();

        col(table, "Ouvrier", l -> l.ouvrier() == null ? "Ouvrier #" + l.salaire().getIdOuvrier()
                : l.ouvrier().getNom() + " " + l.ouvrier().getPrenom());
        col(table, "Type", l -> l.ouvrier() == null ? "—" : libelleType(l.ouvrier().getTypeRemuneration()));
        col(table, "Période", l -> l.salaire().getPeriodeDebut() + " – " + l.salaire().getPeriodeFin());
        col(table, "Salaire (DH)", l -> formatNum(l.salaire().getMontantTotal()));
        col(table, "Déjà payé", l -> formatNum(l.dejaPaye()));
        col(table, "Reste (DH)", l -> formatNum(l.reste()));
        col(table, "Méthode", Ligne::methode);
        col(table, "RIB bancaire", Ligne::rib);
        col(table, "Preuve / Statut virement", Ligne::statutVirement);
        col(table, "Réf. Virement", Ligne::referenceVirement);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        ferme.valueProperty().addListener((o, a, b) -> charger());
        filtreStatut.valueProperty().addListener((o, a, b) -> appliquerFiltre());
    }

    public void init(PaiementService s, FermeService f, OuvrierService o, Utilisateur u) {
        service = s; ouvriers = o; acteur = u;
        executerEnArrierePlan(() -> f.consulterFermes(Role.RH, null), liste -> {
            ferme.setItems(FXCollections.observableArrayList(liste));
            if (!liste.isEmpty()) ferme.getSelectionModel().selectFirst();
        });
    }

    private void charger() {
        Ferme selected = ferme.getValue();
        if (selected == null || service == null) return;
        executerEnArrierePlan(() -> {
            Map<Long, Ouvrier> parId = new HashMap<>();
            ouvriers.listerParFerme(selected.getIdFerme()).forEach(o -> parId.put(o.getIdOuvrier(), o));
            List<Ligne> lignes = new ArrayList<>();
            for (Salaire s : service.listerSalairesParFerme(selected.getIdFerme(), acteur.getRole())) {
                Ouvrier o = parId.get(s.getIdOuvrier());
                BigDecimal total = s.getMontantTotal() == null ? BigDecimal.ZERO : s.getMontantTotal();
                BigDecimal reste = service.calculerResteAPayer(s.getIdSalaire(), acteur.getRole());
                BigDecimal deja = total.subtract(reste).max(BigDecimal.ZERO);
                List<PaiementSalaire> historique = service.consulterPaiementsParSalaire(s.getIdSalaire(), acteur.getRole());
                PaiementSalaire dernier = historique.isEmpty() ? null : historique.get(0);

                String modeDef = o != null && "VIREMENT_RIB".equalsIgnoreCase(o.getModePaiementDefaut())
                        ? "Virement RIB" : "Espèces";
                String methode = dernier != null && dernier.getModePaiement() != null ? dernier.getModePaiement() : modeDef;
                String rib = dernier != null && dernier.getRibBeneficiaire() != null && !dernier.getRibBeneficiaire().isBlank()
                        ? dernier.getRibBeneficiaire()
                        : (o != null ? o.getRibMasque() : "—");
                String ref = dernier != null && dernier.getReferenceVirement() != null ? dernier.getReferenceVirement() : "—";
                String statutVir;
                if (reste.signum() > 0) {
                    statutVir = "⏳ À payer";
                } else if (methode.toUpperCase(Locale.ROOT).contains("VIREMENT") || methode.toUpperCase(Locale.ROOT).contains("RIB")) {
                    statutVir = "✓ Virement RIB effectué";
                } else {
                    statutVir = "✓ Espèces payées";
                }
                lignes.add(new Ligne(s, o, deja, reste, methode, rib, statutVir, ref));
            }
            return lignes;
        }, lignes -> {
            toutesLignes = lignes;
            appliquerFiltre();
        });
    }

    private void appliquerFiltre() {
        String st = filtreStatut.getValue();
        List<Ligne> filtres = toutesLignes.stream()
                .filter(l -> st == null || "Tous".equals(st)
                        || ("À payer".equals(st) && l.reste().signum() > 0)
                        || ("Payé".equals(st) && l.reste().signum() == 0)
                        || ("Virement RIB effectué".equals(st) && l.statutVirement().contains("Virement RIB")))
                .toList();
        table.getItems().setAll(filtres);

        BigDecimal totalDu = toutesLignes.stream().map(l -> nonNull(l.salaire().getMontantTotal())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalRib = toutesLignes.stream()
                .filter(l -> l.dejaPaye().signum() > 0 && l.methode().toUpperCase(Locale.ROOT).contains("VIREMENT"))
                .map(Ligne::dejaPaye).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalEsp = toutesLignes.stream()
                .filter(l -> l.dejaPaye().signum() > 0 && !l.methode().toUpperCase(Locale.ROOT).contains("VIREMENT"))
                .map(Ligne::dejaPaye).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalReste = toutesLignes.stream().map(Ligne::reste).reduce(BigDecimal.ZERO, BigDecimal::add);

        kpiTotalDu.setText(formatNum(totalDu) + " DH");
        kpiVirementsRib.setText(formatNum(totalRib) + " DH");
        kpiEspeces.setText(formatNum(totalEsp) + " DH");
        kpiReste.setText(formatNum(totalReste) + " DH");
    }

    @FXML private void payerSelection() {
        Ligne l;
        try { l = selection(table); }
        catch (RuntimeException e) { AlertUtil.showError("Paiement", e.getMessage()); return; }
        if (l.reste().signum() <= 0) {
            AlertUtil.showInfo("Paiement", "Ce salaire est déjà intégralement payé (" + l.statutVirement() + ").");
            return;
        }
        LocalDate jour = date.getValue();
        if (jour == null) {
            AlertUtil.showError("Paiement", "Choisissez une date de paiement.");
            return;
        }

        ComboBox<String> methodeBox = new ComboBox<>(FXCollections.observableArrayList("Espèces", "Virement RIB"));
        methodeBox.setValue(l.methode().toUpperCase(Locale.ROOT).contains("VIREMENT") ? "Virement RIB" : "Espèces");
        TextField ribField = new TextField(l.ouvrier() != null && l.ouvrier().getRibBancaire() != null ? l.ouvrier().getRibBancaire() : "");
        ribField.setPromptText("RIB bancaire (24 chiffres)");
        TextField refField = new TextField("VIR-" + jour.toString().replace("-", "") + "-S" + l.salaire().getIdSalaire());
        refField.setPromptText("Référence virement / reçu");
        ribField.disableProperty().bind(methodeBox.valueProperty().isEqualTo("Espèces"));

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Confirmer le paiement");
        dialog.setHeaderText("Ouvrier : " + (l.ouvrier() == null ? "#" + l.salaire().getIdOuvrier() : l.ouvrier().getNom() + " " + l.ouvrier().getPrenom())
                + "  —  Reste : " + formatNum(l.reste()) + " DH");
        dialog.getDialogPane().setContent(new VBox(8,
                new Label("Méthode de paiement"), methodeBox,
                new Label("RIB bénéficiaire"), ribField,
                new Label("Référence de preuve"), refField));
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;

        String chosen = methodeBox.getValue();
        boolean isRib = "Virement RIB".equals(chosen);
        String ribVal = ribField.getText() == null ? "" : ribField.getText().trim();
        if (isRib && ribVal.isBlank()) {
            AlertUtil.showError("Paiement", "Le RIB bancaire est obligatoire pour confirmer un virement.");
            return;
        }
        String refVal = refField.getText() == null || refField.getText().isBlank()
                ? "PAY-" + jour.toString().replace("-", "") + "-S" + l.salaire().getIdSalaire()
                : refField.getText().trim();

        executerEnArrierePlan(() -> {
            PaiementSalaire p = new PaiementSalaire();
            p.setIdSalaire(l.salaire().getIdSalaire());
            p.setMontantPaye(l.reste());
            p.setDatePaiement(jour);
            p.setModePaiement(chosen);
            p.setReference(refVal);
            if (isRib) {
                p.setRibBeneficiaire(ribVal);
                p.setStatutPaiement("VIREMENT_EFFECTUE");
                p.setDateVirement(OffsetDateTime.now());
                p.setReferenceVirement(refVal);
                p.setObservation("Virement bancaire RIB confirmé");
            } else {
                p.setStatutPaiement("CONFIRME");
                p.setObservation("Paiement espèces confirmé");
            }
            p.setEnregistrePar(acteur.getIdUtilisateur());
            service.enregistrerPaiementSalaire(p, acteur.getRole());
            DashboardRefreshBus.notifyDataChanged();
            return true;
        }, ok -> {
            charger();
            AlertUtil.showInfo("Paiement confirmé", isRib
                    ? "✓ Virement RIB effectué avec succès.\nRéférence : " + refVal
                    : "✓ Paiement en espèces confirmé.\nRéférence : " + refVal);
        });
    }

    @FXML private void payerTous() {
        LocalDate jour = date.getValue();
        Ferme f = ferme.getValue();
        List<Ligne> lignes = List.copyOf(table.getItems());
        if (f == null || jour == null) {
            AlertUtil.showError("Paiement salaires", "Sélectionnez une ferme et une date de paiement.");
            return;
        }
        if (lignes.stream().noneMatch(l -> l.reste().signum() > 0)) {
            AlertUtil.showInfo("Paiement salaires", "Tous les salaires de cette ferme sont déjà payés.");
            return;
        }
        executerEnArrierePlan(() -> {
            int payesRib = 0, payesEsp = 0;
            for (Ligne l : lignes) {
                if (l.reste().signum() <= 0) continue;
                boolean isRib = l.ouvrier() != null && "VIREMENT_RIB".equalsIgnoreCase(l.ouvrier().getModePaiementDefaut());
                PaiementSalaire p = new PaiementSalaire();
                p.setIdSalaire(l.salaire().getIdSalaire());
                p.setMontantPaye(l.reste());
                p.setDatePaiement(jour);
                p.setModePaiement(isRib ? "Virement RIB" : "Espèces");
                String ref = (isRib ? "VIR-" : "ESP-") + jour.toString().replace("-", "") + "-S" + l.salaire().getIdSalaire();
                p.setReference(ref);
                if (isRib) {
                    p.setRibBeneficiaire(l.ouvrier().getRibBancaire());
                    p.setStatutPaiement("VIREMENT_EFFECTUE");
                    p.setDateVirement(OffsetDateTime.now());
                    p.setReferenceVirement(ref);
                    p.setObservation("Virement bancaire groupé — " + f.getNomFerme());
                    payesRib++;
                } else {
                    p.setStatutPaiement("CONFIRME");
                    p.setObservation("Paiement espèces groupé — " + f.getNomFerme());
                    payesEsp++;
                }
                p.setEnregistrePar(acteur.getIdUtilisateur());
                service.enregistrerPaiementSalaire(p, acteur.getRole());
            }
            DashboardRefreshBus.notifyDataChanged();
            return new int[]{payesRib, payesEsp};
        }, counts -> {
            charger();
            AlertUtil.showInfo("Paiement ferme confirmé",
                    "Ferme : " + f.getNomFerme() + "\n• " + counts[0] + " virement(s) RIB effectué(s)\n• " + counts[1] + " paiement(s) espèces confirmé(s)");
        });
    }

    @FXML private void exporterPdf() {
        if (table.getItems().isEmpty()) {
            AlertUtil.showError("Export PDF", "Aucun paiement à exporter.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setInitialFileName("paiements-salaires.pdf");
        var file = fc.showSaveDialog(table.getScene().getWindow());
        if (file == null) return;
        Ferme f = ferme.getValue();
        List<Ligne> items = List.copyOf(table.getItems());

        double rib = items.stream().filter(l -> l.methode().toUpperCase(Locale.ROOT).contains("VIREMENT"))
                .mapToDouble(l -> l.dejaPaye().doubleValue()).sum();
        double esp = items.stream().filter(l -> !l.methode().toUpperCase(Locale.ROOT).contains("VIREMENT"))
                .mapToDouble(l -> l.dejaPaye().doubleValue()).sum();
        double rest = items.stream().mapToDouble(l -> l.reste().doubleValue()).sum();

        PdfGenerator.DashboardReportSpec spec = new PdfGenerator.DashboardReportSpec(
                "Paiements des Salaires — " + (f == null ? "Ferme" : f.getNomFerme()),
                "Suivi des règlements par Espèces et Virements RIB avec références certifiées",
                "ESPACE RH · TRÉSORERIE PAIE",
                "Date : " + (date.getValue() == null ? LocalDate.now() : date.getValue()),
                List.of(
                        new PdfGenerator.KpiCard("Total salaires", kpiTotalDu.getText(), "Engagement ferme"),
                        new PdfGenerator.KpiCard("Virements RIB", kpiVirementsRib.getText(), "Virements confirmés"),
                        new PdfGenerator.KpiCard("Espèces", kpiEspeces.getText(), "Règlements caisse"),
                        new PdfGenerator.KpiCard("Reste à payer", kpiReste.getText(), "Solde ouvert")
                ),
                "Répartition des paiements", String.valueOf(items.size()), "Dossiers",
                List.of(
                        new PdfGenerator.ChartItem("Virement RIB", rib),
                        new PdfGenerator.ChartItem("Espèces", esp),
                        new PdfGenerator.ChartItem("Reste à payer", rest)
                ),
                null, List.of(), "",
                null, null, null, List.of(),
                "Détail des paiements et preuves de virement",
                table.getColumns().stream().map(TableColumn::getText).toList(),
                items.stream().map(l -> table.getColumns().stream()
                        .map(c -> Objects.toString(c.getCellData(l), "")).toList()).toList(),
                "PAYÉ RIB : " + kpiVirementsRib.getText() + "   |   ESPÈCES : " + kpiEspeces.getText() + "   |   RESTE : " + kpiReste.getText()
        );
        PdfGenerator.generateDashboardReport(file.toPath(), spec);
        AlertUtil.showInfo("Export PDF", "Rapport des paiements généré avec succès.");
    }

    private static String libelleType(String type) {
        if (type == null) return "Journalier";
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "HORAIRE" -> "Horaire";
            case "MENSUEL" -> "Mensuel / Caporal";
            default -> "Journalier";
        };
    }
    private static BigDecimal nonNull(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static String formatNum(BigDecimal v) { return NumberFormat.getNumberInstance(LOCALE).format(nonNull(v)); }
}
