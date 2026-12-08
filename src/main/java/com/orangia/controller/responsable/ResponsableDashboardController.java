package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class ResponsableDashboardController extends BaseResponsable {
    @FXML private Label recoltes, expeditions, stock, presences, demandes;
    public void init(RecolteService r, ExpeditionService e, StockService s, FichePresenceService f,
                     DemandeDepenseService d, Utilisateur u) {
        executer(() -> {
            Long ferme = u.getIdFerme();
            LocalDate jour = LocalDate.now();
            recoltes.setText("" + r.listerParFerme(ferme, u).stream().filter(x -> jour.equals(x.getDateRecolte())).count());
            expeditions.setText("" + e.listerParFerme(ferme, u).stream().filter(x -> jour.equals(x.getDateExpedition())).count());
            stock.setText("" + s.consulterStockDisponible(ferme, u));
            presences.setText("" + f.listerParFerme(ferme).stream().filter(x -> "TRANSMISE".equals(x.getStatut())).count());
            demandes.setText("" + d.getDemandesByFerme(u.getIdUtilisateur(), ferme).stream().filter(x -> "EN_ATTENTE".equals(x.getStatut())).count());
        });
    }
}
