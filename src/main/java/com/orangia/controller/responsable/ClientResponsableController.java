package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class ClientResponsableController extends BaseResponsable {
    @FXML private TextField recherche;
    @FXML private ListView<String> liste;
    private ClientService service;
    public void init(ClientService s, Utilisateur u) { service = s; acteur = u; chercher(); }
    @FXML private void chercher() {
        String q = recherche.getText().trim();
        Long idUtilisateur = acteur.getIdUtilisateur();
        executerEnArrierePlan(() -> q.isEmpty() ? service.getAllClients(idUtilisateur) : service.searchClients(idUtilisateur, q),
            clients -> liste.getItems().setAll(clients.stream().map(c -> c.getIdClient() + " | " + c.getNomClient()
                + " | " + c.getTelephone() + " | " + c.getVille()).toList()));
    }
}
