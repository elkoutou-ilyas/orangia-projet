package com.orangia.controller.admin;

import com.orangia.controller.auth.WorkspaceSelectionController;
import com.orangia.exception.BusinessException;
import com.orangia.service.AuthService;
import com.orangia.service.UtilisateurService;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Consultation du profil de l'utilisateur connecté.
 *
 * <p>La vue est strictement en lecture seule : aucune donnée secrète (mot de passe,
 * code Administrateur, hash) n'est chargée ni affichée. La modification des secrets
 * relève exclusivement de l'Administrateur via {@link UtilisateursController}.</p>
 */
public class ProfilController implements TaskScopedController {

    private static final DateTimeFormatter FORMAT_DATE_HEURE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private Label avatarLabel;

    @FXML
    private Label identifiantLabel;

    @FXML
    private Label nomCompletLabel;

    @FXML
    private Label roleLabel;

    @FXML
    private Label fermeLabel;

    @FXML
    private Label statutLabel;

    @FXML
    private Label telephoneLabel;

    @FXML
    private Label emailLabel;

    @FXML
    private Label dateCreationLabel;

    @FXML
    private Label derniereConnexionLabel;

    @FXML
    private Label messageLabel;

    @FXML
    private Button rafraichirButton;

    @FXML
    private Button deconnexionButton;

    private UtilisateurService utilisateurService;
    private AuthService authService;
    private Runnable onDeconnexion;
    private DatabaseTaskRunner taskRunner;

    public ProfilController() {
    }

    public ProfilController(UtilisateurService utilisateurService, AuthService authService) {
        setUtilisateurService(utilisateurService);
        setAuthService(authService);
    }

    @FXML
    public void initialize() {
        afficherMessage(null, false);
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    public void setUtilisateurService(UtilisateurService utilisateurService) {
        this.utilisateurService = Objects.requireNonNull(
                utilisateurService, "UtilisateurService obligatoire.");
    }

    public void setAuthService(AuthService authService) {
        this.authService = Objects.requireNonNull(authService, "AuthService obligatoire.");
    }

    public void setOnDeconnexion(Runnable onDeconnexion) {
        this.onDeconnexion = onDeconnexion;
    }

    /**
     * Recharge le profil de l'utilisateur actuellement authentifié.
     */
    public void rafraichir() {
        if (utilisateurService == null) {
            afficherMessage("Profil non configuré : service utilisateur indisponible.", true);
            return;
        }

        if (rafraichirButton != null) {
            rafraichirButton.setDisable(true);
        }
        afficherMessage("Chargement du profil…", false);

        Task<ProfilUtilisateur> tache = new Task<>() {
            @Override
            protected ProfilUtilisateur call() {
                return utilisateurService.consulterMonProfil();
            }
        };

        tache.setOnSucceeded(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            ProfilUtilisateur profil = tache.getValue();
            if (profil == null) {
                afficherMessage("Aucun profil n'a été retourné.", true);
                return;
            }
            appliquerProfil(profil);
            afficherMessage("Profil chargé.", false);
        });

        tache.setOnFailed(event -> {
            if (rafraichirButton != null) {
                rafraichirButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-profil");
    }

    @FXML
    private void handleRafraichir() {
        rafraichir();
    }

    @FXML
    private void handleDeconnexion() {
        if (authService == null) {
            afficherMessage("Service d'authentification indisponible.", true);
            return;
        }
        if (deconnexionButton != null) {
            deconnexionButton.setDisable(true);
        }
        afficherMessage("Déconnexion en cours…", false);

        Task<Void> tache = new Task<>() {
            @Override
            protected Void call() {
                authService.logout();
                return null;
            }
        };

        tache.setOnSucceeded(event -> {
            if (deconnexionButton != null) {
                deconnexionButton.setDisable(false);
            }
            afficherMessage("Vous êtes déconnecté.", false);
            if (onDeconnexion != null) {
                onDeconnexion.run();
            }
        });

        tache.setOnFailed(event -> {
            if (deconnexionButton != null) {
                deconnexionButton.setDisable(false);
            }
            afficherMessage(messageErreur(tache.getException()), true);
        });

        demarrer(tache, "orangia-deconnexion");
    }

    private void appliquerProfil(ProfilUtilisateur profil) {
        String prenom = profil.prenom() == null ? "" : profil.prenom().trim();
        String nom = profil.nom() == null ? "" : profil.nom().trim();
        String nomComplet = (prenom + " " + nom).trim();

        if (identifiantLabel != null) {
            identifiantLabel.setText(texte(profil.identifiant()));
        }
        if (nomCompletLabel != null) {
            nomCompletLabel.setText(nomComplet.isEmpty() ? "—" : nomComplet);
        }
        if (avatarLabel != null) {
            avatarLabel.setText(initiales(prenom, nom));
        }
        if (roleLabel != null) {
            roleLabel.setText(profil.role() == null
                    ? "—"
                    : WorkspaceSelectionController.libelleEspace(profil.role()));
        }
        if (fermeLabel != null) {
            fermeLabel.setText(profil.idFerme() == null
                    ? "Accès global"
                    : "Ferme #" + profil.idFerme());
        }
        if (statutLabel != null) {
            statutLabel.setText(texte(profil.statut()));
        }
        if (telephoneLabel != null) {
            telephoneLabel.setText(valeurOuTiret(profil.telephone()));
        }
        if (emailLabel != null) {
            emailLabel.setText(valeurOuTiret(profil.email()));
        }
        if (dateCreationLabel != null) {
            dateCreationLabel.setText(formater(profil.dateCreation()));
        }
        if (derniereConnexionLabel != null) {
            derniereConnexionLabel.setText(formater(profil.derniereConnexion()));
        }
    }

    private static String initiales(String prenom, String nom) {
        String premiere = premiereLettre(prenom);
        String seconde = premiereLettre(nom);
        String initiales = (premiere + seconde).trim();
        return initiales.isEmpty() ? "?" : initiales.toUpperCase();
    }

    private static String premiereLettre(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return "";
        }
        return valeur.trim().substring(0, 1);
    }

    private static String formater(OffsetDateTime valeur) {
        return valeur == null ? "—" : FORMAT_DATE_HEURE.format(valeur);
    }

    private static String valeurOuTiret(String valeur) {
        return valeur == null || valeur.isBlank() ? "—" : valeur;
    }

    private static String texte(String valeur) {
        return valeur == null || valeur.isBlank() ? "—" : valeur;
    }

    private void demarrer(Task<?> tache, String nom) {
        taskRunner.execute(tache);
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue lors du chargement du profil.";
        }
        if (erreur instanceof BusinessException && erreur.getMessage() != null) {
            return erreur.getMessage();
        }
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank()
                ? "Une erreur inattendue est survenue lors du chargement du profil."
                : message;
    }

    private void afficherMessage(String message, boolean erreur) {
        if (messageLabel == null) {
            return;
        }
        boolean visible = message != null && !message.isBlank();
        messageLabel.setText(visible ? message : "");
        messageLabel.setVisible(visible);
        messageLabel.setManaged(visible);
        messageLabel.setStyle(erreur ? "-fx-text-fill: #b00020;" : "-fx-text-fill: #1b5e20;");
    }
}
