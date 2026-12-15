package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class DemandesDepensesController extends BaseResponsable {
    private record CategorieOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }
    @FXML private TextField sujet, montant, justification;
    @FXML private ComboBox<CategorieOption> categorie;
    @FXML private ListView<String> liste;
    private DemandeDepenseService service;
    public void init(DemandeDepenseService s, Utilisateur u) {
        service = s; acteur = u;
        categorie.setItems(FXCollections.observableArrayList(
                new CategorieOption("Main-d'œuvre", "MAIN_OEUVRE"),
                new CategorieOption("Matériel et équipements", "MATERIEL"),
                new CategorieOption("Carburant et transport", "CARBURANT"),
                new CategorieOption("Entretien et réparation", "ENTRETIEN"),
                new CategorieOption("Irrigation et eau", "IRRIGATION"),
                new CategorieOption("Engrais", "ENGRAIS"),
                new CategorieOption("Électricité", "ELECTRICITE"),
                new CategorieOption("Autres", "AUTRES")));
        afficher();
    }
    @FXML private void creer() {
        DemandeDepense d = new DemandeDepense();
        try { d.setMontantEstime(new BigDecimal(montant.getText().trim())); }
        catch (NumberFormatException e) { com.orangia.util.AlertUtil.showError("Demande de dépense", "Le montant doit être numérique."); return; }
        if (categorie.getValue() == null) {
            com.orangia.util.AlertUtil.showError("Demande de dépense", "Sélectionnez une catégorie.");
            return;
        }
        d.setIdFerme(acteur.getIdFerme());
        d.setSujet(sujet.getText());
        d.setCategorie(categorie.getValue().valeurBase());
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
