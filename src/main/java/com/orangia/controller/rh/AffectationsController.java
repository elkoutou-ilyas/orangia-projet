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
        AffectationOuvrier a = new AffectationOuvrier();
        try { a.setIdOuvrier(id(ouvrier)); a.setIdFerme(id(ferme)); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Affectation", e.getMessage()); return; }
        a.setDateDebut(date.getValue()); a.setMotif(texte(motif)); a.setCreePar(acteur.getIdUtilisateur());
        executerEnArrierePlan(() -> { service.affecterOuvrier(a, acteur.getRole()); return null; }, ignored -> {});
    }
    @FXML private void transferer() {
        Long idOuvrier, idFerme;
        try { idOuvrier = id(ouvrier); idFerme = id(ferme); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Transfert", e.getMessage()); return; }
        LocalDate dateDebut = date.getValue(); String motifTransfert = texte(motif);
        executerEnArrierePlan(() -> {
            service.transfererOuvrier(idOuvrier, idFerme, dateDebut, motifTransfert,
                    acteur.getIdUtilisateur(), acteur.getRole());
            return null;
        }, ignored -> {});
    }
    @FXML private void historique() {
        try { charger(id(ouvrier)); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Historique", e.getMessage()); }
    }
    private void charger(Long idOuvrier) {
        executerEnArrierePlan(() -> service.consulterHistoriqueOuvrier(idOuvrier, acteur.getRole()),
                lignes -> table.getItems().setAll(lignes));
    }
}
