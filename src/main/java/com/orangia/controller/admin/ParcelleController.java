package com.orangia.controller.admin;

import com.orangia.model.Ferme;
import com.orangia.model.Parcelle;
import com.orangia.model.Role;
import com.orangia.service.FermeService;
import com.orangia.service.ParcelleService;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class ParcelleController implements TaskScopedController {

    private ParcelleService parcelleService;
    private FermeService fermeService;

    private Role currentRole;
    private Long currentUserIdFerme = null;

    private Runnable onAllerFermes;
    private Runnable onQuitter;

    private final ObservableList<Parcelle> parcellesData = FXCollections.observableArrayList();
    private final ObservableList<Ferme> fermesFiltreData = FXCollections.observableArrayList();
    private final ObservableList<Ferme> fermesFormData = FXCollections.observableArrayList();

    private Parcelle selectedParcelle;

    private DatabaseTaskRunner taskRunner;

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    @FXML private TableView<Parcelle> tableParcelles;
    @FXML private TableColumn<Parcelle, String> colCode;
    @FXML private TableColumn<Parcelle, String> colNom;
    @FXML private TableColumn<Parcelle, String> colFerme;
    @FXML private TableColumn<Parcelle, String> colSuperficie;
    @FXML private TableColumn<Parcelle, String> colVariete;
    @FXML private TableColumn<Parcelle, String> colArbres;
    @FXML private TableColumn<Parcelle, String> colStatut;

    @FXML private ComboBox<Ferme> cmbFiltreFerme;
    @FXML private TextField txtRecherche;

    @FXML private ComboBox<Ferme> cmbFormFerme;
    @FXML private TextField txtCodeParcelle;
    @FXML private TextField txtNomParcelle;
    @FXML private TextField txtSuperficie;
    @FXML private TextField txtVarieteOrange;
    @FXML private TextField txtNombreArbres;
    @FXML private TextField txtAnneePlantation;
    @FXML private ComboBox<String> cmbStatut;

    @FXML private Button btnNouveau;
    @FXML private Button btnEnregistrer;
    @FXML private Button btnDesactiver;
    @FXML private Button btnRechercher;
    @FXML private Button btnActualiser;

    @FXML private Label lblErreur;
    @FXML private Label lblStatutAction;
    @FXML private ProgressIndicator progressIndicator;

    public ParcelleController() {
    }

    public ParcelleController(ParcelleService parcelleService, FermeService fermeService) {
        this.parcelleService = parcelleService;
        this.fermeService = fermeService;
    }

    public void setOnAllerFermes(Runnable onAllerFermes) {
        this.onAllerFermes = onAllerFermes;
    }

    public void setOnQuitter(Runnable onQuitter) {
        this.onQuitter = onQuitter;
    }

    public void initContext(
            ParcelleService parcelleService,
            FermeService fermeService,
            Role currentRole,
            Long currentUserIdFerme
    ) {
        this.parcelleService = Objects.requireNonNull(parcelleService, "ParcelleService obligatoire.");
        this.fermeService = fermeService;
        this.currentRole = Objects.requireNonNull(currentRole, "Role obligatoire.");
        this.currentUserIdFerme = currentUserIdFerme;

        appliquerPermissions();
        chargerFermesEtParcelles();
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
        configurerCombosFermes();
        configurerSelectionTable();

        if (tableParcelles != null) {
            tableParcelles.setItems(parcellesData);
        }

        appliquerPermissions();
    }

    private void configurerColonnes() {
        if (colCode != null) {
            colCode.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getCodeParcelle())));
        }
        if (colNom != null) {
            colNom.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getNomParcelle())));
        }
        if (colFerme != null) {
            colFerme.setCellValueFactory(c -> {
                Long idF = c.getValue().getIdFerme();
                return new SimpleStringProperty(idF != null ? nomFermeParId(idF) : "");
            });
        }
        if (colSuperficie != null) {
            colSuperficie.setCellValueFactory(c -> {
                BigDecimal sup = c.getValue().getSuperficie();
                return new SimpleStringProperty(sup != null ? sup.toPlainString() : "");
            });
        }
        if (colVariete != null) {
            colVariete.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getVarieteOrange())));
        }
        if (colArbres != null) {
            colArbres.setCellValueFactory(c -> new SimpleStringProperty(
                    c.getValue().getNombreArbres() != null ? String.valueOf(c.getValue().getNombreArbres()) : ""
            ));
        }
        if (colStatut != null) {
            colStatut.setCellValueFactory(c -> new SimpleStringProperty(valOrEmpty(c.getValue().getStatut())));
        }
    }

    private void configurerCombosFermes() {
        StringConverter<Ferme> converter = new StringConverter<>() {
            @Override
            public String toString(Ferme f) {
                if (f == null) {
                    return "Toutes les fermes";
                }
                String code = f.getCodeFerme() != null ? f.getCodeFerme() + " - " : "";
                return code + valOrEmpty(f.getNomFerme());
            }

            @Override
            public Ferme fromString(String s) {
                return null;
            }
        };

        if (cmbFiltreFerme != null) {
            cmbFiltreFerme.setItems(fermesFiltreData);
            cmbFiltreFerme.setConverter(converter);
            cmbFiltreFerme.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
                if (parcelleService != null) {
                    onRechercher();
                }
            });
        }

        if (cmbFormFerme != null) {
            cmbFormFerme.setItems(fermesFormData);
            cmbFormFerme.setConverter(converter);
        }
    }

    private void configurerSelectionTable() {
        if (tableParcelles == null) {
            return;
        }
        tableParcelles.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            selectedParcelle = newVal;
            remplirFormulaire(newVal);
        });
    }

    private void remplirFormulaire(Parcelle p) {
        effacerMessages();
        if (p == null) {
            if (txtCodeParcelle != null) txtCodeParcelle.clear();
            if (txtNomParcelle != null) txtNomParcelle.clear();
            if (txtSuperficie != null) txtSuperficie.clear();
            if (txtVarieteOrange != null) txtVarieteOrange.clear();
            if (txtNombreArbres != null) txtNombreArbres.clear();
            if (txtAnneePlantation != null) txtAnneePlantation.clear();
            if (cmbStatut != null) cmbStatut.setValue("ACTIVE");
            if (cmbFormFerme != null) cmbFormFerme.getSelectionModel().clearSelection();
            return;
        }

        if (txtCodeParcelle != null) txtCodeParcelle.setText(valOrEmpty(p.getCodeParcelle()));
        if (txtNomParcelle != null) txtNomParcelle.setText(valOrEmpty(p.getNomParcelle()));
        if (txtSuperficie != null) {
            txtSuperficie.setText(p.getSuperficie() != null ? p.getSuperficie().toPlainString() : "");
        }
        if (txtVarieteOrange != null) txtVarieteOrange.setText(valOrEmpty(p.getVarieteOrange()));
        if (txtNombreArbres != null) {
            txtNombreArbres.setText(p.getNombreArbres() != null ? String.valueOf(p.getNombreArbres()) : "");
        }
        if (txtAnneePlantation != null) {
            txtAnneePlantation.setText(p.getAnneePlantation() != null ? String.valueOf(p.getAnneePlantation()) : "");
        }
        if (cmbStatut != null) {
            cmbStatut.setValue(p.getStatut() != null ? p.getStatut() : "ACTIVE");
        }
        if (cmbFormFerme != null && p.getIdFerme() != null) {
            fermesFormData.stream()
                    .filter(f -> Objects.equals(f.getIdFerme(), p.getIdFerme()))
                    .findFirst()
                    .ifPresent(cmbFormFerme::setValue);
        }
    }

    private void appliquerPermissions() {
        boolean isAdmin = (currentRole == Role.ADMINISTRATEUR);
        if (btnNouveau != null) btnNouveau.setDisable(!isAdmin);
        if (btnEnregistrer != null) btnEnregistrer.setDisable(!isAdmin);
        if (btnDesactiver != null) btnDesactiver.setDisable(!isAdmin);

        if (cmbFormFerme != null) cmbFormFerme.setDisable(!isAdmin);
        if (txtCodeParcelle != null) txtCodeParcelle.setDisable(!isAdmin);
        if (txtNomParcelle != null) txtNomParcelle.setDisable(!isAdmin);
        if (txtSuperficie != null) txtSuperficie.setDisable(!isAdmin);
        if (txtVarieteOrange != null) txtVarieteOrange.setDisable(!isAdmin);
        if (txtNombreArbres != null) txtNombreArbres.setDisable(!isAdmin);
        if (txtAnneePlantation != null) txtAnneePlantation.setDisable(!isAdmin);
        if (cmbStatut != null) cmbStatut.setDisable(!isAdmin);

        if (currentRole == Role.RESPONSABLE && currentUserIdFerme != null && cmbFiltreFerme != null) {
            cmbFiltreFerme.setDisable(true);
        }
    }

    @FXML
    public void onAllerFermes() {
        if (onAllerFermes != null) {
            onAllerFermes.run();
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
    public void onNouveau() {
        if (!verifierAdminAction()) {
            return;
        }
        if (tableParcelles != null) {
            tableParcelles.getSelectionModel().clearSelection();
        }
        selectedParcelle = null;
        remplirFormulaire(null);
        if (txtCodeParcelle != null) {
            txtCodeParcelle.requestFocus();
        }
    }

    @FXML
    public void onEnregistrer() {
        if (!verifierAdminAction()) {
            return;
        }
        if (parcelleService == null) {
            afficherErreur("Service Parcelle non initialisé.");
            return;
        }

        Ferme fermeChoisie = cmbFormFerme != null ? cmbFormFerme.getValue() : null;
        Long idFerme = fermeChoisie != null ? fermeChoisie.getIdFerme() : null;
        if (idFerme == null) {
            afficherErreur("Veuillez sélectionner une ferme pour la parcelle.");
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

        Integer nbArbres = parseOptionalInt(txtNombreArbres != null ? txtNombreArbres.getText() : null, "nombre d'arbres");
        if (nbArbres == null && txtNombreArbres != null && !txtNombreArbres.getText().isBlank()) {
            return;
        }

        Integer anneePlantation = parseOptionalInt(txtAnneePlantation != null ? txtAnneePlantation.getText() : null, "année de plantation");
        if (anneePlantation == null && txtAnneePlantation != null && !txtAnneePlantation.getText().isBlank()) {
            return;
        }

        Parcelle cible = new Parcelle();
        if (selectedParcelle != null && selectedParcelle.getIdParcelle() != null) {
            cible.setIdParcelle(selectedParcelle.getIdParcelle());
        }

        cible.setIdFerme(idFerme);
        cible.setCodeParcelle(txtCodeParcelle != null ? txtCodeParcelle.getText().trim() : null);
        cible.setNomParcelle(txtNomParcelle != null ? txtNomParcelle.getText().trim() : null);
        cible.setSuperficie(superficie);
        cible.setVarieteOrange(txtVarieteOrange != null ? txtVarieteOrange.getText().trim() : null);
        cible.setNombreArbres(nbArbres);
        cible.setAnneePlantation(anneePlantation);
        cible.setStatut(cmbStatut != null && cmbStatut.getValue() != null ? cmbStatut.getValue() : "ACTIVE");

        boolean isUpdate = (cible.getIdParcelle() != null);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() {
                if (isUpdate) {
                    invokerMethodeService(parcelleService, new String[]{"modifierParcelle"}, cible, currentRole);
                } else {
                    invokerMethodeService(parcelleService, new String[]{"creerParcelle", "ajouterParcelle"}, cible, currentRole);
                }
                return null;
            }
        };

        executerTask(
                task,
                isUpdate ? "Modification de la parcelle..." : "Création de la parcelle...",
                ignored -> {
                    afficherStatut(isUpdate ? "Parcelle modifiée avec succès." : "Parcelle créée avec succès.");
                    chargerParcelles();
                }
        );
    }

    @FXML
    public void onDesactiver() {
        if (!verifierAdminAction()) {
            return;
        }
        if (parcelleService == null) {
            afficherErreur("Service Parcelle non initialisé.");
            return;
        }
        if (selectedParcelle == null || selectedParcelle.getIdParcelle() == null) {
            afficherErreur("Veuillez sélectionner une parcelle à désactiver.");
            return;
        }

        Long idParcelle = selectedParcelle.getIdParcelle();
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() {
                invokerMethodeService(parcelleService, new String[]{"desactiverParcelle", "supprimerParcelle"}, idParcelle, currentRole);
                return null;
            }
        };

        executerTask(
                task,
                "Désactivation de la parcelle...",
                ignored -> {
                    afficherStatut("Parcelle désactivée.");
                    chargerParcelles();
                }
        );
    }

    @FXML
    public void onRechercher() {
        if (parcelleService == null) {
            return;
        }
        Ferme filtreFerme = cmbFiltreFerme != null ? cmbFiltreFerme.getValue() : null;
        Long idFermeFiltre = filtreFerme != null ? filtreFerme.getIdFerme() : null;
        String motCle = txtRecherche != null ? txtRecherche.getText().trim().toLowerCase() : "";

        Task<List<Parcelle>> task = new Task<>() {
            @Override
            protected List<Parcelle> call() {
                List<Parcelle> toutes = recupererParcellesService(idFermeFiltre, motCle);
                return toutes.stream()
                        .filter(Objects::nonNull)
                        .filter(p -> idFermeFiltre == null || Objects.equals(p.getIdFerme(), idFermeFiltre))
                        .filter(p -> motCle.isEmpty()
                                || containsIgnoreCase(p.getCodeParcelle(), motCle)
                                || containsIgnoreCase(p.getNomParcelle(), motCle)
                                || containsIgnoreCase(p.getVarieteOrange(), motCle)
                                || containsIgnoreCase(p.getStatut(), motCle))
                        .toList();
            }
        };

        executerTask(
                task,
                "Recherche des parcelles...",
                liste -> {
                    parcellesData.setAll(liste);
                    afficherStatut(liste.size() + " parcelle(s) trouvée(s).");
                }
        );
    }

    @FXML
    public void onActualiser() {
        if (txtRecherche != null) {
            txtRecherche.clear();
        }
        if (cmbFiltreFerme != null && currentRole == Role.ADMINISTRATEUR) {
            cmbFiltreFerme.getSelectionModel().clearSelection();
        }
        chargerFermesEtParcelles();
    }

    public void chargerFermesEtParcelles() {
        if (fermeService != null) {
            Task<List<Ferme>> taskFermes = new Task<>() {
                @Override
                protected List<Ferme> call() {
                    return fermeService.consulterFermes(currentRole, currentUserIdFerme);
                }
            };
            taskFermes.setOnSucceeded(e -> {
                List<Ferme> fermes = taskFermes.getValue();
                fermesFormData.setAll(fermes);
                List<Ferme> avecToutes = new ArrayList<>();
                avecToutes.add(null);
                avecToutes.addAll(fermes);
                fermesFiltreData.setAll(avecToutes);
                if (tableParcelles != null) {
                    tableParcelles.refresh();
                }
            });
            taskFermes.setOnFailed(e -> {
                Throwable ex = taskFermes.getException();
                if (ex != null && ex.getMessage() != null) {
                    afficherErreur(ex.getMessage());
                }
            });
            taskRunner.execute(taskFermes);
        }
        chargerParcelles();
    }

    public void chargerParcelles() {
        if (parcelleService == null) {
            return;
        }
        Task<List<Parcelle>> task = new Task<>() {
            @Override
            protected List<Parcelle> call() {
                return recupererParcellesService(null, "");
            }
        };

        executerTask(
                task,
                "Chargement des parcelles...",
                liste -> {
                    parcellesData.setAll(liste);
                    afficherStatut(liste.size() + " parcelle(s) chargée(s).");
                }
        );
    }

    @SuppressWarnings("unchecked")
    private List<Parcelle> recupererParcellesService(Long idFermeFiltre, String motCle) {
        String[] candidats = {
                "rechercherParcelles", "consulterParcelles", "listerParcelles",
                "trouverParcelles", "obtenirParcelles", "getParcelles"
        };
        for (String nom : candidats) {
            for (Method m : parcelleService.getClass().getMethods()) {
                if (m.getName().equals(nom) && List.class.isAssignableFrom(m.getReturnType())) {
                    try {
                        Object res;
                        Class<?>[] params = m.getParameterTypes();
                        if (params.length == 4) {
                            res = m.invoke(parcelleService, idFermeFiltre, motCle, currentRole, currentUserIdFerme);
                        } else if (params.length == 3) {
                            res = m.invoke(parcelleService, idFermeFiltre, currentRole, currentUserIdFerme);
                        } else if (params.length == 2 && params[0] == Role.class) {
                            res = m.invoke(parcelleService, currentRole, currentUserIdFerme);
                        } else if (params.length == 1 && params[0] == Long.class) {
                            res = m.invoke(parcelleService, idFermeFiltre);
                        } else if (params.length == 0) {
                            res = m.invoke(parcelleService);
                        } else {
                            continue;
                        }
                        if (res instanceof List<?> list) {
                            return (List<Parcelle>) list;
                        }
                    } catch (Exception e) {
                        Throwable cause = e.getCause() != null ? e.getCause() : e;
                        if (cause instanceof RuntimeException re) {
                            throw re;
                        }
                        throw new IllegalStateException("Erreur lors de l'appel à " + nom, cause);
                    }
                }
            }
        }
        throw new IllegalStateException("Aucune méthode retournant une List de parcelles trouvée dans ParcelleService.");
    }

    private void invokerMethodeService(Object cible, String[] nomsCandidats, Object arg1, Object arg2) {
        for (String nom : nomsCandidats) {
            for (Method m : cible.getClass().getMethods()) {
                if (m.getName().equals(nom) && m.getParameterCount() == 2) {
                    try {
                        m.invoke(cible, arg1, arg2);
                        return;
                    } catch (Exception e) {
                        Throwable cause = e.getCause() != null ? e.getCause() : e;
                        if (cause instanceof RuntimeException re) {
                            throw re;
                        }
                        throw new IllegalStateException(cause.getMessage(), cause);
                    }
                }
            }
        }
        throw new IllegalStateException("Méthode introuvable dans ParcelleService : " + nomsCandidats[0]);
    }

    private String nomFermeParId(Long idFerme) {
        return fermesFormData.stream()
                .filter(f -> Objects.equals(f.getIdFerme(), idFerme))
                .map(Ferme::getNomFerme)
                .findFirst()
                .orElse("#" + idFerme);
    }

    private boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase().contains(query);
    }

    private Integer parseOptionalInt(String raw, String nomChamp) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            afficherErreur("Le champ " + nomChamp + " doit être un entier valide.");
            return null;
        }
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

    private String valOrEmpty(String s) {
        return s != null ? s : "";
    }

}
