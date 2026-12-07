
package com.orangia.controller.comptable;

import com.orangia.dao.impl.NotificationDAOImpl;
import com.orangia.dao.interfaces.NotificationDAO;
import com.orangia.model.Notification;
import com.orangia.model.Utilisateur;
import com.orangia.service.NotificationService;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class NotificationController {

    private final NotificationDAO notificationDAO = new NotificationDAOImpl();

    private final NotificationService notificationService = new NotificationService(notificationDAO);

    private Utilisateur utilisateurConnecte;

    @FXML
    private TableView<Notification> tableNotifications;

    @FXML
    private TableColumn<Notification, Long> colId;

    @FXML
    private TableColumn<Notification, String> colTitre;

    @FXML
    private TableColumn<Notification, String> colMessage;

    @FXML
    private TableColumn<Notification, String> colType;

    @FXML
    private TableColumn<Notification, String> colDate;

    @FXML
    private TableColumn<Notification, String> colStatut;

    @FXML
    private Label lblNombreNotifications;

    @FXML
    private Label lblNombreNonLues;

    private final ObservableList<Notification> notifications = FXCollections.observableArrayList();

    @FXML
    public void initialize() {

        configurerColonnes();

        if (tableNotifications != null) {
            tableNotifications.setItems(notifications);
        }
    }

    /**
     * Injection de l'utilisateur connecté.
     */
    public void setUtilisateurConnecte(Utilisateur utilisateur) {

        this.utilisateurConnecte = utilisateur;

        chargerNotifications();
    }

    /**
     * Configuration des colonnes du tableau.
     */
    private void configurerColonnes() {

        if (colId != null) {
            colId.setCellValueFactory(data -> new javafx.beans.property.SimpleObjectProperty<>(
                    data.getValue().getIdNotification()));
        }

        if (colTitre != null) {
            colTitre.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                    valeur(data.getValue().getTitre())));
        }

        if (colMessage != null) {
            colMessage.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                    valeur(data.getValue().getMessage())));
        }

        if (colType != null) {
            colType.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                    valeur(data.getValue().getTypeNotification())));
        }

        if (colDate != null) {
            colDate.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                    formaterDate(data.getValue().getDateCreation())));
        }

        if (colStatut != null) {
            colStatut.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                    data.getValue().isLu()
                            ? "Lue"
                            : "Non lue"));
        }
    }

    /**
     * Charger toutes les notifications de l'utilisateur connecté.
     */
    @FXML
    public void chargerNotifications() {

        if (!verifierSession()) {
            return;
        }

        try {
            List<Notification> resultat = notificationService.listerParUtilisateur(
                    utilisateurConnecte.getIdUtilisateur());

            notifications.setAll(resultat);

            actualiserCompteurs();

        } catch (Exception e) {
            afficherErreur(
                    "Erreur lors du chargement des notifications.",
                    e);
        }
    }

    /**
     * Afficher uniquement les notifications non lues.
     */
    @FXML
    public void chargerNotificationsNonLues() {

        if (!verifierSession()) {
            return;
        }

        try {
            List<Notification> resultat = notificationService.listerNonLues(
                    utilisateurConnecte.getIdUtilisateur());

            notifications.setAll(resultat);

            actualiserCompteurs();

        } catch (Exception e) {
            afficherErreur(
                    "Erreur lors du chargement des notifications non lues.",
                    e);
        }
    }

    /**
     * Marquer la notification sélectionnée comme lue.
     */
    @FXML
    public void marquerCommeLue() {

        if (!verifierSession()) {
            return;
        }

        if (tableNotifications == null) {
            return;
        }

        Notification notification = tableNotifications.getSelectionModel().getSelectedItem();

        if (notification == null) {
            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Sélection obligatoire",
                    "Veuillez sélectionner une notification.");
            return;
        }

        if (notification.isLu()) {
            afficherAlerte(
                    Alert.AlertType.INFORMATION,
                    "Information",
                    "Cette notification est déjà lue.");
            return;
        }

        try {
            notificationService.marquerCommeLue(
                    notification.getIdNotification(),
                    utilisateurConnecte.getIdUtilisateur());

            afficherAlerte(
                    Alert.AlertType.INFORMATION,
                    "Succès",
                    "La notification a été marquée comme lue.");

            chargerNotifications();

        } catch (Exception e) {
            afficherErreur(
                    "Impossible de marquer cette notification comme lue.",
                    e);
        }
    }

    /**
     * Actualiser les compteurs.
     */
    private void actualiserCompteurs() {

        if (!verifierSessionSansAlerte()) {
            return;
        }

        try {
            int nombreNonLues = notificationService.compterNonLues(
                    utilisateurConnecte.getIdUtilisateur());

            if (lblNombreNotifications != null) {
                lblNombreNotifications.setText(
                        "Nombre de notifications : " + notifications.size());
            }

            if (lblNombreNonLues != null) {
                lblNombreNonLues.setText(
                        "Notifications non lues : " + nombreNonLues);
            }

        } catch (Exception e) {
            afficherErreur(
                    "Erreur lors du calcul des notifications non lues.",
                    e);
        }
    }

    /**
     * Vérifier la présence d'une session.
     */
    private boolean verifierSession() {

        if (utilisateurConnecte == null
                || utilisateurConnecte.getIdUtilisateur() == null) {

            afficherAlerte(
                    Alert.AlertType.WARNING,
                    "Session",
                    "Aucun utilisateur connecté.");

            return false;
        }

        return true;
    }

    private boolean verifierSessionSansAlerte() {

        return utilisateurConnecte != null
                && utilisateurConnecte.getIdUtilisateur() != null;
    }

    private String formaterDate(OffsetDateTime date) {

        if (date == null) {
            return "";
        }

        return date.format(
                DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }

    private String valeur(String texte) {
        return texte == null ? "" : texte;
    }

    private void afficherErreur(String message, Exception e) {

        afficherAlerte(
                Alert.AlertType.ERROR,
                "Erreur",
                message + "\n" + e.getMessage());
    }

    private void afficherAlerte(
            Alert.AlertType type,
            String titre,
            String message) {

        Alert alert = new Alert(type);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
