package com.orangia.controller.responsable;

import com.orangia.model.DemandeCorrection;
import com.orangia.model.Utilisateur;
import com.orangia.service.CorrectionService;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public class CorrectionResponsableController extends BaseResponsable {
    @FXML private TextField presence;
    @FXML private TextField motif;
    @FXML private TextField description;
    @FXML private Label resultat;

    private CorrectionService service;

    public void init(CorrectionService service, Utilisateur acteur) {
        this.service = service;
        this.acteur = acteur;
    }

    @FXML
    private void soumettre() {
        executer(() -> {
            if (service == null || acteur == null) {
                throw new IllegalStateException("Contexte de correction non initialise.");
            }
            DemandeCorrection demande = new DemandeCorrection();
            demande.setIdPresence(id(presence));
            demande.setDemandePar(acteur.getIdUtilisateur());
            demande.setMotif(motif.getText() == null ? null : motif.getText().trim());
            demande.setDescription(description.getText() == null ? null : description.getText().trim());
            DemandeCorrection creee = service.soumettreDemande(demande, acteur);
            resultat.setText("Demande envoyee. Statut : " + creee.getStatut());
            presence.clear();
            motif.clear();
            description.clear();
        });
    }
}
