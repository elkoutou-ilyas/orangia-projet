package com.orangia.controller.auth;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Role;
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
 * Contrôleur de connexion des quatre espaces ORANGIA.
 *
 * <p>L'Administrateur utilise un formulaire renforcé avec code alphanumérique.
 * Les autres rôles utilisent uniquement identifiant et mot de passe.</p>
 *
 * <p>Le formulaire d'inscription Administrateur est présent uniquement dans
 * {@code AdminLoginView.fxml}. Il crée le premier et unique compte
 * Administrateur en base PostgreSQL. Le lien d'inscription reste toujours
 * visible ; la règle « un seul Administrateur » est vérifiée à la soumission
 * et un message explicite est affiché si un compte existe déjà.</p>
 */
public class LoginController {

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

    // ---- Inscription Administrateur (AdminLoginView uniquement) ----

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
    private Role espaceSelectionne;
    private boolean modeAdmin;
    private Consumer<UserSession> onLoginSuccess;
    private Runnable onRetour;

    public LoginController() {
    }

    public LoginController(AuthService authService) {
        setAuthService(authService);
    }

    public LoginController(AuthService authService, UtilisateurService utilisateurService) {
        setAuthService(authService);
        setUtilisateurService(utilisateurService);
    }

    @FXML
    public void initialize() {
        if (codeAdminContainer != null && codeAdminContainer.isVisible()) {
            modeAdmin = true;
        }
        if (identifiantField != null) {
            identifiantField.setOnAction(event -> seConnecter());
        }
        if (motDePasseField != null) {
            motDePasseField.setOnAction(event -> seConnecter());
        }
        if (codeAdminField != null) {
            codeAdminField.setOnAction(event -> seConnecter());
        }
        appliquerEspace();
        afficherMessage(null, false);
        afficherMessageInscription(null, false);
        afficherFormulaireConnexion();
        actualiserLienInscription();
    }

    public void setAuthService(AuthService authService) {
        this.authService = Objects.requireNonNull(authService, "AuthService obligatoire.");
    }

    public void setUtilisateurService(UtilisateurService utilisateurService) {
        this.utilisateurService = utilisateurService;
        actualiserLienInscription();
    }

    /**
     * Active ou désactive le formulaire renforcé Administrateur.
     * Utilisé par l'écran AdminLoginView avant l'affichage.
     */
    public void setModeAdmin(boolean modeAdmin) {
        this.modeAdmin = modeAdmin;
        appliquerEspace();
        actualiserLienInscription();
    }

