package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class DemandesDepensesController extends BaseResponsable {
    @FXML private TextField sujet, categorie, montant, justification;
    @FXML private ListView<String> liste;
    private DemandeDepenseService service;
    public void init(DemandeDepenseService s, Utilisateur u) { service = s; acteur = u; afficher(); }
    @FXML private void creer() {
        DemandeDepense d = new DemandeDepense();
        try { d.setMontantEstime(new BigDecimal(montant.getText().trim())); }
        catch (NumberFormatException e) { com.orangia.util.AlertUtil.showError("Demande de dépense", "Le montant doit être numérique."); return; }
        d.setIdFerme(acteur.getIdFerme());
        d.setSujet(sujet.getText());
        d.setCategorie(categorie.getText());
        d.setJustification(justification.getText());
        d.setDateDemande(LocalDate.now());
        executerEnArrierePlan(() -> {
            service.createDemande(acteur.getIdUtilisateur(), d);
            return chargerLignes();
        }, listeCourante -> liste.getItems().setAll(listeCourante));
    }
    private void afficher() {
        executerEnArrierePlan(this::chargerLignes, lignes -> liste.getItems().setAll(lignes));
    }
    private List<String> chargerLignes() {
        return service.getDemandesByFerme(acteur.getIdUtilisateur(), acteur.getIdFerme()).stream()
            .map(d -> d.getDateDemande() + " | " + d.getSujet() + " | " + d.getMontantEstime() + " | " + d.getStatut()).toList();
    }
}
