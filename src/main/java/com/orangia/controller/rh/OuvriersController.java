package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class OuvriersController extends BaseRH {
    @FXML private TableView<Ouvrier> table;
    @FXML private TextField code, nom, prenom, cin, poste, contrat, categorie, telephone, recherche;
    @FXML private DatePicker embauche;
    private OuvrierService service;
    private List<Ouvrier> tous = List.of();

    @FXML private void initialize() {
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
            cin.setText(v.getCin()); poste.setText(v.getPoste()); contrat.setText(v.getTypeContrat());
            categorie.setText(v.getCategorieOuvrier()); telephone.setText(v.getTelephone());
            embauche.setValue(v.getDateEmbauche());
        });
    }
    public void init(OuvrierService s, Utilisateur u) { service = s; acteur = u; executer(this::charger); }

    @FXML private void creer() { executer(() -> { service.creerOuvrier(remplir(new Ouvrier())); charger(); }); }
    @FXML private void modifier() {
        executer(() -> {
            Ouvrier o = service.trouverParId(selection(table).getIdOuvrier()).orElseThrow();
            service.modifierOuvrier(remplir(o)); charger();
        });
    }
    @FXML private void desactiver() { statut("INACTIF"); }
    @FXML private void reactiver() { statut("ACTIF"); }

    private void statut(String s) {
        executer(() -> { service.changerStatut(selection(table).getIdOuvrier(), s); charger(); });
    }
    private Ouvrier remplir(Ouvrier o) {
        o.setCodeOuvrier(valeur(code)); o.setNom(valeur(nom)); o.setPrenom(valeur(prenom));
        o.setCin(valeur(cin)); o.setPoste(valeur(poste)); o.setTypeContrat(valeur(contrat));
        o.setCategorieOuvrier(valeur(categorie)); o.setTelephone(valeur(telephone));
        o.setDateEmbauche(embauche.getValue());
        return o;
    }
    private static String valeur(TextField f) { return f.getText() == null || f.getText().isBlank() ? null : texte(f); }
    private void charger() { tous = service.listerTous(); filtrer(); }
    private void filtrer() {
        String q = recherche.getText().toLowerCase();
        table.getItems().setAll(tous.stream().filter(o ->
                (o.getCodeOuvrier() + " " + o.getNom() + " " + o.getPrenom() + " " + o.getCin()).toLowerCase().contains(q)).toList());
    }
}
