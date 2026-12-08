package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class PaiementsSalairesController extends BaseRH {
    @FXML private TableView<PaiementSalaire> table;
    @FXML private TextField salaire, montant, mode, reference, observation;
    @FXML private DatePicker date;
    @FXML private Label reste;
    private PaiementService service;

    @FXML private void initialize() {
        col(table, "Date", PaiementSalaire::getDatePaiement);
        col(table, "Montant", PaiementSalaire::getMontantPaye);
        col(table, "Mode", PaiementSalaire::getModePaiement);
        col(table, "Référence", PaiementSalaire::getReference);
        col(table, "Observation", PaiementSalaire::getObservation);
    }
    public void init(PaiementService s, Utilisateur u) { service = s; acteur = u; }

    @FXML private void payer() {
        executer(() -> {
            PaiementSalaire p = new PaiementSalaire();
            p.setIdSalaire(id(salaire)); p.setMontantPaye(new BigDecimal(texte(montant)));
            p.setDatePaiement(date.getValue()); p.setModePaiement(texte(mode).toUpperCase());
            p.setReference(texte(reference)); p.setObservation(texte(observation));
            p.setEnregistrePar(acteur.getIdUtilisateur());
            service.enregistrerPaiementSalaire(p, acteur.getRole()); charger();
        });
    }
    @FXML private void historique() { executer(this::charger); }
    private void charger() {
        table.getItems().setAll(service.consulterPaiementsParSalaire(id(salaire), acteur.getRole()));
        reste.setText("Reste à payer : " + service.calculerResteAPayer(id(salaire), acteur.getRole()));
    }
}
