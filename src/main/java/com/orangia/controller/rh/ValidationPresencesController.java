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
            if (f != null) executer(() -> lignes.getItems().setAll(presences.listerParFiche(f.getIdFiche()).stream()
                    .map(p -> "Présence " + p.getIdPresence() + " | Ouvrier " + p.getIdOuvrier() + " : " + p.getStatutPresence()).toList()));
        });
    }
    public void init(FichePresenceService f, PresenceService p, Utilisateur u) {
        fiches = f; presences = p; acteur = u; executer(this::charger);
    }
    @FXML private void valider() {
        executer(() -> { fiches.validerFiche(transmise().getIdFiche(), acteur.getIdUtilisateur()); charger(); });
    }
    @FXML private void retourner() {
        executer(() -> {
            if (texte(commentaire).isEmpty()) throw new IllegalStateException("Le commentaire RH est obligatoire.");
            fiches.rejeterFiche(transmise().getIdFiche(), texte(commentaire)); charger();
        });
    }
    private FichePresence transmise() {
        FichePresence f = selection(table);
        if (!"TRANSMISE".equalsIgnoreCase(f.getStatut())) throw new IllegalStateException("Seule une fiche TRANSMISE peut être traitée.");
        return f;
    }
    private void charger() { table.getItems().setAll(fiches.listerToutes()); }
}
