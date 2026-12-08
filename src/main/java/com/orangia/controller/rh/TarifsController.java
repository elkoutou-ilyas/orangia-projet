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
        executer(() -> {
            TarifOuvrier t = new TarifOuvrier();
            t.setIdOuvrier(id(ouvrier)); t.setModeRemuneration(texte(mode).toUpperCase());
            t.setMontant(new BigDecimal(texte(montant))); t.setDateDebut(date.getValue());
            service.creerTarif(t, acteur.getRole()); charger();
        });
    }
    @FXML private void historique() { executer(this::charger); }
    private void charger() { table.getItems().setAll(service.consulterHistoriqueTarifs(id(ouvrier), acteur.getRole())); }
}
