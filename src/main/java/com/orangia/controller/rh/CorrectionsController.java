package com.orangia.controller.rh;

import com.orangia.model.DemandeCorrection;
import com.orangia.model.Presence;
import com.orangia.model.Utilisateur;
import com.orangia.service.CorrectionService;
import com.orangia.service.CorrectionService.DetailCorrection;
import javafx.fxml.FXML;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.time.LocalTime;
import java.util.List;

public class CorrectionsController extends BaseRH {
    @FXML private TableView<DetailCorrection> table;
    @FXML private TextField commentaire;
    private CorrectionService service;

    @FXML private void initialize() {
        col(table, "Demande", d -> d.demande().getIdDemandeCorrection());
        col(table, "Ferme", DetailCorrection::idFerme);
        col(table, "Date", d -> d.presence() == null ? null : d.presence().getDatePresence());
        col(table, "Ouvrier", d -> d.presence() == null ? null : d.presence().getIdOuvrier());
        col(table, "Statut initial", d -> d.presence() == null ? null : d.presence().getStatutPresence());
        col(table, "Statut demandé", d -> d.demande().getStatutPresenceDemande());
        col(table, "Arrivée initiale", d -> time(d.presence() == null ? null : d.presence().getHeureArrivee()));
        col(table, "Arrivée demandée", d -> time(d.demande().getHeureArriveeDemandee()));
        col(table, "Départ initial", d -> time(d.presence() == null ? null : d.presence().getHeureDepart()));
        col(table, "Départ demandé", d -> time(d.demande().getHeureDepartDemandee()));
        col(table, "Motif", d -> d.demande().getMotif());
        col(table, "Correction demandée", d -> d.demande().getDescription());
        col(table, "Statut RH", d -> d.demande().getStatut());
        col(table, "Décision RH", d -> d.demande().getCommentaireRh());
    }

    public void init(CorrectionService service, Utilisateur acteur) {
        this.service = service;
        this.acteur = acteur;
        charger();
    }

    @FXML private void accepter() {
        DetailCorrection detail;
        try { detail = selection(table); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Corrections", e.getMessage()); return; }
        if (!"EN_ATTENTE".equalsIgnoreCase(detail.demande().getStatut())) {
            com.orangia.util.AlertUtil.showError("Corrections", "Cette demande a déjà été traitée."); return;
        }
        Long id = detail.demande().getIdDemandeCorrection();
        String note = texte(commentaire);
        executerEnArrierePlan(() -> {
            service.approuverDemande(id, acteur, note);
            return service.listerDetailsRH(acteur);
        }, this::afficher);
    }

    @FXML private void refuser() {
        DetailCorrection detail;
        try { detail = selection(table); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Corrections", e.getMessage()); return; }
        if (!"EN_ATTENTE".equalsIgnoreCase(detail.demande().getStatut())) {
            com.orangia.util.AlertUtil.showError("Corrections", "Cette demande a déjà été traitée."); return;
        }
        Long id = detail.demande().getIdDemandeCorrection();
        String note = texte(commentaire);
        executerEnArrierePlan(() -> {
            service.rejeterDemande(id, acteur, note);
            return service.listerDetailsRH(acteur);
        }, this::afficher);
    }

    private void charger() {
        if (service != null && acteur != null)
            executerEnArrierePlan(() -> service.listerDetailsRH(acteur), this::afficher);
    }
    private void afficher(List<DetailCorrection> lignes) { table.getItems().setAll(lignes); commentaire.clear(); }
    private static String time(LocalTime value) { return value == null ? "" : value.toString(); }
}
