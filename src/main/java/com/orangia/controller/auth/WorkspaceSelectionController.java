package com.orangia.controller.auth;

import com.orangia.model.Role;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Écran de sélection de l'espace de travail ORANGIA.
 *
 * <p>Le contrôleur ne contient aucune règle métier : il transmet uniquement le
 * rôle sélectionné au contrôleur de connexion au moyen d'un callback
 * ({@link #setOnEspaceSelectionne(Consumer)}).</p>
 *
 * <p>Vue associée : {@code view/common/workspace-selection.fxml}.</p>
 */
public class WorkspaceSelectionController {

    @FXML
    private ToggleGroup espaceGroup;

    @FXML
    private RadioButton administrateurRadio;

    @FXML
    private RadioButton responsableRadio;

    @FXML
    private RadioButton rhRadio;

    @FXML
    private RadioButton comptableRadio;

    @FXML
    private Label messageLabel;

    @FXML
    private VBox cardShell;

    private Consumer<Role> onEspaceSelectionne;
    private Role espaceSelectionne;

    public WorkspaceSelectionController() {
    }

    public WorkspaceSelectionController(Consumer<Role> onEspaceSelectionne) {
        this.onEspaceSelectionne = onEspaceSelectionne;
    }

    @FXML
    public void initialize() {
        if (cardShell != null) {
            Rectangle clip = new Rectangle();
            clip.setArcWidth(48);
            clip.setArcHeight(48);
            clip.widthProperty().bind(cardShell.widthProperty());
            clip.heightProperty().bind(cardShell.heightProperty());
            cardShell.setClip(clip);
        }

        ToggleGroup group = espaceGroup;
        if (group == null && administrateurRadio != null) {
            group = administrateurRadio.getToggleGroup();
        }
        if (group == null) {
            group = new ToggleGroup();
        }
        this.espaceGroup = group;

        associerEspace(administrateurRadio, Role.ADMINISTRATEUR, group);
        associerEspace(responsableRadio, Role.RESPONSABLE, group);
        associerEspace(rhRadio, Role.RH, group);
        associerEspace(comptableRadio, Role.COMPTABLE, group);

        group.selectedToggleProperty().addListener((observable, ancien, nouveau) -> {
            espaceSelectionne = nouveau == null ? null : (Role) nouveau.getUserData();
            afficherMessage(null);
        });
    }

    private static void associerEspace(RadioButton bouton, Role role, ToggleGroup group) {
        if (bouton == null) {
            return;
        }
        bouton.setToggleGroup(group);
        bouton.setUserData(role);
    }

    public void setOnEspaceSelectionne(Consumer<Role> onEspaceSelectionne) {
        this.onEspaceSelectionne = onEspaceSelectionne;
    }

    public Role getEspaceSelectionne() {
        return espaceSelectionne;
    }

    /**
     * Sélectionne programmatiquement un espace de travail.
     */
    public void selectionner(Role role) {
        if (role == null) {
            return;
        }
        RadioButton bouton = boutonPour(role);
        if (bouton != null) {
            bouton.setSelected(true);
        }
        espaceSelectionne = role;
        afficherMessage(null);
    }

    @FXML
    private void handleContinuer() {
        Role role = espaceSelectionne;
        if (role == null) {
            afficherMessage("Veuillez sélectionner un espace de travail.");
            return;
        }
        if (onEspaceSelectionne != null) {
            onEspaceSelectionne.accept(role);
        } else {
            afficherMessage("Espace sélectionné : " + libelleEspace(role) + ".");
        }
    }

    @FXML
    private void choisirAdministrateur() {
        selectionner(Role.ADMINISTRATEUR);
    }

    @FXML
    private void choisirResponsable() {
        selectionner(Role.RESPONSABLE);
    }

    @FXML
    private void choisirRH() {
        selectionner(Role.RH);
    }

    @FXML
    private void choisirComptable() {
        selectionner(Role.COMPTABLE);
    }

    @FXML
    private void handleQuitter() {
        Platform.exit();
    }

    private RadioButton boutonPour(Role role) {
        return switch (role) {
            case ADMINISTRATEUR -> administrateurRadio;
            case RESPONSABLE -> responsableRadio;
            case RH -> rhRadio;
            case COMPTABLE -> comptableRadio;
        };
    }

    /**
     * Libellé français d'un rôle, partagé par les écrans d'administration.
     */
    public static String libelleEspace(Role role) {
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        return switch (role) {
            case ADMINISTRATEUR -> "Administrateur";
            case RESPONSABLE -> "Responsable de Ferme";
            case RH -> "Agent RH";
            case COMPTABLE -> "Comptable";
        };
    }

    private void afficherMessage(String message) {
        if (messageLabel == null) {
            return;
        }
        boolean visible = message != null && !message.isBlank();
        messageLabel.setText(visible ? message : "");
        messageLabel.setVisible(visible);
        messageLabel.setManaged(visible);
    }
}
