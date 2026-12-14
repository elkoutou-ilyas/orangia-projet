
package com.orangia.controller.comptable;

import com.orangia.model.Client;
import com.orangia.model.Utilisateur;
import com.orangia.service.ClientService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.List;
import java.util.Optional;

public class ClientController implements TaskScopedController {

    private final ClientService clientService;
    private DatabaseTaskRunner taskRunner;

    public ClientController(ClientService clientService) {
        this.clientService = java.util.Objects.requireNonNull(clientService, "clientService obligatoire");
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    private Utilisateur utilisateurConnecte;

    @FXML
    private TableView<Client> tableClients;

    @FXML
    private TableColumn<Client, String> colCode;

    @FXML
    private TableColumn<Client, String> colNom;

    @FXML
    private TableColumn<Client, String> colTelephone;

    @FXML
    private TableColumn<Client, String> colEmail;

    @FXML
    private TableColumn<Client, String> colVille;

    @FXML
    private TextField txtCode;

    @FXML
    private TextField txtNom;

    @FXML
    private TextField txtTelephone;

    @FXML
    private TextField txtEmail;

    @FXML
    private TextField txtAdresse;

    @FXML
    private TextField txtVille;

    @FXML
    private TextField txtNotes;

    @FXML
    private TextField txtRecherche;

    private final ObservableList<Client> clients = FXCollections.observableArrayList();

    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
    }

    @FXML
    public void initialize() {
        if (tableClients != null) {
            tableClients.setItems(clients);
        }
    }

    private Long getIdUtilisateur() {
        if (utilisateurConnecte == null
                || utilisateurConnecte.getIdUtilisateur() == null) {
            throw new IllegalStateException(
                    "Aucun utilisateur connecté.");
        }

        return utilisateurConnecte.getIdUtilisateur();
    }

    @FXML
    public void chargerClients() {
        try {
            Long utilisateurId = getIdUtilisateur();
            taskRunner.submit(() -> clientService.getAllClients(utilisateurId), clients::setAll,
                    e -> afficherErreur("Erreur lors du chargement des clients", message(e)));
        } catch (Exception e) {
            afficherErreur("Erreur lors du chargement des clients",
                    e.getMessage());
        }
    }

    @FXML
    public void ajouterClient() {
        try {
            Client client = new Client();

            client.setCodeClient(txtCode.getText().trim());
            client.setNomClient(txtNom.getText().trim());
            client.setTelephone(txtTelephone.getText().trim());
            client.setEmail(txtEmail.getText().trim());
            client.setAdresse(txtAdresse.getText().trim());
            client.setVille(txtVille.getText().trim());
            client.setNotes(txtNotes.getText().trim());

            Long utilisateurId = getIdUtilisateur();
            taskRunner.submit(() -> {
                clientService.addClient(utilisateurId, client);
                return clientService.getAllClients(utilisateurId);
            }, lignes -> {
                clients.setAll(lignes);
                afficherInformation("Client ajouté avec succès.");
                viderChamps();
            }, e -> afficherErreur("Impossible d'ajouter le client", message(e)));

        } catch (Exception e) {
            afficherErreur("Impossible d'ajouter le client",
                    e.getMessage());
        }
    }

    @FXML
    public void modifierClient() {
        try {
            Client selection = tableClients.getSelectionModel()
                    .getSelectedItem();

            if (selection == null) {
                afficherErreur("Sélection obligatoire",
                        "Veuillez sélectionner un client.");
                return;
            }

            Client modifications = new Client();

            modifications.setCodeClient(txtCode.getText().trim());
            modifications.setNomClient(txtNom.getText().trim());
            modifications.setTelephone(txtTelephone.getText().trim());
            modifications.setEmail(txtEmail.getText().trim());
            modifications.setAdresse(txtAdresse.getText().trim());
            modifications.setVille(txtVille.getText().trim());
            modifications.setNotes(txtNotes.getText().trim());

            Long utilisateurId = getIdUtilisateur();
            Long clientId = selection.getIdClient();
            taskRunner.submit(() -> {
                clientService.updateClient(utilisateurId, clientId, modifications);
                return clientService.getAllClients(utilisateurId);
            }, lignes -> {
                clients.setAll(lignes);
                afficherInformation("Client modifié avec succès.");
            }, e -> afficherErreur("Impossible de modifier le client", message(e)));

        } catch (Exception e) {
            afficherErreur("Impossible de modifier le client",
                    e.getMessage());
        }
    }

    @FXML
    public void rechercherClient() {
        try {
            String nom = txtRecherche == null ? "" : txtRecherche.getText().trim();

            Long utilisateurId = getIdUtilisateur();
            taskRunner.submit(() -> clientService.searchClients(utilisateurId, nom), clients::setAll,
                    e -> afficherErreur("Erreur de recherche", message(e)));

        } catch (Exception e) {
            afficherErreur("Erreur de recherche", e.getMessage());
        }
    }

    @FXML
    public void afficherDetailsClient() {
        try {
            Client selection = tableClients.getSelectionModel()
                    .getSelectedItem();

            if (selection == null) {
                return;
            }

            Long utilisateurId = getIdUtilisateur();
            Long clientId = selection.getIdClient();
            taskRunner.submit(() -> clientService.getClientById(utilisateurId, clientId), resultat ->
                resultat.ifPresent(client -> {
                txtCode.setText(client.getCodeClient());
                txtNom.setText(client.getNomClient());
                txtTelephone.setText(client.getTelephone());
                txtEmail.setText(client.getEmail());
                txtAdresse.setText(client.getAdresse());
                txtVille.setText(client.getVille());
                txtNotes.setText(client.getNotes());
                }), e -> afficherErreur("Erreur", message(e)));

        } catch (Exception e) {
            afficherErreur("Erreur", e.getMessage());
        }
    }

    @FXML
    public void desactiverClient() {
        try {
            Client selection = tableClients.getSelectionModel()
                    .getSelectedItem();

            if (selection == null) {
                afficherErreur("Sélection obligatoire",
                        "Veuillez sélectionner un client.");
                return;
            }

            Long utilisateurId = getIdUtilisateur();
            Long clientId = selection.getIdClient();
            taskRunner.submit(() -> {
                clientService.deactivateClient(utilisateurId, clientId);
                return clientService.getAllClients(utilisateurId);
            }, lignes -> {
                clients.setAll(lignes);
                afficherInformation("Client désactivé avec succès.");
            }, e -> afficherErreur("Impossible de désactiver le client", message(e)));

        } catch (Exception e) {
            afficherErreur("Impossible de désactiver le client",
                    e.getMessage());
        }
    }

    private void viderChamps() {
        txtCode.clear();
        txtNom.clear();
        txtTelephone.clear();
        txtEmail.clear();
        txtAdresse.clear();
        txtVille.clear();
        txtNotes.clear();
    }

    private void afficherInformation(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Gestion des clients");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void afficherErreur(String titre, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(
                message == null ? "Une erreur est survenue." : message);
        alert.showAndWait();
    }

    private static String message(Throwable erreur) {
        return erreur == null || erreur.getMessage() == null ? "Erreur inconnue." : erreur.getMessage();
    }
}
