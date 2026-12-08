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
    public void init(DemandeDepenseService s, Utilisateur u) { service = s; acteur = u; executer(this::afficher); }
    @FXML private void creer() {
        executer(() -> {
            DemandeDepense d = new DemandeDepense();
            d.setIdFerme(acteur.getIdFerme());
            d.setSujet(sujet.getText());
            d.setCategorie(categorie.getText());
            d.setMontantEstime(new BigDecimal(montant.getText().trim()));
            d.setJustification(justification.getText());
            d.setDateDemande(LocalDate.now());
            service.createDemande(acteur.getIdUtilisateur(), d);
            afficher();
        });
    }
    private void afficher() {
        liste.getItems().setAll(service.getDemandesByFerme(acteur.getIdUtilisateur(), acteur.getIdFerme()).stream()
            .map(d -> d.getDateDemande() + " | " + d.getSujet() + " | " + d.getMontantEstime() + " | " + d.getStatut()).toList());
    }
}
