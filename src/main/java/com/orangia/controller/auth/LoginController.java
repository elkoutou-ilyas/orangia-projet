package com.orangia.controller.auth;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Role;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuthService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import com.orangia.validation.LoginValidator;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Contrôleur de connexion des espaces Responsable, RH et Comptable.
 *
 * <p>L'espace Administrateur utilise une authentification renforcée et dispose
 * de son propre contrôleur ({@link AdminLoginController}).</p>
 *
 * <p>Vue associée : {@code view/common/login.fxml}.</p>
 */
public class LoginController implements TaskScopedController {

    @FXML
    private Label espaceLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private TextField identifiantField;

    @FXML
    private PasswordField motDePasseField;

    @FXML
    private Button connexionButton;

    @FXML
    private Button retourButton;

    private AuthService authService;
    private DatabaseTaskRunner taskRunner;
    private Role espaceSelectionne;
    private Consumer<UserSession> onLoginSuccess;
    private Runnable onRetour;

    public LoginController(AuthService authService) {
        setAuthService(authService);
    }

    @Override
    public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) {
        this.taskRunner = Objects.requireNonNull(taskRunner, "DatabaseTaskRunner obligatoire.");
    }

    @FXML
    public void initialize() {
        if (identifiantField != null) {
            identifiantField.setOnAction(event -> seConnecter());
        }
        if (motDePasseField != null) {
            motDePasseField.setOnAction(event -> seConnecter());
        }
        appliquerEspace();
        afficherMessage(null, false);
    }

    public void setAuthService(AuthService authService) {
        this.authService = Objects.requireNonNull(authService, "AuthService obligatoire.");
    }

    /**
     * Configure l'espace de connexion. À appeler avant l'affichage de la vue.
     */
    public void setEspace(Role espace) {
        Objects.requireNonNull(espace, "L'espace de connexion est obligatoire.");
        if (espace == Role.ADMINISTRATEUR) {
            throw new IllegalArgumentException(
                    "L'espace Administrateur utilise AdminLoginController.");
        }
        this.espaceSelectionne = espace;
        appliquerEspace();
    }

    public Role getEspaceSelectionne() {
        return espaceSelectionne;
    }

    public void setOnLoginSuccess(Consumer<UserSession> onLoginSuccess) {
        this.onLoginSuccess = onLoginSuccess;
    }

    public void setOnRetour(Runnable onRetour) {
        this.onRetour = onRetour;
    }

    @FXML
    private void handleConnexion() {
        seConnecter();
    }

    @FXML
    private void handleRetour() {
        if (onRetour != null) {
            onRetour.run();
        }
    }

    /**
     * Lance l'authentification. Méthode publique pour faciliter les tests et
     * l'appel depuis un écran parent.
     */
    public void seConnecter() {
        afficherMessage(null, false);

        if (authService == null) {
            afficherMessage("Configuration incomplète : service d'authentification indisponible.", true);
            return;
        }
        if (espaceSelectionne == null) {
            afficherMessage("Aucun espace de travail n'a été sélectionné.", true);
            return;
        }

        String identifiant = textOf(identifiantField);
        String motDePasseSaisi = motDePasseField == null ? "" : motDePasseField.getText();
        if (identifiant.isBlank() || motDePasseSaisi.isEmpty()) {
            afficherMessage(LoginValidator.MSG_CHAMPS_OBLIGATOIRES, true);
            return;
        }

        char[] motDePasse = motDePasseSaisi.toCharArray();
        if (motDePasseField != null) {
            motDePasseField.clear();
        }

        final Role espaceFinal = espaceSelectionne;
        if (connexionButton != null) {
            connexionButton.setDisable(true);
        }

        if (taskRunner == null) {
            AuthTaskSubmission.clear(motDePasse);
            if (connexionButton != null) connexionButton.setDisable(false);
            afficherMessage("Configuration incomplète : exécuteur de base de données indisponible.", true);
            return;
        }
        try {
            var submitted = AuthTaskSubmission.submit(taskRunner,
                    () -> authService.login(identifiant.trim(), motDePasse, espaceFinal), session -> {
            if (connexionButton != null) {
                connexionButton.setDisable(false);
            }
            afficherMessage("Connexion réussie. Bienvenue " + nomAffiche(session) + ".", false);
            if (onLoginSuccess != null) {
                onLoginSuccess.accept(session);
            }
            }, erreur -> {
            if (connexionButton != null) {
                connexionButton.setDisable(false);
            }
            afficherMessage(messageErreur(erreur), true);
            if (motDePasseField != null) {
                motDePasseField.clear();
            }
            }, motDePasse);
            if (submitted == null) {
                if (connexionButton != null) connexionButton.setDisable(false);
            }
        } catch (RuntimeException e) {
            if (connexionButton != null) connexionButton.setDisable(false);
            afficherMessage("La tentative de connexion n'a pas pu démarrer. Réessayez.", true);
        }
    }

    private void appliquerEspace() {
        if (espaceLabel == null) {
            return;
        }
        espaceLabel.setText(espaceSelectionne == null
                ? "Connexion"
                : "Espace " + WorkspaceSelectionController.libelleEspace(espaceSelectionne));
    }

    private static String nomAffiche(UserSession session) {
        if (session == null) {
            return "";
        }
        String prenom = session.prenom() == null ? "" : session.prenom().trim();
        String nom = session.nom() == null ? "" : session.nom().trim();
        String complet = (prenom + " " + nom).trim();
        return complet.isEmpty() ? session.identifiant() : complet;
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue.";
        }
        if (erreur instanceof AuthenticationException || erreur instanceof BusinessException) {
            return erreur.getMessage();
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && cause.getMessage() == null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue."
                : message;
    }

    private static String textOf(TextField champ) {
        if (champ == null || champ.getText() == null) {
            return "";
        }
        return champ.getText().trim();
    }

    private void afficherMessage(String message, boolean erreur) {
        if (messageLabel == null) {
            return;
        }
        boolean visible = message != null && !message.isBlank();
        messageLabel.setText(visible ? message : "");
        messageLabel.setVisible(visible);
        messageLabel.setManaged(visible);
        messageLabel.getStyleClass().removeAll("message-error", "message-warning");
        if (erreur) {
            messageLabel.getStyleClass().add("message-error");
        }
    }
}
