package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class SalairesController extends BaseRH {
    @FXML private TableView<Salaire> table;
    @FXML private TextField ouvrier;
    @FXML private DatePicker debut, fin;
    private SalaireService service;

    @FXML private void initialize() {
        col(table, "ID", Salaire::getIdSalaire);
        col(table, "Du", Salaire::getPeriodeDebut);
        col(table, "Au", Salaire::getPeriodeFin);
        col(table, "Base", Salaire::getMontantBase);
        col(table, "Prime", Salaire::getMontantPrime);
        col(table, "Total", Salaire::getMontantTotal);
        col(table, "Statut", Salaire::getStatut);
    }
    public void init(SalaireService s, Utilisateur u) { service = s; acteur = u; }

    @FXML private void calculer() {
        executer(() -> { service.calculerSalairePeriode(id(ouvrier), debut.getValue(), fin.getValue()); charger(); });
    }
    @FXML private void historique() { executer(this::charger); }
    private void charger() { table.getItems().setAll(service.listerParOuvrier(id(ouvrier))); }
}
