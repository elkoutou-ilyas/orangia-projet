package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class HistoriqueResponsableController extends BaseResponsable {
    @FXML private ListView<String> recoltes, expeditions;
    public void init(RecolteService r, ExpeditionService e, Utilisateur u) {
        acteur = u;
        executerEnArrierePlan(() -> List.of(
            r.listerParFerme(u.getIdFerme(), u).stream()
                .map(x -> x.getDateRecolte() + " | " + x.getReference() + " | " + x.getQuantiteKg() + " | " + x.getStatut()).toList(),
            e.listerParFerme(u.getIdFerme(), u).stream()
                .map(x -> x.getDateExpedition() + " | " + x.getReference() + " | " + x.getQuantiteKg() + " | " + x.getStatut()).toList()),
            result -> {
                recoltes.getItems().setAll(result.get(0));
                expeditions.getItems().setAll(result.get(1));
            });
    }
}
