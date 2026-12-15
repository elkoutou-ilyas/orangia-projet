package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class OuvriersController extends BaseRH {
    private record Option(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }

    @FXML private TableView<Ouvrier> table;
    @FXML private TextField code, nom, prenom, cin, poste, telephone, recherche;
    @FXML private ComboBox<Option> contrat, categorie;
    @FXML private DatePicker embauche;
    private OuvrierService service;
    private List<Ouvrier> tous = List.of();

    @FXML private void initialize() {
        contrat.setItems(FXCollections.observableArrayList(
                new Option("Journalier", "JOURNALIER"),
                new Option("Temporaire", "TEMPORAIRE"),
                new Option("Permanent", "PERMANENT")));
        contrat.getSelectionModel().select(2);
        categorie.setItems(FXCollections.observableArrayList(
                new Option("Ouvrier standard", "NORMAL"),
                new Option("Cabran", "CABRAN"),
                new Option("Naïb", "NAIB")));
        col(table, "Code", Ouvrier::getCodeOuvrier);
        col(table, "Nom", Ouvrier::getNom);
        col(table, "Prénom", Ouvrier::getPrenom);
        col(table, "CIN", Ouvrier::getCin);
        col(table, "Poste", Ouvrier::getPoste);
        col(table, "Statut", Ouvrier::getStatut);
        recherche.textProperty().addListener((o, a, b) -> filtrer());
        table.getSelectionModel().selectedItemProperty().addListener((o, a, v) -> {
            if (v == null) return;
            code.setText(v.getCodeOuvrier()); nom.setText(v.getNom()); prenom.setText(v.getPrenom());
            cin.setText(v.getCin()); poste.setText(v.getPoste());
            selectionner(contrat, v.getTypeContrat());
            selectionner(categorie, v.getCategorieOuvrier());
            telephone.setText(v.getTelephone());
            embauche.setValue(v.getDateEmbauche());
        });
    }
    public void init(OuvrierService s, Utilisateur u) { service = s; acteur = u; charger(); }

    @FXML private void creer() {
        Ouvrier nouveau;
        try { nouveau = remplir(new Ouvrier()); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Ouvriers", e.getMessage()); return; }
        executerEnArrierePlan(() -> { service.creerOuvrier(nouveau); return service.listerTous(); }, this::afficher);
    }
    @FXML private void modifier() {
        Long id; Ouvrier formulaire;
        try { id = selection(table).getIdOuvrier(); formulaire = remplir(new Ouvrier()); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Ouvriers", e.getMessage()); return; }
        executerEnArrierePlan(() -> {
            Ouvrier ouvrier = service.trouverParId(id).orElseThrow();
            appliquer(formulaire, ouvrier);
            service.modifierOuvrier(ouvrier);
            return service.listerTous();
        }, this::afficher);
    }
    @FXML private void desactiver() { statut("INACTIF"); }
    @FXML private void reactiver() { statut("ACTIF"); }

    private void statut(String s) {
        Long id;
        try { id = selection(table).getIdOuvrier(); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Ouvriers", e.getMessage()); return; }
        executerEnArrierePlan(() -> { service.changerStatut(id, s); return service.listerTous(); }, this::afficher);
    }
    private Ouvrier remplir(Ouvrier o) {
        o.setCodeOuvrier(valeur(code)); o.setNom(valeur(nom)); o.setPrenom(valeur(prenom));
        o.setCin(valeur(cin)); o.setPoste(valeur(poste));
        o.setTypeContrat(valeurBase(contrat));
        o.setCategorieOuvrier(valeurBase(categorie));
        o.setTelephone(valeur(telephone));
        o.setDateEmbauche(embauche.getValue());
        return o;
    }
    private static String valeur(TextField f) { return f.getText() == null || f.getText().isBlank() ? null : texte(f); }
    private static String valeurBase(ComboBox<Option> choix) {
        return choix.getValue() == null ? null : choix.getValue().valeurBase();
    }
    private static void selectionner(ComboBox<Option> choix, String valeurBase) {
        choix.setValue(choix.getItems().stream()
                .filter(option -> Objects.equals(option.valeurBase(), valeurBase))
                .findFirst().orElse(null));
    }
    private void charger() { executerEnArrierePlan(service::listerTous, this::afficher); }
    private void afficher(List<Ouvrier> lignes) { tous = lignes; filtrer(); }
    private static void appliquer(Ouvrier source, Ouvrier cible) {
        cible.setCodeOuvrier(source.getCodeOuvrier()); cible.setNom(source.getNom()); cible.setPrenom(source.getPrenom());
        cible.setCin(source.getCin()); cible.setPoste(source.getPoste()); cible.setTypeContrat(source.getTypeContrat());
        cible.setCategorieOuvrier(source.getCategorieOuvrier()); cible.setTelephone(source.getTelephone());
        cible.setDateEmbauche(source.getDateEmbauche());
    }
    private void filtrer() {
        String q = recherche.getText().toLowerCase();
        table.getItems().setAll(tous.stream().filter(o ->
                (o.getCodeOuvrier() + " " + o.getNom() + " " + o.getPrenom() + " " + o.getCin()).toLowerCase().contains(q)).toList());
    }
}
