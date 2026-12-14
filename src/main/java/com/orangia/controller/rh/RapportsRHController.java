package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class RapportsRHController extends BaseRH {
    private record Rapport(List<Salaire> salaires, BigDecimal total) {}
    @FXML private TableView<Salaire> table;
    @FXML private DatePicker debut, fin;
    @FXML private Label stats;
    private RapportRHService service;
    private Rapport rapportActuel;

    @FXML private void initialize() {
        col(table, "Ouvrier", Salaire::getIdOuvrier);
        col(table, "Ferme", Salaire::getIdFerme);
        col(table, "Du", Salaire::getPeriodeDebut);
        col(table, "Au", Salaire::getPeriodeFin);
        col(table, "Total", Salaire::getMontantTotal);
        col(table, "Statut", Salaire::getStatut);
    }
    public void init(RapportRHService s, Utilisateur u) { service = s; acteur = u; }

    @FXML private void generer() {
        LocalDate dateDebut = debut.getValue(); LocalDate dateFin = fin.getValue();
        executerEnArrierePlan(() -> {
            List<Salaire> salaires = service.genererRapportSalairesPeriode(dateDebut, dateFin, acteur.getRole());
            BigDecimal total = salaires.stream().map(Salaire::getMontantTotal)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Rapport(salaires, total);
        }, rapport -> {
            rapportActuel = rapport;
            table.getItems().setAll(rapport.salaires());
            stats.setText(rapport.salaires().size() + " salaire(s), total : " + rapport.total());
        });
    }
    @FXML private void exporterPdf() {
        executer(() -> {
            if (table.getItems().isEmpty()) throw new IllegalStateException("Générez d'abord le rapport.");
            var choix = new javafx.stage.FileChooser();
            choix.setInitialFileName("rapport-rh.pdf");
            var fichier = choix.showSaveDialog(table.getScene().getWindow());
            if (fichier == null) return;
            com.orangia.util.PdfGenerator.generateTableReport(fichier.toPath(), "Rapport RH", stats.getText(),
                    table.getColumns().stream().map(TableColumn::getText).toList(),
                    table.getItems().stream().map(s -> table.getColumns().stream()
                            .map(c -> String.valueOf(c.getCellData(s))).toList()).toList());
        });
    }

    @FXML private void exporterCsv() {
        if (rapportActuel == null || rapportActuel.salaires().isEmpty()) {
            com.orangia.util.AlertUtil.showError("Export RH", "Générez d'abord un rapport contenant des salaires.");
            return;
        }
        var choix = new javafx.stage.FileChooser();
        choix.setInitialFileName("rapport-rh.csv");
        var fichier = choix.showSaveDialog(table.getScene().getWindow());
        if (fichier == null) return;
        try {
            com.orangia.util.CsvGenerator.generate(fichier.toPath(),
                    table.getColumns().stream().map(TableColumn::getText).toList(),
                    rapportActuel.salaires().stream().map(s -> table.getColumns().stream()
                            .map(c -> {
                                Object valeur = c.getCellData(s);
                                return valeur == null ? "" : valeur.toString();
                            }).toList()).toList());
        } catch (java.io.IOException e) {
            com.orangia.util.AlertUtil.showError("Export RH", e.getMessage());
        }
    }
}
