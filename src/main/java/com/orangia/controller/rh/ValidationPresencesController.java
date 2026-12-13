package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class ValidationPresencesController extends BaseRH {
    @FXML private TableView<FichePresence> table;
    @FXML private ListView<String> lignes;
    @FXML private TextField commentaire;
    private FichePresenceService fiches;
    private PresenceService presences;

    @FXML private void initialize() {
        col(table, "Fiche", FichePresence::getIdFiche);
        col(table, "Ferme", FichePresence::getIdFerme);
        col(table, "Date", FichePresence::getDateFiche);
        col(table, "Statut", FichePresence::getStatut);
        col(table, "Observation", FichePresence::getObservation);
        table.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> {
            lignes.getItems().clear();
            if (f != null) chargerLignes(f.getIdFiche());
        });
    }
    public void init(FichePresenceService f, PresenceService p, Utilisateur u) {
        fiches = f; presences = p; acteur = u; charger();
    }
    @FXML private void valider() {
        Long id;
        try { id = transmise().getIdFiche(); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Présences", e.getMessage()); return; }
        executerEnArrierePlan(() -> { fiches.validerFiche(id, acteur); return fiches.listerToutes(acteur); },
                fiches -> table.getItems().setAll(fiches));
    }
    @FXML private void retourner() {
        Long id; String note;
        try {
            if (texte(commentaire).isEmpty()) throw new IllegalStateException("Le commentaire RH est obligatoire.");
            id = transmise().getIdFiche(); note = texte(commentaire);
        } catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Présences", e.getMessage()); return; }
        executerEnArrierePlan(() -> { fiches.rejeterFiche(id, note, acteur); return fiches.listerToutes(acteur); },
                fiches -> table.getItems().setAll(fiches));
    }
    private FichePresence transmise() {
        FichePresence f = selection(table);
        if (!"TRANSMISE".equalsIgnoreCase(f.getStatut())) throw new IllegalStateException("Seule une fiche TRANSMISE peut être traitée.");
        return f;
    }
    private void charger() {
        executerEnArrierePlan(() -> fiches.listerToutes(acteur), resultat -> table.getItems().setAll(resultat));
    }
    private void chargerLignes(Long idFiche) {
        executerEnArrierePlan(() -> presences.listerParFiche(idFiche), resultat ->
                lignes.getItems().setAll(resultat.stream().map(p -> "Présence " + p.getIdPresence()
                        + " | Ouvrier " + p.getIdOuvrier() + " : " + p.getStatutPresence()).toList()));
    }
}
