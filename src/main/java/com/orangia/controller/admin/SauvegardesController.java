package com.orangia.controller.admin;

import com.orangia.model.RestaurationSauvegarde;
import com.orangia.model.Sauvegarde;
import com.orangia.model.Utilisateur;
import com.orangia.service.SauvegardeService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.List;
import java.util.Objects;

public class SauvegardesController implements TaskScopedController {
    @FXML private TableView<Sauvegarde> table;
    @FXML private TableView<RestaurationSauvegarde> restaurations;
    @FXML private Label message;
    @FXML private Button backupButton;
    @FXML private Button restoreButton;
    private SauvegardeService service;
    private Utilisateur acteur;
    private DatabaseTaskRunner taskRunner;

    @FXML private void initialize() {
        col(table, "Date", s -> s.dateDebut()); col(table, "Type", Sauvegarde::type);
        col(table, "Fichier", Sauvegarde::nomFichier); col(table, "Taille", s -> s.tailleOctets() == null ? "" : s.tailleOctets() + " octets");
        col(table, "État", Sauvegarde::etat); col(table, "Erreur", s -> Objects.toString(s.messageErreur(), ""));
        col(restaurations, "Début", RestaurationSauvegarde::debut); col(restaurations, "Sauvegarde", RestaurationSauvegarde::idSauvegarde);
        col(restaurations, "État", RestaurationSauvegarde::etat); col(restaurations, "Erreur", r -> Objects.toString(r.messageErreur(), ""));
        table.getSelectionModel().selectedItemProperty().addListener((o, a, s) -> restoreButton.setDisable(s == null || !Sauvegarde.Etat.REUSSIE.name().equals(s.etat())));
        restoreButton.setDisable(true);
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }
    public void init(SauvegardeService service, Utilisateur acteur) { this.service = service; this.acteur = acteur; charger(); }

    @FXML private void creerManuelle() {
        if (service == null || acteur == null) { erreur("Le service de sauvegarde n'est pas configuré."); return; }
        desactiver(true); message.setText("Sauvegarde en cours…");
        taskRunner.submit(() -> service.sauvegardeManuelle(acteur), sauvegarde -> {
            desactiver(false); message.setText("Sauvegarde terminée : " + sauvegarde.nomFichier()); charger();
        }, e -> { desactiver(false); message.setText("Échec : " + texte(e)); charger(); });
    }

    @FXML private void restaurer() {
        Sauvegarde selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || !Sauvegarde.Etat.REUSSIE.name().equals(selected.etat())) { erreur("Sélectionnez une sauvegarde réussie."); return; }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Confirmer la restauration");
        confirmation.setHeaderText("La restauration remplacera les données de la base configurée.");
        confirmation.setContentText("Sauvegarde : " + selected.nomFichier() + "\nCette action ne peut pas être annulée. Continuer ?");
        if (confirmation.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL) != javafx.scene.control.ButtonType.OK) return;
        Long id = selected.id();
        desactiver(true); message.setText("Validation et restauration en cours…");
        taskRunner.submit(() -> service.restaurer(id, acteur, true), resultat -> {
            desactiver(false); message.setText("Restauration terminée."); charger();
        }, e -> { desactiver(false); message.setText("Restauration échouée : " + texte(e)); charger(); });
    }

    private void charger() {
        if (service == null || acteur == null || taskRunner == null) return;
        taskRunner.submit(() -> {
            List<Sauvegarde> sauvegardes = service.historique(acteur);
            try {
                return new Historiques(sauvegardes, service.historiqueRestaurations(acteur), null);
            } catch (RuntimeException e) {
                return new Historiques(sauvegardes, List.of(),
                        "Historique des restaurations indisponible. Vérifiez la disponibilité de la table RESTAURATION_SAUVEGARDE (migration 011).");
            }
        }, result -> {
            table.getItems().setAll(result.sauvegardes());
            restaurations.getItems().setAll(result.restaurations());
            if (result.avertissement() != null) message.setText(result.avertissement());
        }, e -> message.setText("Chargement impossible : " + texte(e)));
    }

    private void desactiver(boolean value) { backupButton.setDisable(value); restoreButton.setDisable(value || table.getSelectionModel().getSelectedItem() == null); }
    private void erreur(String text) { new Alert(Alert.AlertType.ERROR, text).showAndWait(); }
    private static String texte(Throwable e) { return e == null || e.getMessage() == null ? "Erreur inattendue." : e.getMessage(); }
    private static <T> void col(TableView<T> table, String name, java.util.function.Function<T, ?> value) {
        TableColumn<T, String> column = new TableColumn<>(name);
        column.setCellValueFactory(cell -> new SimpleStringProperty(Objects.toString(value.apply(cell.getValue()), "")));
        column.setPrefWidth(150); table.getColumns().add(column);
    }
    private record Historiques(List<Sauvegarde> sauvegardes, List<RestaurationSauvegarde> restaurations,
                               String avertissement) { }
}
