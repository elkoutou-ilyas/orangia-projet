package com.orangia.controller.auth;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuthService;
import com.orangia.service.UtilisateurService;
import com.orangia.validation.LoginValidator;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Contrôleur de l'authentification renforcée de l'Administrateur.
 *
 * <p>L'accès exige trois éléments : identifiant, mot de passe et code
 * alphanumérique. La vérification du code est réalisée par {@link AuthService}
 * sur un hash ; le code n'est jamais stocké ni journalisé en clair.</p>
 *
 * <p>La vue gère également la création unique du premier compte Administrateur,
 * conformément aux règles de sécurité du projet.</p>
 *
 * <p>Vue associée : {@code view/common/admin-login.fxml}.</p>
 */
public class AdminLoginController {

    @FXML
    private Label espaceLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private TextField identifiantField;

    @FXML
    private PasswordField motDePasseField;

    @FXML
    private PasswordField codeAdminField;

    @FXML
    private Node codeAdminContainer;

    @FXML
    private Button connexionButton;

    @FXML
    private Button retourButton;

    // ---- Inscription Administrateur (premier compte unique) ----

    @FXML
    private VBox loginBox;

    @FXML
    private VBox inscriptionBox;

    @FXML
    private Button ouvrirInscriptionButton;

    @FXML
    private TextField identifiantInscriptionField;

    @FXML
    private TextField nomInscriptionField;

    @FXML
    private TextField prenomInscriptionField;

    @FXML
    private TextField emailInscriptionField;

    @FXML
    private PasswordField motDePasseInscriptionField;

    @FXML
    private PasswordField confirmationMotDePasseField;

    @FXML
    private PasswordField codeAdminInscriptionField;

    @FXML
    private PasswordField confirmationCodeAdminField;

    @FXML
    private Label inscriptionMessageLabel;

    @FXML
    private Button annulerInscriptionButton;

    @FXML
    private Button creerCompteButton;

    private AuthService authService;
    private UtilisateurService utilisateurService;
    private Consumer<UserSession> onLoginSuccess;
    private Runnable onRetour;

    public AdminLoginController() {
    }

    public AdminLoginController(AuthService authService, UtilisateurService utilisateurService) {
        setAuthService(authService);
        setUtilisateurService(utilisateurService);
    }

    @FXML
    public void initialize() {
        if (identifiantField != null) {
            identifiantField.setOnAction(event -> seConnecter());
        }
        if (motDePasseField != null) {
            motDePasseField.setOnAction(event -> seConnecter());
        }
        if (codeAdminField != null) {
            codeAdminField.setOnAction(event -> seConnecter());
        }
        if (codeAdminContainer != null) {
            codeAdminContainer.setVisible(true);
            codeAdminContainer.setManaged(true);
        }
        if (espaceLabel != null) {
            espaceLabel.setText("Connexion Administrateur");
        }
        if (ouvrirInscriptionButton != null) {
            ouvrirInscriptionButton.setVisible(true);
            ouvrirInscriptionButton.setManaged(true);
        }
        afficherMessage(null, false);
        afficherMessageInscription(null, false);
        afficherFormulaireConnexion();
    }

    public void setAuthService(AuthService authService) {
        this.authService = Objects.requireNonNull(authService, "AuthService obligatoire.");
    }

