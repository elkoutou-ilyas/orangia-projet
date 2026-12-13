package com.orangia.controller.responsable;

import com.orangia.model.*;
import com.orangia.service.ExpeditionService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.util.List;

public class ExpeditionsController extends BaseResponsable {
    @FXML private TableView<Expedition> table;
    @FXML private TableColumn<Expedition, String> colReference, colDate, colQuantite, colStatut;
    @FXML private TextField client, reference, quantite;
    @FXML private DatePicker date;

    private ExpeditionService service;

    @FXML private void initialize() {
        colReference.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReference()));
        colDate.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDateExpedition())));
        colQuantite.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getQuantiteKg())));
        colStatut.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatut()));
    }

    /** À appeler après le chargement du FXML. */
    public void init(ExpeditionService service, Utilisateur acteur) {
        this.service = service;
        this.acteur = acteur;
        charger();
    }

    @FXML private void creer() {
        Expedition expedition;
        try {
            expedition = new Expedition();
            expedition.setIdFerme(acteur.getIdFerme());
            expedition.setIdClient(Long.valueOf(client.getText().trim()));
            expedition.setReference(reference.getText().trim());
            expedition.setDateExpedition(date.getValue());
            expedition.setQuantiteKg(new BigDecimal(quantite.getText().trim()));
        } catch (NumberFormatException e) { erreur("Client et quantité doivent être des nombres."); return; }
        executerEnArrierePlan(() -> {
            service.creer(expedition, acteur);
            return service.listerParFerme(acteur.getIdFerme(), acteur);
        }, this::afficher);
    }

    @FXML private void envoyer() {
        Expedition e = table.getSelectionModel().getSelectedItem();
        if (e == null) { erreur("Sélectionnez une expédition."); return; }
        Long id = e.getIdExpedition();
        executerEnArrierePlan(() -> {
            service.soumettre(id, acteur);
            return service.listerParFerme(acteur.getIdFerme(), acteur);
        }, this::afficher);
    }

    private void charger() {
        executerEnArrierePlan(() -> service.listerParFerme(acteur.getIdFerme(), acteur), this::afficher);
    }

    private void afficher(List<Expedition> lignes) {
        table.setItems(FXCollections.observableArrayList(lignes));
    }

    private void erreur(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }
}
