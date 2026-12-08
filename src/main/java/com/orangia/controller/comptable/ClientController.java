
package com.orangia.controller.comptable;

import com.orangia.model.Client;
import com.orangia.model.Utilisateur;
import com.orangia.service.ClientService;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.List;
import java.util.Optional;

public class ClientController {

    private final ClientService clientService = new ClientService();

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
            List<Client> liste = clientService.getAllClients(getIdUtilisateur());

            clients.setAll(liste);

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

            clientService.addClient(getIdUtilisateur(), client);

            afficherInformation("Client ajouté avec succès.");
            viderChamps();
            chargerClients();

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

            clientService.updateClient(
                    getIdUtilisateur(),
                    selection.getIdClient(),
                    modifications);

            afficherInformation("Client modifié avec succès.");
            chargerClients();

        } catch (Exception e) {
            afficherErreur("Impossible de modifier le client",
                    e.getMessage());
        }
    }

    @FXML
    public void rechercherClient() {
        try {
            String nom = txtNom.getText().trim();

            List<Client> resultat = clientService.searchClients(getIdUtilisateur(), nom);

            clients.setAll(resultat);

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

            Optional<Client> resultat = clientService.getClientById(
                    getIdUtilisateur(),
                    selection.getIdClient());

            resultat.ifPresent(client -> {
                txtCode.setText(client.getCodeClient());
                txtNom.setText(client.getNomClient());
                txtTelephone.setText(client.getTelephone());
                txtEmail.setText(client.getEmail());
                txtAdresse.setText(client.getAdresse());
                txtVille.setText(client.getVille());
                txtNotes.setText(client.getNotes());
            });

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

            clientService.deactivateClient(
                    getIdUtilisateur(),
                    selection.getIdClient());

            afficherInformation("Client désactivé avec succès.");
            chargerClients();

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
}
