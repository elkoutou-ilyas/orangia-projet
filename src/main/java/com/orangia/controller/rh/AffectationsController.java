package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class AffectationsController extends BaseRH {
    @FXML private TableView<AffectationOuvrier> table;
    @FXML private TextField ouvrier, ferme, motif;
    @FXML private DatePicker date;
    private AffectationService service;

    @FXML private void initialize() {
        col(table, "Ouvrier", AffectationOuvrier::getIdOuvrier);
        col(table, "Ferme", AffectationOuvrier::getIdFerme);
        col(table, "Début", AffectationOuvrier::getDateDebut);
        col(table, "Fin", AffectationOuvrier::getDateFin);
        col(table, "Motif", AffectationOuvrier::getMotif);
    }
    public void init(AffectationService s, Utilisateur u) { service = s; acteur = u; }

    @FXML private void affecter() {
        executer(() -> {
            AffectationOuvrier a = new AffectationOuvrier();
            a.setIdOuvrier(id(ouvrier)); a.setIdFerme(id(ferme)); a.setDateDebut(date.getValue());
            a.setMotif(texte(motif)); a.setCreePar(acteur.getIdUtilisateur());
            service.affecterOuvrier(a, acteur.getRole()); charger();
        });
    }
    @FXML private void transferer() {
        executer(() -> {
            service.transfererOuvrier(id(ouvrier), id(ferme), date.getValue(), texte(motif),
                    acteur.getIdUtilisateur(), acteur.getRole());
            charger();
        });
    }
    @FXML private void historique() { executer(this::charger); }
    private void charger() { table.getItems().setAll(service.consulterHistoriqueOuvrier(id(ouvrier), acteur.getRole())); }
}