    /**
     * Configure l'espace de connexion. À appeler avant l'affichage de la vue.
     */
    public void setEspace(Role espace) {
        this.espaceSelectionne = espace;
        this.modeAdmin = espace == Role.ADMINISTRATEUR;
        appliquerEspace();
        actualiserLienInscription();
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

        Role espace = espaceEffectif();
        if (espace == null) {
            afficherMessage("Aucun espace de travail n'a été sélectionné.", true);
            return;
        }

        String identifiant = identifiantField == null ? "" : identifiantField.getText();
        if (identifiant == null || identifiant.isBlank()) {
            afficherMessage(LoginValidator.MSG_CHAMPS_OBLIGATOIRES, true);
            return;
        }
        if (motDePasseField == null || motDePasseField.getText().isEmpty()) {
            afficherMessage(LoginValidator.MSG_CHAMPS_OBLIGATOIRES, true);
            return;
        }
        if (espace == Role.ADMINISTRATEUR
                && (codeAdminField == null || codeAdminField.getText().isEmpty())) {
            afficherMessage(LoginValidator.MSG_CHAMPS_OBLIGATOIRES, true);
            return;
        }

        char[] motDePasse = motDePasseField.getText().toCharArray();
        motDePasseField.clear();

        char[] codeAdmin = null;
        if (espace == Role.ADMINISTRATEUR) {
            codeAdmin = codeAdminField.getText().toCharArray();
            codeAdminField.clear();
        }

        final char[] codeAdminFinal = codeAdmin;
        final Role espaceFinal = espace;

        if (connexionButton != null) {
            connexionButton.setDisable(true);
        }

        Task<UserSession> tache = new Task<>() {
            @Override
            protected UserSession call() {
                try {
                    if (espaceFinal == Role.ADMINISTRATEUR) {
                        return authService.loginAdmin(identifiant.trim(), motDePasse, codeAdminFinal);
                    }
                    return authService.login(identifiant.trim(), motDePasse, espaceFinal);
                } finally {
                    Arrays.fill(motDePasse, '\0');
                    if (codeAdminFinal != null) {
                        Arrays.fill(codeAdminFinal, '\0');
                    }
                }
            }
        };

        tache.setOnSucceeded(event -> {
            if (connexionButton != null) {
                connexionButton.setDisable(false);
            }
            UserSession session = tache.getValue();
            afficherMessage("Connexion réussie. Bienvenue "
                    + nomAffiche(session) + ".", false);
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

        Thread thread = new Thread(tache, "orangia-login");
        thread.setDaemon(true);
        thread.start();
    }

    // ------------------------------------------------------------------
    // Navigation vers le formulaire d'inscription Administrateur
    // ------------------------------------------------------------------

    @FXML
    private void handleOuvrirInscription() {
        // Le lien reste toujours accessible : la disponibilité réelle de
        // l'inscription est vérifiée au moment de la soumission, avec un
        // message explicite si un Administrateur existe déjà.
        afficherFormulaireInscription();
    }

    @FXML
    private void handleAnnulerInscription() {
        reinitialiserInscription();
        afficherFormulaireConnexion();
        actualiserLienInscription();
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

    /**
     * Valide le formulaire puis crée le premier compte Administrateur en base.
     *
     * <p>Le succès n'est affiché qu'après le commit de la transaction
     * effectuée par {@link UtilisateurService#creerPremierAdministrateur}.</p>
     */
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
            actualiserLienInscription();
        });

        tache.setOnFailed(event -> {
            if (creerCompteButton != null) {
                creerCompteButton.setDisable(false);
            }
            afficherMessageInscription(messageErreurInscription(tache.getException()), true);
            effacerChampsSecretsInscription();
            actualiserLienInscription();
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

    private void actualiserLienInscription() {
        if (ouvrirInscriptionButton == null) {
            return;
        }
        // Le lien « Créer un compte Administrateur » reste visible en
        // permanence sous le formulaire de connexion Administrateur.
        boolean visible = estModeAdmin();
        ouvrirInscriptionButton.setVisible(visible);
        ouvrirInscriptionButton.setManaged(visible);
    }

    private Role espaceEffectif() {
        if (espaceSelectionne != null) {
            return espaceSelectionne;
        }
        return modeAdmin ? Role.ADMINISTRATEUR : null;
    }

    private boolean estModeAdmin() {
        return espaceSelectionne == Role.ADMINISTRATEUR
                || (espaceSelectionne == null && modeAdmin);
    }

    private void appliquerEspace() {
        boolean administrateur = estModeAdmin();
        if (codeAdminContainer != null) {
            codeAdminContainer.setVisible(administrateur);
            codeAdminContainer.setManaged(administrateur);
        }
        if (codeAdminField != null) {
            codeAdminField.setDisable(!administrateur);
            if (!administrateur) {
                codeAdminField.clear();
            }
        }
        if (espaceLabel != null) {
            if (administrateur) {
                espaceLabel.setText("Connexion Administrateur");
            } else if (espaceSelectionne == null) {
                espaceLabel.setText("Connexion");
            } else {
                espaceLabel.setText("Espace " + WelcomeController.libelleEspace(espaceSelectionne));
            }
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

    /**
     * Message affiché dans le formulaire d'inscription en cas d'échec.
     * Les erreurs métier (validation, Administrateur déjà existant) portent
     * déjà un message français ; les erreurs de base sont reformulées.
     */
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
