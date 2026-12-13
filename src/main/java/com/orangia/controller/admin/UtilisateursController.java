package com.orangia.controller.admin;

import com.orangia.controller.auth.WorkspaceSelectionController;
import com.orangia.exception.BusinessException;
import com.orangia.model.Role;
import com.orangia.service.UtilisateurService;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import com.orangia.util.AlertUtil;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Gestion des comptes utilisateurs pour l'espace Administrateur.
 *
 * <p>Toutes les règles de sécurité (unicité, cohérence rôle/ferme, hachage,
 * journalisation, autorisations) sont appliquées par {@link UtilisateurService}.
 * Le contrôleur se limite à la collecte des saisies, aux validations d'interface
 * et au rafraîchissement de la table.</p>
 */
public class UtilisateursController implements TaskScopedController {

    private static final DateTimeFormatter FORMAT_DATE_HEURE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private TableView<ProfilUtilisateur> utilisateursTable;

    @FXML
    private TableColumn<ProfilUtilisateur, String> idColumn;

    @FXML
    private TableColumn<ProfilUtilisateur, String> identifiantColumn;

    @FXML
    private TableColumn<ProfilUtilisateur, String> nomPrenomColumn;

    @FXML
    private TableColumn<ProfilUtilisateur, String> roleColumn;

    @FXML
    private TableColumn<ProfilUtilisateur, String> fermeColumn;

    @FXML
    private TableColumn<ProfilUtilisateur, String> statutColumn;

    @FXML
    private TableColumn<ProfilUtilisateur, String> derniereConnexionColumn;

    @FXML
    private TextField rechercheField;

    @FXML
    private TextField identifiantField;

    @FXML
    private TextField nomField;

    @FXML
    private TextField prenomField;

    @FXML
    private TextField telephoneField;

    @FXML
    private TextField emailField;

    @FXML
    private TextField idFermeField;

    @FXML
    private PasswordField motDePasseField;

    @FXML
    private PasswordField codeAdminField;

    @FXML
    private Node codeAdminContainer;

    @FXML
    private ComboBox<Role> roleComboBox;

    @FXML
    private Label messageLabel;

    @FXML
    private Label modeLabel;

    @FXML
    private Button enregistrerButton;

    @FXML
    private Button annulerButton;

    @FXML
    private Button desactiverButton;

    @FXML
    private Button reactiverButton;

    @FXML
    private Button suspendreButton;

    @FXML
    private Button reinitialiserMotDePasseButton;

    @FXML
    private Button reinitialiserCodeButton;

    private UtilisateurService utilisateurService;
    private DatabaseTaskRunner taskRunner;
    private final ObservableList<ProfilUtilisateur> donnees = FXCollections.observableArrayList();
    private final FilteredList<ProfilUtilisateur> donneesFiltrees = new FilteredList<>(donnees, p -> true);
    private ProfilUtilisateur selection;
    private boolean modeEdition;

    public UtilisateursController() {
    }

    public UtilisateursController(UtilisateurService utilisateurService) {
        setUtilisateurService(utilisateurService);
    }

