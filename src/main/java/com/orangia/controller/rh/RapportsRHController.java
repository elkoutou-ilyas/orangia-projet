package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class RapportsRHController extends BaseRH {
    @FXML private TableView<Salaire> table;
    @FXML private DatePicker debut, fin;
    @FXML private Label stats;
    private RapportRHService service;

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
        executer(() -> {
            table.getItems().setAll(service.genererRapportSalairesPeriode(debut.getValue(), fin.getValue(), acteur.getRole()));
            BigDecimal total = table.getItems().stream().map(Salaire::getMontantTotal)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            stats.setText(table.getItems().size() + " salaire(s), total : " + total);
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
}
