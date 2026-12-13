package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class TarifsController extends BaseRH {
    @FXML private TableView<TarifOuvrier> table;
    @FXML private TextField ouvrier, mode, montant;
    @FXML private DatePicker date;
    private TarifService service;

    @FXML private void initialize() {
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
        t.setModeRemuneration(texte(mode).toUpperCase()); t.setDateDebut(date.getValue());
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