    @FXML
    public void initialize() {
        configurerColonnes();
        if (utilisateursTable != null) {
            utilisateursTable.setItems(donneesFiltrees);
            utilisateursTable.getSelectionModel().selectedItemProperty()
                    .addListener((observable, ancien, nouveau) -> {
                        if (nouveau != null) {
                            remplirFormulaire(nouveau);
                        }
                    });
        }
        if (rechercheField != null) {
            rechercheField.textProperty().addListener(
                    (observable, ancien, nouveau) -> donnerFiltrees().setPredicate(this::correspondRecherche));
        }
        configurerRoles();
        reinitialiserFormulaire();
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    public void setUtilisateurService(UtilisateurService utilisateurService) {
        this.utilisateurService = Objects.requireNonNull(utilisateurService, "UtilisateurService obligatoire.");
    }

    /**
     * Recharge tous les comptes depuis la couche Service.
     */
    public void rafraichir() {
        if (utilisateurService == null) {
            afficherMessage("Service utilisateur non configuré.", true);
            return;
        }
        executerAsync(utilisateurService::listerUtilisateurs, liste -> {
            donnees.setAll(liste);
            donneesFiltrees.setPredicate(this::correspondRecherche);
            if (selection != null) {
                Long idSelection = selection.idUtilisateur();
                liste.stream()
                        .filter(p -> Objects.equals(p.idUtilisateur(), idSelection))
                        .findFirst()
                        .ifPresent(this::remplirFormulaire);
            }
            afficherMessage(liste.size() + " compte(s) chargé(s).", false);
        });
    }

    @FXML
    private void handleEnregistrer() {
        if (utilisateurService == null) {
            afficherMessage("Service utilisateur non configuré.", true);
            return;
        }

        try {
            Role role = roleComboBox == null ? null : roleComboBox.getValue();
            if (role == null) {
                afficherMessage("Le rôle est obligatoire.", true);
                return;
            }

            String identifiant = valeur(identifiantField);
            String nom = valeur(nomField);
            String prenom = valeur(prenomField);
            String telephone = valeur(telephoneField);
            String email = valeur(emailField);
            Long idFerme = lireIdFerme();

            if (modeEdition && selection != null) {
                char[] nouveauCode = role == Role.ADMINISTRATEUR && codeAdminField != null
                        ? codeAdminField.getText().toCharArray()
                        : null;
                char[] codeEffectif = nouveauCode != null && nouveauCode.length > 0 ? nouveauCode : null;
                Long idCible = selection.idUtilisateur();

                executerAsync(() -> {
                    try {
                        utilisateurService.modifierCompte(
                                idCible, role, idFerme, nom, prenom, telephone, email, codeEffectif);
                        return null;
                    } finally {
                        if (nouveauCode != null) {
                            Arrays.fill(nouveauCode, '\0');
                        }
                    }
                }, ignored -> {
                    if (codeAdminField != null) {
                        codeAdminField.clear();
                    }
                    afficherMessage("Compte modifié avec succès.", false);
                    rafraichir();
                });
                return;
            }

            char[] motDePasse = motDePasseField == null
                    ? new char[0]
                    : motDePasseField.getText().toCharArray();
            if (motDePasseField != null) {
                motDePasseField.clear();
            }

            char[] codeAdmin = role == Role.ADMINISTRATEUR && codeAdminField != null
                    ? codeAdminField.getText().toCharArray()
                    : null;
            if (codeAdminField != null) {
                codeAdminField.clear();
            }

            executerAsync(() -> {
                try {
                    utilisateurService.creerCompte(
                            identifiant, motDePasse, codeAdmin, role, idFerme,
                            nom, prenom, telephone, email);
                    return null;
                } finally {
                    Arrays.fill(motDePasse, '\0');
                    if (codeAdmin != null) {
                        Arrays.fill(codeAdmin, '\0');
                    }
                }
            }, ignored -> {
                afficherMessage("Compte créé avec succès.", false);
                reinitialiserFormulaire();
                rafraichir();
            });
        } catch (BusinessException e) {
            afficherMessage(e.getMessage(), true);
        }
    }

    @FXML
    private void handleAnnuler() {
        reinitialiserFormulaire();
    }

    @FXML
    private void handleDesactiver() {
        ProfilUtilisateur cible = selectionOuErreur();
        if (cible == null) {
            return;
        }
        if (!AlertUtil.showConfirmation("Désactivation",
                "Désactiver le compte « " + cible.identifiant() + " » ?")) {
            return;
        }
        Optional<String> motif = demanderMotif("Désactivation du compte");
        if (motif.isEmpty()) {
            return;
        }
        executerAsync(() -> {
            utilisateurService.desactiverCompte(cible.idUtilisateur(), motif.get());
            return null;
        }, ignored -> {
            afficherMessage("Compte désactivé.", false);
            rafraichir();
        });
    }

    @FXML
    private void handleReactiver() {
        ProfilUtilisateur cible = selectionOuErreur();
        if (cible == null) {
            return;
        }
        if (!AlertUtil.showConfirmation("Réactivation",
                "Réactiver le compte « " + cible.identifiant() + " » ?")) {
            return;
        }
        Optional<String> motif = demanderMotif("Réactivation du compte");
        if (motif.isEmpty()) {
            return;
        }
        executerAsync(() -> {
            utilisateurService.activerCompte(
                    cible.idUtilisateur(),
                    motif.get().isBlank() ? "Réactivation administrative" : motif.get());
            return null;
        }, ignored -> {
            afficherMessage("Compte réactivé.", false);
            rafraichir();
        });
    }

    @FXML
    private void handleSuspendre() {
        ProfilUtilisateur cible = selectionOuErreur();
        if (cible == null) {
            return;
        }
        if (!AlertUtil.showConfirmation("Suspension",
                "Suspendre le compte « " + cible.identifiant() + " » ?")) {
            return;
        }
        Optional<String> motif = demanderMotif("Suspension du compte");
        if (motif.isEmpty()) {
            return;
        }
        executerAsync(() -> {
            utilisateurService.suspendreCompte(cible.idUtilisateur(), motif.get());
            return null;
        }, ignored -> {
            afficherMessage("Compte suspendu.", false);
            rafraichir();
        });
    }

    @FXML
    private void handleReinitialiserMotDePasse() {
        ProfilUtilisateur cible = selectionOuErreur();
        if (cible == null) {
            return;
        }
        Optional<char[]> secret = demanderSecret(
                "Réinitialisation du mot de passe",
                "Nouveau mot de passe pour « " + cible.identifiant() + " »");
        if (secret.isEmpty()) {
            return;
        }
        char[] nouveauMotDePasse = secret.get();
        executerAsync(() -> {
            try {
                utilisateurService.reinitialiserMotDePasse(
                        cible.idUtilisateur(), nouveauMotDePasse,
                        "Réinitialisation par l'Administrateur depuis l'interface");
                return null;
            } finally {
                Arrays.fill(nouveauMotDePasse, '\0');
            }
        }, ignored -> afficherMessage("Mot de passe réinitialisé.", false));
    }

    @FXML
    private void handleReinitialiserCodeAdmin() {
        ProfilUtilisateur cible = selectionOuErreur();
        if (cible == null) {
            return;
        }
        if (cible.role() != Role.ADMINISTRATEUR) {
            afficherMessage("Seul un compte Administrateur possède un code alphanumérique.", true);
            return;
        }
        Optional<char[]> secret = demanderSecret(
                "Réinitialisation du code Administrateur",
                "Nouveau code alphanumérique pour « " + cible.identifiant() + " »");
        if (secret.isEmpty()) {
            return;
        }
        char[] nouveauCode = secret.get();
        executerAsync(() -> {
            try {
                utilisateurService.reinitialiserCodeAdmin(
                        cible.idUtilisateur(), nouveauCode,
                        "Réinitialisation du code Administrateur depuis l'interface");
                return null;
            } finally {
                Arrays.fill(nouveauCode, '\0');
            }
        }, ignored -> afficherMessage("Code Administrateur réinitialisé.", false));
    }

    @FXML
    private void handleRafraichir() {
        rafraichir();
    }

    private void configurerColonnes() {
        if (utilisateursTable == null) {
            return;
        }
        idColumn = colonne(idColumn, "ID",
                p -> p.idUtilisateur() == null ? "" : String.valueOf(p.idUtilisateur()));
        identifiantColumn = colonne(identifiantColumn, "Identifiant", ProfilUtilisateur::identifiant);
        nomPrenomColumn = colonne(nomPrenomColumn, "Nom complet",
                p -> (texte(p.prenom()) + " " + texte(p.nom())).trim());
        roleColumn = colonne(roleColumn, "Rôle",
                p -> p.role() == null ? "" : WorkspaceSelectionController.libelleEspace(p.role()));
        fermeColumn = colonne(fermeColumn, "Ferme",
                p -> p.idFerme() == null ? "—" : String.valueOf(p.idFerme()));
        statutColumn = colonne(statutColumn, "Statut", ProfilUtilisateur::statut);
        derniereConnexionColumn = colonne(derniereConnexionColumn, "Dernière connexion",
                p -> formater(p.derniereConnexion()));
    }

    private TableColumn<ProfilUtilisateur, String> colonne(
            TableColumn<ProfilUtilisateur, String> existante,
            String titre,
            Function<ProfilUtilisateur, String> extracteur) {
        TableColumn<ProfilUtilisateur, String> colonne = existante != null
                ? existante
                : new TableColumn<>(titre);
        colonne.setCellValueFactory(cell -> new ReadOnlyStringWrapper(extracteur.apply(cell.getValue())));
        if (!utilisateursTable.getColumns().contains(colonne)) {
            utilisateursTable.getColumns().add(colonne);
        }
        return colonne;
    }

    private void configurerRoles() {
        if (roleComboBox == null) {
            return;
        }
        roleComboBox.setItems(FXCollections.observableArrayList(Role.values()));
        roleComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Role role) {
                return role == null ? "" : WorkspaceSelectionController.libelleEspace(role);
            }

            @Override
            public Role fromString(String texte) {
                if (texte == null || texte.isBlank()) {
                    return null;
                }
                for (Role role : Role.values()) {
                    if (WorkspaceSelectionController.libelleEspace(role).equalsIgnoreCase(texte.trim())) {
                        return role;
                    }
                }
                return null;
            }
        });
        roleComboBox.valueProperty().addListener(
                (observable, ancien, nouveau) -> appliquerReglesRole(nouveau));
    }

    private void appliquerReglesRole(Role role) {
        boolean administrateur = role == Role.ADMINISTRATEUR;
        boolean responsable = role == Role.RESPONSABLE;

        if (codeAdminContainer != null) {
            codeAdminContainer.setVisible(administrateur);
            codeAdminContainer.setManaged(administrateur);
        }
        if (codeAdminField != null) {
            codeAdminField.setDisable(!administrateur);
            if (!administrateur) {
                codeAdminField.clear();
            } else {
                codeAdminField.setPromptText(modeEdition
                        ? "Laisser vide pour conserver le code actuel"
                        : "Code alphanumérique obligatoire");
            }
        }
        if (idFermeField != null) {
            idFermeField.setDisable(!responsable);
            if (!responsable) {
                idFermeField.clear();
            }
        }
    }

    private void remplirFormulaire(ProfilUtilisateur profil) {
        if (profil == null) {
            return;
        }
        selection = profil;
        modeEdition = true;

        if (identifiantField != null) {
            identifiantField.setText(profil.identifiant());
            identifiantField.setEditable(false);
        }
        if (nomField != null) {
            nomField.setText(profil.nom());
        }
        if (prenomField != null) {
            prenomField.setText(profil.prenom());
        }
        if (telephoneField != null) {
            telephoneField.setText(profil.telephone());
        }
        if (emailField != null) {
            emailField.setText(profil.email());
        }
        if (roleComboBox != null) {
            roleComboBox.setValue(profil.role());
        }
        if (idFermeField != null) {
            idFermeField.setDisable(profil.role() != Role.RESPONSABLE);
            idFermeField.setText(profil.idFerme() == null ? "" : String.valueOf(profil.idFerme()));
        }
        if (motDePasseField != null) {
            motDePasseField.clear();
            motDePasseField.setDisable(true);
        }
        if (codeAdminField != null) {
            codeAdminField.clear();
        }
        if (modeLabel != null) {
            modeLabel.setText("Modification du compte « " + profil.identifiant() + " »");
        }
        if (enregistrerButton != null) {
            enregistrerButton.setText("Enregistrer les modifications");
        }
        activerActionsCompte(true);
    }

    private void reinitialiserFormulaire() {
        selection = null;
        modeEdition = false;
        if (utilisateursTable != null) {
            utilisateursTable.getSelectionModel().clearSelection();
        }
        if (identifiantField != null) {
            identifiantField.clear();
            identifiantField.setEditable(true);
        }
        if (nomField != null) {
            nomField.clear();
        }
        if (prenomField != null) {
            prenomField.clear();
        }
        if (telephoneField != null) {
            telephoneField.clear();
        }
        if (emailField != null) {
            emailField.clear();
        }
        if (codeAdminField != null) {
            codeAdminField.clear();
        }
        if (roleComboBox != null) {
            roleComboBox.setValue(null);
        }
        appliquerReglesRole(null);
        if (motDePasseField != null) {
            motDePasseField.clear();
            motDePasseField.setDisable(false);
        }
        if (modeLabel != null) {
            modeLabel.setText("Nouveau compte");
        }
        if (enregistrerButton != null) {
            enregistrerButton.setText("Créer le compte");
        }
        activerActionsCompte(false);
    }

    private void activerActionsCompte(boolean actif) {
        if (desactiverButton != null) {
            desactiverButton.setDisable(!actif);
        }
        if (reactiverButton != null) {
            reactiverButton.setDisable(!actif);
        }
        if (suspendreButton != null) {
            suspendreButton.setDisable(!actif);
        }
        if (reinitialiserMotDePasseButton != null) {
            reinitialiserMotDePasseButton.setDisable(!actif);
        }
        if (reinitialiserCodeButton != null) {
            reinitialiserCodeButton.setDisable(!actif || selection == null
                    || selection.role() != Role.ADMINISTRATEUR);
        }
    }

    private ProfilUtilisateur selectionOuErreur() {
        if (selection == null) {
            afficherMessage("Veuillez sélectionner un compte dans la table.", true);
            return null;
        }
        return selection;
    }

    private Long lireIdFerme() {
        String valeur = valeur(idFermeField);
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseLong(valeur.trim());
            if (id <= 0) {
                throw new NumberFormatException("Identifiant non positif");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new BusinessException("L'identifiant de ferme doit être un nombre entier positif.");
        }
    }

    private Optional<String> demanderMotif(String titre) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(titre);
        dialog.setHeaderText("Motif de l'action");
        dialog.setContentText("Motif :");
        dialog.getEditor().setPromptText("Saisir un motif (facultatif)");
        return dialog.showAndWait();
    }

    private Optional<char[]> demanderSecret(String titre, String entete) {
        Dialog<char[]> dialog = new Dialog<>();
        dialog.setTitle(titre);
        dialog.setHeaderText(entete);
        ButtonType valider = new ButtonType("Valider", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(valider, ButtonType.CANCEL);

        PasswordField champ = new PasswordField();
        champ.setPromptText("Nouveau secret");
        Label indication = new Label("Le secret n'est jamais affiché ni conservé en clair.");
        indication.setWrapText(true);
        dialog.getDialogPane().setContent(new VBox(8, indication, champ));

        dialog.setResultConverter(bouton ->
                bouton == valider ? champ.getText().toCharArray() : null);
        Optional<char[]> resultat = dialog.showAndWait();
        return resultat == null ? Optional.empty() : resultat;
    }

    private boolean correspondRecherche(ProfilUtilisateur profil) {
        String requete = rechercheField == null ? null : rechercheField.getText();
        if (requete == null || requete.isBlank()) {
            return true;
        }
        String filtre = requete.trim().toLowerCase(Locale.ROOT);
        return contient(profil.identifiant(), filtre)
                || contient(profil.nom(), filtre)
                || contient(profil.prenom(), filtre)
                || contient(profil.statut(), filtre)
                || (profil.role() != null
                && contient(WorkspaceSelectionController.libelleEspace(profil.role()), filtre));
    }

    private static boolean contient(String valeur, String filtre) {
        return valeur != null && valeur.toLowerCase(Locale.ROOT).contains(filtre);
    }

    private FilteredList<ProfilUtilisateur> donnerFiltrees() {
        return donneesFiltrees;
    }

    private <T> void executerAsync(Callable<T> travail, Consumer<T> succes) {
        Task<T> tache = new Task<>() {
            @Override
            protected T call() throws Exception {
                return travail.call();
            }
        };
        tache.setOnSucceeded(event -> succes.accept(tache.getValue()));
        tache.setOnFailed(event -> afficherMessage(messageErreur(tache.getException()), true));
        taskRunner.execute(tache);
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) {
            return "Une erreur inattendue est survenue.";
        }
        if (erreur instanceof BusinessException && erreur.getMessage() != null) {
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

    private static String valeur(TextField champ) {
        return champ == null ? null : champ.getText();
    }

    private static String texte(String valeur) {
        return valeur == null ? "" : valeur;
    }

    private static String formater(OffsetDateTime valeur) {
        return valeur == null ? "—" : FORMAT_DATE_HEURE.format(valeur);
    }
}
