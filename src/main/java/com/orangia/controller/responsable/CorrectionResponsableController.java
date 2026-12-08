package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class CorrectionResponsableController extends BaseResponsable {
    @FXML private TextField presence, motif, description;
    @FXML private Label resultat;
    private CorrectionService service;
    public void init(CorrectionService s, Utilisateur u) { service = s; acteur = u; }
    @FXML private void soumettre() {
        executer(() -> {
            DemandeCorrection d = new DemandeCorrection();
            d.setIdPresence(id(presence));
            d.setDemandePar(acteur.getIdUtilisateur());
            d.setMotif(motif.getText());
            d.setDescription(description.getText());
            resultat.setText("Statut : " + service.soumettreDemande(d, acteur).getStatut());
        });
    }
}
