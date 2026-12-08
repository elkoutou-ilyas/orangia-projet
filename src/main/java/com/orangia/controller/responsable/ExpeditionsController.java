package com.orangia.controller.responsable;

import com.orangia.model.*;
import com.orangia.service.ExpeditionService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;

public class ExpeditionsController {
    @FXML private TableView<Expedition> table;
    @FXML private TableColumn<Expedition, String> colReference, colDate, colQuantite, colStatut;
    @FXML private TextField client, reference, quantite;
    @FXML private DatePicker date;

    private ExpeditionService service;
    private Utilisateur acteur;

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
        executer(() -> { });
    }

    @FXML private void creer() {
        executer(() -> {
            Expedition e = new Expedition();
            e.setIdFerme(acteur.getIdFerme());
            e.setIdClient(Long.valueOf(client.getText().trim()));
            e.setReference(reference.getText().trim());
            e.setDateExpedition(date.getValue());
            e.setQuantiteKg(new BigDecimal(quantite.getText().trim()));
            service.creer(e, acteur);
        });
    }

    @FXML private void envoyer() {
        executer(() -> {
            Expedition e = table.getSelectionModel().getSelectedItem();
            if (e == null) throw new IllegalStateException("Sélectionnez une expédition.");
            service.soumettre(e.getIdExpedition(), acteur);
        });
    }

    private void executer(Runnable action) {
        try {
            action.run();
            table.setItems(FXCollections.observableArrayList(
                    service.listerParFerme(acteur.getIdFerme(), acteur)));
        } catch (NumberFormatException e) {
            erreur("Client et quantité doivent être des nombres.");
        } catch (RuntimeException e) {
            erreur(e.getMessage());
        }
    }

    private void erreur(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }
}
