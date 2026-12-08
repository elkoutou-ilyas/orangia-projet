package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class CorrectionsController extends BaseRH {
    @FXML private TableView<DemandeCorrection> table;
    @FXML private TextField commentaire;
    private CorrectionService service;

    @FXML private void initialize() {
        col(table, "Demande", DemandeCorrection::getIdDemandeCorrection);
        col(table, "Présence", DemandeCorrection::getIdPresence);
        col(table, "Motif", DemandeCorrection::getMotif);
        col(table, "Description", DemandeCorrection::getDescription);
        col(table, "Statut", DemandeCorrection::getStatut);
        col(table, "Commentaire RH", DemandeCorrection::getCommentaireRh);
    }
    public void init(CorrectionService s, Utilisateur u) { service = s; acteur = u; executer(this::charger); }

    @FXML private void accepter() {
        executer(() -> { service.approuverDemande(selection(table).getIdDemandeCorrection(), acteur, texte(commentaire)); charger(); });
    }
    @FXML private void refuser() {
        executer(() -> { service.rejeterDemande(selection(table).getIdDemandeCorrection(), acteur, texte(commentaire)); charger(); });
    }
    private void charger() { table.getItems().setAll(service.listerToutes(acteur)); }
}
