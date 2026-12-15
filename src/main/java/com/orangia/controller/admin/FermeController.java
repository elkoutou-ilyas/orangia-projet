package com.orangia.controller.admin;

import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.service.FermeService;
import com.orangia.service.UtilisateurService;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class FermeController implements TaskScopedController {

    private FermeService fermeService;
    private UtilisateurService utilisateurService;

    private Role currentRole;
    private Long currentUserIdFerme = null;

    private Runnable onAllerParcelles;
    private Runnable onQuitter;

    private final ObservableList<Ferme> fermesData = FXCollections.observableArrayList();
    private final FilteredList<Ferme> filteredFermes = new FilteredList<>(fermesData, p -> true);
    private final ObservableList<ProfilUtilisateur> responsablesData = FXCollections.observableArrayList();
    private Ferme selectedFerme;

    private DatabaseTaskRunner taskRunner;

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    @FXML private TableView<Ferme> tableFermes;
    @FXML private TableColumn<Ferme, String> colCode;
    @FXML private TableColumn<Ferme, String> colNom;
    @FXML private TableColumn<Ferme, String> colLocalisation;
    @FXML private TableColumn<Ferme, String> colSuperficie;
    @FXML private TableColumn<Ferme, String> colStatut;

    @FXML private TextField txtCodeFerme;
    @FXML private TextField txtNomFerme;
    @FXML private TextField txtLocalisation;
    @FXML private TextField txtSuperficie;
    @FXML private ComboBox<String> cmbStatut;
    @FXML private ComboBox<ProfilUtilisateur> cmbResponsable;

    @FXML private Button btnNouveau;
    @FXML private Button btnEnregistrer;
    @FXML private Button btnDesactiver;
    @FXML private Button btnReactiver;
    @FXML private Button btnAttribuerResponsable;
    @FXML private Button btnActualiser;
    @FXML private TextField txtRecherche;

    @FXML private Label lblErreur;
    @FXML private Label lblStatutAction;
    @FXML private ProgressIndicator progressIndicator;

    public FermeController() {
    }

    public FermeController(FermeService fermeService, UtilisateurService utilisateurService) {
        this.fermeService = fermeService;
        this.utilisateurService = utilisateurService;
    }

    public void setOnAllerParcelles(Runnable onAllerParcelles) {
        this.onAllerParcelles = onAllerParcelles;
    }

    public void setOnQuitter(Runnable onQuitter) {
        this.onQuitter = onQuitter;
    }

    public void initContext(
            FermeService fermeService,
            UtilisateurService utilisateurService,
            Role currentRole,
            Long currentUserIdFerme
    ) {
        this.fermeService = Objects.requireNonNull(fermeService, "FermeService obligatoire.");
        this.utilisateurService = utilisateurService;
        this.currentRole = Objects.requireNonNull(currentRole, "Role obligatoire.");
        this.currentUserIdFerme = currentUserIdFerme;

        appliquerPermissions();
        chargerFermes();
        chargerResponsables();
    }

    @FXML
    public void initialize() {
        if (cmbStatut != null && cmbStatut.getItems().isEmpty()) {
            cmbStatut.setItems(FXCollections.observableArrayList("ACTIVE", "INACTIVE"));
            cmbStatut.setConverter(new StringConverter<>() {
                @Override public String toString(String value) {
                    if (value == null) return "";
                    return "ACTIVE".equals(value) ? "Active" : "Inactive";
                }
                @Override public String fromString(String value) {
                    if (value == null) return null;
                    return "Active".equalsIgnoreCase(value) ? "ACTIVE"
                            : "Inactive".equalsIgnoreCase(value) ? "INACTIVE" : value;
                }
            });
            cmbStatut.setValue("ACTIVE");
        }

        configurerColonnes();
        configurerComboResponsables();
        configurerRecherche();
        configurerSelectionTable();

        if (tableFermes != null) {
            tableFermes.setItems(filteredFermes);
        }

        appliquerPermissions();
    }

    private void configurerColonnes() {
        if (colCode != null) {
            colCode.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getCodeFerme())));
        }
        if (colNom != null) {
            colNom.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getNomFerme())));
        }
        if (colLocalisation != null) {
            colLocalisation.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getLocalisation())));
        }
        if (colSuperficie != null) {
            colSuperficie.setCellValueFactory(c -> {
                BigDecimal sup = c.getValue().getSuperficie();
                return new SimpleStringProperty(sup != null ? sup.toPlainString() : "");
            });
        }
        if (colStatut != null) {
            colStatut.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getStatut())));
        }
    }

    private void configurerComboResponsables() {
        if (cmbResponsable == null) {
            return;
        }
        cmbResponsable.setItems(responsablesData);
        cmbResponsable.setConverter(new StringConverter<>() {
            @Override
            public String toString(ProfilUtilisateur u) {
                if (u == null) {
                    return "";
                }
                String nomComplet = ((u.prenom() != null ? u.prenom() : "") + " " + (u.nom() != null ? u.nom() : "")).trim();
                return nomComplet.isEmpty()
                        ? u.identifiant() + " (#" + u.idUtilisateur() + ")"
                        : nomComplet + " (" + u.identifiant() + ")";
            }

            @Override
            public ProfilUtilisateur fromString(String s) {
                return null;
            }
        });
    }

    private void configurerRecherche() {
        if (txtRecherche == null) {
            return;
        }
        txtRecherche.textProperty().addListener((obs, oldVal, newVal) -> appliquerFiltreRecherche(newVal));
    }

    private void appliquerFiltreRecherche(String query) {
        String terme = query != null ? query.trim().toLowerCase() : "";
        filteredFermes.setPredicate(ferme -> {
            if (ferme == null) {
                return false;
            }
            if (terme.isEmpty()) {
                return true;
            }
            return containsIgnoreCase(ferme.getCodeFerme(), terme)
                    || containsIgnoreCase(ferme.getNomFerme(), terme)
                    || containsIgnoreCase(ferme.getLocalisation(), terme)
                    || containsIgnoreCase(ferme.getStatut(), terme);
        });
    }

    private void configurerSelectionTable() {
        if (tableFermes == null) {
            return;
        }
        tableFermes.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            selectedFerme = newVal;
            remplirFormulaire(newVal);
        });
    }

    private void remplirFormulaire(Ferme ferme) {
        effacerMessages();
        if (ferme == null) {
            if (txtCodeFerme != null) txtCodeFerme.clear();
            if (txtNomFerme != null) txtNomFerme.clear();
            if (txtLocalisation != null) txtLocalisation.clear();
            if (txtSuperficie != null) txtSuperficie.clear();
            if (cmbStatut != null) cmbStatut.setValue("ACTIVE");
            if (cmbResponsable != null) cmbResponsable.getSelectionModel().clearSelection();
            return;
        }

        if (txtCodeFerme != null) txtCodeFerme.setText(valOrEmpty(ferme.getCodeFerme()));
        if (txtNomFerme != null) txtNomFerme.setText(valOrEmpty(ferme.getNomFerme()));
        if (txtLocalisation != null) txtLocalisation.setText(valOrEmpty(ferme.getLocalisation()));
        if (txtSuperficie != null) {
            txtSuperficie.setText(ferme.getSuperficie() != null ? ferme.getSuperficie().toPlainString() : "");
        }
        if (cmbStatut != null) {
            cmbStatut.setValue(ferme.getStatut() != null ? ferme.getStatut() : "ACTIVE");
        }
    }

    private void appliquerPermissions() {
        boolean isAdmin = (currentRole == Role.ADMINISTRATEUR);
        if (btnNouveau != null) btnNouveau.setDisable(!isAdmin);
        if (btnEnregistrer != null) btnEnregistrer.setDisable(!isAdmin);
        if (btnDesactiver != null) btnDesactiver.setDisable(!isAdmin);
        if (btnReactiver != null) btnReactiver.setDisable(!isAdmin);
        if (btnAttribuerResponsable != null) btnAttribuerResponsable.setDisable(!isAdmin);
        if (cmbResponsable != null) cmbResponsable.setDisable(!isAdmin);

        if (txtCodeFerme != null) txtCodeFerme.setDisable(!isAdmin);
        if (txtNomFerme != null) txtNomFerme.setDisable(!isAdmin);
        if (txtLocalisation != null) txtLocalisation.setDisable(!isAdmin);
        if (txtSuperficie != null) txtSuperficie.setDisable(!isAdmin);
        if (cmbStatut != null) cmbStatut.setDisable(!isAdmin);
    }

    @FXML
    public void onAllerParcelles() {
        if (onAllerParcelles != null) {
            onAllerParcelles.run();
        }
    }

    @FXML
    public void onQuitter() {
        if (onQuitter != null) {
            onQuitter.run();
        } else {
            Platform.exit();
        }
    }

    @FXML
    public void onRechercher() {
        String terme = txtRecherche != null ? txtRecherche.getText().trim() : "";
        appliquerFiltreRecherche(terme);
        afficherStatut(filteredFermes.size() + " ferme(s) affichée(s).");
    }

    @FXML
    public void onNouveau() {
        if (!verifierAdminAction()) {
            return;
        }
        if (tableFermes != null) {
            tableFermes.getSelectionModel().clearSelection();
        }
        selectedFerme = null;
        remplirFormulaire(null);
        if (txtCodeFerme != null) {
            txtCodeFerme.requestFocus();
        }
    }

    @FXML
    public void onEnregistrer() {
        if (!verifierAdminAction()) {
            return;
        }
        if (fermeService == null) {
            afficherErreur("Service Ferme non initialisé.");
            return;
        }

        BigDecimal superficie;
        try {
            String rawSup = txtSuperficie != null ? txtSuperficie.getText().trim().replace(',', '.') : "";
            superficie = new BigDecimal(rawSup);
        } catch (NumberFormatException e) {
            afficherErreur("La superficie doit être un nombre valide.");
            return;
        }

        Ferme cible = (selectedFerme != null && selectedFerme.getIdFerme() != null)
                ? copierFermePourModification(selectedFerme)
                : new Ferme();

        cible.setCodeFerme(txtCodeFerme != null ? txtCodeFerme.getText().trim() : null);
        cible.setNomFerme(txtNomFerme != null ? txtNomFerme.getText().trim() : null);
        cible.setLocalisation(txtLocalisation != null ? txtLocalisation.getText().trim() : null);
        cible.setSuperficie(superficie);
        cible.setStatut(cmbStatut != null && cmbStatut.getValue() != null ? cmbStatut.getValue() : "ACTIVE");

        boolean isUpdate = (cible.getIdFerme() != null);

        Task<Ferme> task = new Task<>() {
            @Override
            protected Ferme call() {
                return isUpdate
                        ? fermeService.modifierFerme(cible, currentRole)
                        : fermeService.creerFerme(cible, currentRole);
            }
        };

        executerTask(
                task,
                isUpdate ? "Modification de la ferme..." : "Création de la ferme...",
                saved -> {
                    afficherStatut(isUpdate ? "Ferme modifiée avec succès." : "Ferme créée avec succès.");
                    chargerFermes();
                }
        );
    }

    @FXML
    public void onDesactiver() {
        if (!verifierAdminAction()) {
            return;
        }
        if (fermeService == null) {
            afficherErreur("Service Ferme non initialisé.");
            return;
        }
        if (selectedFerme == null || selectedFerme.getIdFerme() == null) {
            afficherErreur("Veuillez sélectionner une ferme à désactiver.");
            return;
        }

        Long idFerme = selectedFerme.getIdFerme();
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return fermeService.desactiverFerme(idFerme, currentRole);
            }
        };

        executerTask(
                task,
                "Désactivation de la ferme...",
                desactivee -> {
                    if (Boolean.TRUE.equals(desactivee)) {
                        afficherStatut("Ferme désactivée.");
                        chargerFermes();
                    } else {
                        afficherErreur("La désactivation n'a modifié aucune ferme.");
                    }
                }
        );
    }

    @FXML
    public void onReactiver() {
        if (!verifierAdminAction()) {
            return;
        }
        if (fermeService == null) {
            afficherErreur("Service Ferme non initialisé.");
            return;
        }
        if (selectedFerme == null || selectedFerme.getIdFerme() == null) {
            afficherErreur("Veuillez sélectionner une ferme à réactiver.");
            return;
        }

        Ferme cible = copierFermePourModification(selectedFerme);
        cible.setCodeFerme(selectedFerme.getCodeFerme());
        cible.setNomFerme(selectedFerme.getNomFerme());
        cible.setLocalisation(selectedFerme.getLocalisation());
        cible.setSuperficie(selectedFerme.getSuperficie());
        cible.setStatut("ACTIVE");

        Task<Ferme> task = new Task<>() {
            @Override
            protected Ferme call() {
                return fermeService.modifierFerme(cible, currentRole);
            }
        };

        executerTask(
                task,
                "Réactivation de la ferme...",
                saved -> {
                    afficherStatut("Ferme réactivée avec succès.");
                    chargerFermes();
                }
        );
    }

    @FXML
    public void onAttribuerResponsable() {
        if (!verifierAdminAction()) {
            return;
        }
        if (fermeService == null) {
            afficherErreur("Service Ferme non initialisé.");
            return;
        }
        if (selectedFerme == null || selectedFerme.getIdFerme() == null) {
            afficherErreur("Veuillez sélectionner une ferme.");
            return;
        }
        ProfilUtilisateur responsable = cmbResponsable != null ? cmbResponsable.getValue() : null;
        if (responsable == null || responsable.idUtilisateur() == null) {
            afficherErreur("Veuillez sélectionner un Responsable.");
            return;
        }

        Long idFerme = selectedFerme.getIdFerme();
        Long idResponsable = responsable.idUtilisateur();

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() {
                fermeService.attribuerResponsablePrincipal(idFerme, idResponsable, currentRole);
                return null;
            }
        };

        executerTask(
                task,
                "Attribution du Responsable...",
                ignored -> {
                    afficherStatut("Responsable principal attribué avec succès.");
                    chargerFermes();
                }
        );
    }

    @FXML
    public void onActualiser() {
        if (txtRecherche != null) {
            txtRecherche.clear();
        }
        chargerFermes();
        chargerResponsables();
    }

    public void chargerFermes() {
        if (fermeService == null) {
            return;
        }
        Task<List<Ferme>> task = new Task<>() {
            @Override
            protected List<Ferme> call() {
                return fermeService.consulterFermes(currentRole, currentUserIdFerme);
            }
        };

        executerTask(
                task,
                "Chargement des fermes...",
                liste -> {
                    fermesData.setAll(liste);
                    afficherStatut(liste.size() + " ferme(s) chargée(s).");
                }
        );
    }

    public void chargerResponsables() {
        if (utilisateurService == null || currentRole != Role.ADMINISTRATEUR) {
            responsablesData.clear();
            return;
        }
        Task<List<ProfilUtilisateur>> task = new Task<>() {
            @Override
            protected List<ProfilUtilisateur> call() {
                return utilisateurService.listerUtilisateurs().stream()
                        .filter(u -> u.role() == Role.RESPONSABLE && "ACTIF".equalsIgnoreCase(u.statut()))
                        .toList();
            }
        };

        task.setOnSucceeded(e -> responsablesData.setAll(task.getValue()));
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            afficherErreur(ex != null && ex.getMessage() != null
                    ? ex.getMessage()
                    : "Impossible de charger la liste des responsables.");
        });
        taskRunner.execute(task);
    }

    private <T> void executerTask(Task<T> task, String messageEnCours, Consumer<T> onSuccess) {
        effacerMessages();
        setChargement(true, messageEnCours);

        task.setOnSucceeded(e -> {
            setChargement(false, "");
            onSuccess.accept(task.getValue());
        });

        task.setOnFailed(e -> {
            setChargement(false, "");
            Throwable ex = task.getException();
            String msg = (ex != null && ex.getMessage() != null && !ex.getMessage().isBlank())
                    ? ex.getMessage()
                    : "Une erreur inattendue est survenue.";
            afficherErreur(msg);
        });

        taskRunner.execute(task);
    }

    private boolean verifierAdminAction() {
        if (currentRole != Role.ADMINISTRATEUR) {
            afficherErreur("Accès refusé : opération réservée à l'Administrateur.");
            return false;
        }
        return true;
    }

    private Ferme copierFermePourModification(Ferme source) {
        Ferme copy = new Ferme();
        copy.setIdFerme(source.getIdFerme());
        copy.setDateCreation(source.getDateCreation());
        return copy;
    }

    private void setChargement(boolean actif, String message) {
        if (progressIndicator != null) {
            progressIndicator.setVisible(actif);
            progressIndicator.setManaged(actif);
        }
        if (lblStatutAction != null && message != null) {
            lblStatutAction.setText(message);
        }
    }

    private void afficherErreur(String message) {
        if (lblErreur != null) {
            lblErreur.setText(message);
            lblErreur.setVisible(true);
            lblErreur.setManaged(true);
        }
        if (lblStatutAction != null) {
            lblStatutAction.setText("");
        }
    }

    private void afficherStatut(String message) {
        if (lblStatutAction != null) {
            lblStatutAction.setText(message);
        }
        if (lblErreur != null) {
            lblErreur.setText("");
            lblErreur.setVisible(false);
            lblErreur.setManaged(false);
        }
    }

    private void effacerMessages() {
        if (lblErreur != null) {
            lblErreur.setText("");
            lblErreur.setVisible(false);
            lblErreur.setManaged(false);
        }
    }

    private boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase().contains(query);
    }

    private String valOrEmpty(String s) {
        return s != null ? s : "";
    }

}