    public void setUtilisateurService(UtilisateurService utilisateurService) {
        this.utilisateurService = Objects.requireNonNull(
                utilisateurService, "UtilisateurService obligatoire.");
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
     * Lance l'authentification Administrateur.
     */
    public void seConnecter() {
        afficherMessage(null, false);

        if (authService == null) {
            afficherMessage("Configuration incomplète : service d'authentification indisponible.", true);
            return;
        }

        String identifiant = textOf(identifiantField);
        String motDePasseSaisi = motDePasseField == null ? "" : motDePasseField.getText();
        String codeSaisi = codeAdminField == null ? "" : codeAdminField.getText();
        if (identifiant.isBlank() || motDePasseSaisi.isEmpty() || codeSaisi.isEmpty()) {
            afficherMessage(LoginValidator.MSG_CHAMPS_OBLIGATOIRES, true);
            return;
        }

        char[] motDePasse = motDePasseSaisi.toCharArray();
        char[] codeAdmin = codeSaisi.toCharArray();
        if (motDePasseField != null) {
            motDePasseField.clear();
        }
        if (codeAdminField != null) {
            codeAdminField.clear();
        }

        if (connexionButton != null) {
            connexionButton.setDisable(true);
        }

        Task<UserSession> tache = new Task<>() {
            @Override
            protected UserSession call() {
                try {
                    return authService.loginAdmin(identifiant.trim(), motDePasse, codeAdmin);
                } finally {
                    Arrays.fill(motDePasse, '\0');
                    Arrays.fill(codeAdmin, '\0');
                }
            }
        };

        tache.setOnSucceeded(event -> {
            if (connexionButton != null) {
                connexionButton.setDisable(false);
            }
            UserSession session = tache.getValue();
            afficherMessage("Connexion réussie. Bienvenue " + nomAffiche(session) + ".", false);
            if (onLoginSuccess != null) {
                onLoginSuccess.accept(session);
            }
        });

        tache.setOnFailed(event -> {
            if (connexionButton != null) {
                connexionButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
            if (motDePasseField != null) {
                motDePasseField.clear();
            }
            if (codeAdminField != null) {
                codeAdminField.clear();
            }
        });

        Thread thread = new Thread(tache, "orangia-login-admin");
        thread.setDaemon(true);
        thread.start();
    }

    // ------------------------------------------------------------------
    // Création du premier compte Administrateur
    // ------------------------------------------------------------------

    @FXML
    private void handleOuvrirInscription() {
        afficherFormulaireInscription();
    }

    @FXML
    private void handleAnnulerInscription() {
        reinitialiserInscription();
        afficherFormulaireConnexion();
    }

    @FXML
    private void handleCreerCompte() {
        creerCompteAdministrateur();
    }

    private void afficherFormulaireInscription() {
        if (inscriptionBox == null) {
            return;
        }
        if (loginBox != null) {
            loginBox.setVisible(false);
            loginBox.setManaged(false);
        }
        inscriptionBox.setVisible(true);
        inscriptionBox.setManaged(true);

        afficherMessage(null, false);
        afficherMessageInscription(null, false);

        if (connexionButton != null) {
            connexionButton.setDefaultButton(false);
        }
        if (creerCompteButton != null) {
            creerCompteButton.setDefaultButton(true);
        }
        if (identifiantInscriptionField != null) {
            Platform.runLater(identifiantInscriptionField::requestFocus);
        }
    }

    private void afficherFormulaireConnexion() {
        if (inscriptionBox != null) {
            inscriptionBox.setVisible(false);
            inscriptionBox.setManaged(false);
        }
        if (loginBox != null) {
            loginBox.setVisible(true);
            loginBox.setManaged(true);
        }
        if (connexionButton != null) {
            connexionButton.setDefaultButton(true);
        }
        if (creerCompteButton != null) {
            creerCompteButton.setDefaultButton(false);
        }
        afficherMessageInscription(null, false);
    }

    private void reinitialiserInscription() {
        if (identifiantInscriptionField != null) {
            identifiantInscriptionField.clear();
        }
        if (nomInscriptionField != null) {
            nomInscriptionField.clear();
        }
        if (prenomInscriptionField != null) {
            prenomInscriptionField.clear();
        }
        if (emailInscriptionField != null) {
            emailInscriptionField.clear();
        }
        if (motDePasseInscriptionField != null) {
            motDePasseInscriptionField.clear();
        }
        if (confirmationMotDePasseField != null) {
            confirmationMotDePasseField.clear();
        }
        if (codeAdminInscriptionField != null) {
            codeAdminInscriptionField.clear();
        }
        if (confirmationCodeAdminField != null) {
            confirmationCodeAdminField.clear();
        }
        afficherMessageInscription(null, false);
    }

    private void creerCompteAdministrateur() {
        afficherMessageInscription(null, false);

        if (utilisateurService == null) {
            afficherMessageInscription(
                    "Configuration incomplète : service de gestion des comptes indisponible.", true);
            return;
        }

        String identifiant = textOf(identifiantInscriptionField);
        String nom = textOf(nomInscriptionField);
        String prenom = textOf(prenomInscriptionField);
        String email = textOf(emailInscriptionField);

        char[] motDePasse = secretOf(motDePasseInscriptionField);
        char[] confirmationMotDePasse = secretOf(confirmationMotDePasseField);
        char[] codeAdmin = secretOf(codeAdminInscriptionField);
        char[] confirmationCodeAdmin = secretOf(confirmationCodeAdminField);

        if (identifiant.isBlank() || nom.isBlank() || prenom.isBlank()
                || motDePasse.length == 0 || codeAdmin.length == 0
                || confirmationMotDePasse.length == 0 || confirmationCodeAdmin.length == 0) {
            afficherMessageInscription(LoginValidator.MSG_CHAMPS_OBLIGATOIRES, true);
            effacerSecrets(motDePasse, confirmationMotDePasse, codeAdmin, confirmationCodeAdmin);
            return;
        }
        if (!Arrays.equals(motDePasse, confirmationMotDePasse)) {
            afficherMessageInscription("Les deux mots de passe ne correspondent pas.", true);
            effacerSecrets(motDePasse, confirmationMotDePasse, codeAdmin, confirmationCodeAdmin);
            return;
        }
        if (!Arrays.equals(codeAdmin, confirmationCodeAdmin)) {
            afficherMessageInscription("Les deux codes d'accès ne correspondent pas.", true);
            effacerSecrets(motDePasse, confirmationMotDePasse, codeAdmin, confirmationCodeAdmin);
            return;
        }

        final String identifiantFinal = identifiant;
        if (creerCompteButton != null) {
            creerCompteButton.setDisable(true);
        }

        Task<UtilisateurService.ProfilUtilisateur> tache = new Task<>() {
            @Override
            protected UtilisateurService.ProfilUtilisateur call() {
                try {
                    return utilisateurService.creerPremierAdministrateur(
                            identifiantFinal,
                            motDePasse,
                            confirmationMotDePasse,
                            codeAdmin,
                            confirmationCodeAdmin,
                            nom,
                            prenom,
                            email);
                } finally {
                    effacerSecrets(motDePasse, confirmationMotDePasse, codeAdmin, confirmationCodeAdmin);
                }
            }
        };

        tache.setOnSucceeded(event -> {
            if (creerCompteButton != null) {
                creerCompteButton.setDisable(false);
            }
            reinitialiserInscription();
            afficherFormulaireConnexion();
            if (identifiantField != null) {
                identifiantField.setText(identifiantFinal);
                Platform.runLater(identifiantField::requestFocus);
            }
            afficherMessage(
                    "Compte Administrateur créé avec succès. Connectez-vous avec vos identifiants.",
                    false);
        });

        tache.setOnFailed(event -> {
            if (creerCompteButton != null) {
                creerCompteButton.setDisable(false);
            }
            afficherMessageInscription(messageErreurInscription(tache.getException()), true);
            effacerChampsSecretsInscription();
        });

        Thread thread = new Thread(tache, "orangia-inscription-admin");
        thread.setDaemon(true);
        thread.start();
    }

    private void effacerChampsSecretsInscription() {
        if (motDePasseInscriptionField != null) {
            motDePasseInscriptionField.clear();
        }
        if (confirmationMotDePasseField != null) {
            confirmationMotDePasseField.clear();
        }
        if (codeAdminInscriptionField != null) {
            codeAdminInscriptionField.clear();
        }
        if (confirmationCodeAdminField != null) {
            confirmationCodeAdminField.clear();
        }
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

    private static String messageErreurInscription(Throwable erreur) {
        if (erreur instanceof DatabaseException) {
            return "La création du compte a échoué : aucune donnée n'a été enregistrée. "
                    + "Veuillez réessayer.";
        }
        return messageErreur(erreur);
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

    private static char[] secretOf(PasswordField champ) {
        if (champ == null || champ.getText() == null) {
            return new char[0];
        }
        return champ.getText().toCharArray();
    }

    private static void effacerSecrets(char[]... secrets) {
        for (char[] secret : secrets) {
            if (secret != null) {
                Arrays.fill(secret, '\0');
            }
        }
    }

    private void afficherMessage(String message, boolean erreur) {
        afficherMessage(messageLabel, message, erreur);
    }

    private void afficherMessageInscription(String message, boolean erreur) {
        afficherMessage(inscriptionMessageLabel, message, erreur);
    }

    private static void afficherMessage(Label cible, String message, boolean erreur) {
        if (cible == null) {
            return;
        }
        boolean visible = message != null && !message.isBlank();
        cible.setText(visible ? message : "");
        cible.setVisible(visible);
        cible.setManaged(visible);
        cible.getStyleClass().removeAll("message-error", "message-warning");
        if (erreur) {
            cible.getStyleClass().add("message-error");
        }
    }
}
