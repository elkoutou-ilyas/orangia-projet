package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class TarifsController extends BaseRH {
    private record ModeOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }

    @FXML private TableView<TarifOuvrier> table;
    @FXML private TextField ouvrier, montant;
    @FXML private ComboBox<ModeOption> mode;
    @FXML private DatePicker date;
    private TarifService service;

    @FXML private void initialize() {
        mode.setItems(FXCollections.observableArrayList(
                new ModeOption("Horaire", "HORAIRE"),
                new ModeOption("Journalier", "JOURNALIER"),
                new ModeOption("Mensuel", "MENSUEL")));
        col(table, "Mode", TarifOuvrier::getModeRemuneration);
        col(table, "Montant", TarifOuvrier::getMontant);
        col(table, "Début", TarifOuvrier::getDateDebut);
        col(table, "Fin", TarifOuvrier::getDateFin);
    }
    public void init(TarifService s, Utilisateur u) { service = s; acteur = u; }

    /** Un changement de tarif crée une nouvelle ligne pour garder l'historique. */
    @FXML private void creer() {
        TarifOuvrier t = new TarifOuvrier();
        try { t.setIdOuvrier(id(ouvrier)); t.setMontant(new BigDecimal(texte(montant))); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Tarifs", e.getMessage()); return; }
        if (mode.getValue() == null) {
            com.orangia.util.AlertUtil.showError("Tarifs", "Sélectionnez un mode de rémunération.");
            return;
        }
        t.setModeRemuneration(mode.getValue().valeurBase()); t.setDateDebut(date.getValue());
        executerEnArrierePlan(() -> {
            service.creerTarif(t, acteur.getRole());
            return service.consulterHistoriqueTarifs(t.getIdOuvrier(), acteur.getRole());
        }, lignes -> table.getItems().setAll(lignes));
    }
    @FXML private void historique() {
        try { charger(id(ouvrier)); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Historique tarifs", e.getMessage()); }
    }
    private void charger(Long idOuvrier) {
        executerEnArrierePlan(() -> service.consulterHistoriqueTarifs(idOuvrier, acteur.getRole()),
                lignes -> table.getItems().setAll(lignes));
    }
}
