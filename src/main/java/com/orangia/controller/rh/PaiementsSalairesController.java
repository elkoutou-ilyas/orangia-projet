package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class PaiementsSalairesController extends BaseRH {
    private record EtatPaiements(List<PaiementSalaire> paiements, BigDecimal reste) {}
    @FXML private TableView<PaiementSalaire> table;
    @FXML private TextField salaire, montant, reference, observation;
    @FXML private ComboBox<String> mode;
    @FXML private DatePicker date;
    @FXML private Label reste;
    private PaiementService service;

    @FXML private void initialize() {
        mode.setItems(FXCollections.observableArrayList("Espèces", "Virement bancaire", "Autre mode autorisé"));
        col(table, "Date", PaiementSalaire::getDatePaiement);
        col(table, "Montant", PaiementSalaire::getMontantPaye);
        col(table, "Mode", PaiementSalaire::getModePaiement);
        col(table, "Référence", PaiementSalaire::getReference);
        col(table, "Observation", PaiementSalaire::getObservation);
    }
    public void init(PaiementService s, Utilisateur u) { service = s; acteur = u; }

    @FXML private void payer() {
        PaiementSalaire p = new PaiementSalaire();
        try { p.setIdSalaire(id(salaire)); p.setMontantPaye(new BigDecimal(texte(montant))); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Paiement salaire", e.getMessage()); return; }
        p.setDatePaiement(date.getValue()); p.setModePaiement(mode.getValue());
        p.setReference(texte(reference)); p.setObservation(texte(observation));
        p.setEnregistrePar(acteur.getIdUtilisateur());
        executerEnArrierePlan(() -> {
            service.enregistrerPaiementSalaire(p, acteur.getRole());
            return chargerEtat(p.getIdSalaire());
        }, this::afficher);
    }
    @FXML private void historique() {
        try { charger(id(salaire)); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Historique des paiements", e.getMessage()); }
    }
    private void charger(Long idSalaire) {
        executerEnArrierePlan(() -> chargerEtat(idSalaire), this::afficher);
    }
    private EtatPaiements chargerEtat(Long idSalaire) {
        return new EtatPaiements(service.consulterPaiementsParSalaire(idSalaire, acteur.getRole()),
                service.calculerResteAPayer(idSalaire, acteur.getRole()));
    }
    private void afficher(EtatPaiements etat) {
        table.getItems().setAll(etat.paiements());
        reste.setText("Reste à payer : " + etat.reste());
    }
}
