package com.orangia.controller.responsable;

import com.orangia.model.Document;
import com.orangia.model.FichePresence;
import com.orangia.model.Ouvrier;
import com.orangia.model.Presence;
import com.orangia.model.Utilisateur;
import com.orangia.service.DocumentService;
import com.orangia.service.FichePresenceService;
import com.orangia.service.OuvrierService;
import com.orangia.service.PresenceService;
import com.orangia.util.HeuresPointageCell;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PresencesController extends BaseResponsable {
    @FXML private DatePicker date;
    @FXML private TableView<LignePresence> table;
    @FXML private Label etat;
    @FXML private Button enregistrerButton;
    @FXML private Button transmettreButton;
    @FXML private Button importerPresenceButton;
    @FXML private Button voirPhotosButton;
    @FXML private Button toutPresentButton;
    @FXML private Button toutAbsentButton;
    @FXML private Label importEtat;

    private FichePresenceService fiches;
    private PresenceService presences;
    private OuvrierService ouvriers;
    private DocumentService documents;
    private FichePresence fiche;
    private boolean ficheEnregistree;
    private BigDecimal heuresRequises = BigDecimal.valueOf(7);
    private List<PhotoFiche> photosFiche = List.of();

    @FXML private void initialize() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<LignePresence, String> ouvrierColumn = new TableColumn<>("Ouvrier");
        ouvrierColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().libelle()));
        ouvrierColumn.setPrefWidth(260);

        TableColumn<LignePresence, Boolean> presentColumn = new TableColumn<>("Présent ?");
        presentColumn.setCellValueFactory(cell -> cell.getValue().presentProperty());
        presentColumn.setCellFactory(CheckBoxTableCell.forTableColumn(presentColumn));
        presentColumn.setEditable(true);
        presentColumn.setPrefWidth(95);

        TableColumn<LignePresence, String> heuresColumn = new TableColumn<>("Heures travaillées");
        heuresColumn.setCellValueFactory(cell -> cell.getValue().heuresProperty());
        heuresColumn.setCellFactory(HeuresPointageCell.forColumn(
                LignePresence::presentProperty,
                LignePresence::heuresProperty,
                () -> fiche != null && estModifiable(fiche),
                this::onLigneModifiee));
        heuresColumn.setEditable(true);
        heuresColumn.setPrefWidth(135);

        TableColumn<LignePresence, String> statutColumn = new TableColumn<>("Statut horaire");
        statutColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                HeuresPointageCell.formatStatutHoraire(
                        cell.getValue().isPresent(),
                        cell.getValue().heuresNumeriques(),
                        heuresRequises)));
        statutColumn.setPrefWidth(175);

        TableColumn<LignePresence, String> obsColumn = new TableColumn<>("Observation");
        obsColumn.setCellValueFactory(cell -> cell.getValue().observationProperty());
        obsColumn.setCellFactory(HeuresPointageCell.forTextColumn(
                LignePresence::observationProperty,
                () -> fiche != null && estModifiable(fiche),
                "Note éventuelle…",
                this::onLigneModifiee));
        obsColumn.setEditable(true);
        obsColumn.setPrefWidth(190);

        table.getColumns().setAll(ouvrierColumn, presentColumn, heuresColumn, statutColumn, obsColumn);
        table.setEditable(true);
        enregistrerButton.setDisable(true);
        transmettreButton.setDisable(true);
        importerPresenceButton.setDisable(true);
        if (voirPhotosButton != null) voirPhotosButton.setDisable(true);
        if (toutPresentButton != null) toutPresentButton.setDisable(true);
        if (toutAbsentButton != null) toutAbsentButton.setDisable(true);
    }

    public void init(FichePresenceService fiches, PresenceService presences, OuvrierService ouvriers,
                     DocumentService documents, Utilisateur acteur) {
        this.fiches = Objects.requireNonNull(fiches);
        this.presences = Objects.requireNonNull(presences);
        this.ouvriers = Objects.requireNonNull(ouvriers);
        this.documents = Objects.requireNonNull(documents);
        this.acteur = acteur;
        this.heuresRequises = presences.heuresRequisesJour();
    }

    @FXML private void preparer() {
        LocalDate dateFiche = date.getValue();
        if (dateFiche == null) { erreur("Sélectionnez une date."); return; }
        if (dateFiche.isAfter(LocalDate.now())) { erreur("La date de présence ne peut pas être dans le futur."); return; }
        executerEnArrierePlan(() -> {
            BigDecimal req = presences.heuresRequisesJour();
            FichePresence ficheChargee = fiches.creerOuRecupererFiche(acteur.getIdFerme(), dateFiche, acteur);
            List<Ouvrier> listeOuvriers = ouvriers.listerAffectesActifsParFermeEtDate(acteur, dateFiche);
            List<Presence> existantes = presences.listerParFiche(ficheChargee.getIdFiche());
            List<PhotoFiche> photos = chargerPhotosFiche(ficheChargee.getIdFiche());
            return new FicheChargee(ficheChargee, listeOuvriers, existantes, req, photos);
        }, this::afficher);
    }

    @FXML private void toutPresent() {
        if (!verifierFicheModifiable()) return;
        String defaut = heuresRequises.stripTrailingZeros().toPlainString();
        for (LignePresence ligne : table.getItems()) {
            ligne.presentProperty().set(true);
            if (ligne.heuresNumeriques().signum() <= 0) {
                ligne.heuresProperty().set(defaut);
            }
        }
        onLigneModifiee();
    }

    @FXML private void toutAbsent() {
        if (!verifierFicheModifiable()) return;
        for (LignePresence ligne : table.getItems()) {
            ligne.presentProperty().set(false);
            ligne.heuresProperty().set("0");
        }
        onLigneModifiee();
    }

    @FXML private void enregistrer() {
        if (!verifierFicheModifiable()) return;
        if (table.getItems().isEmpty()) { erreur("Aucun ouvrier actif n'est affecté à cette ferme à cette date."); return; }
        for (LignePresence ligne : table.getItems()) {
            if (ligne.isPresent()) {
                BigDecimal h = ligne.heuresNumeriques();
                if (h == null || h.compareTo(BigDecimal.ZERO) <= 0 || h.compareTo(BigDecimal.valueOf(24)) > 0) {
                    erreur("Heures invalides pour " + ligne.libelle() + " (doivent être entre 0.25 et 24h).");
                    return;
                }
            }
        }
        Long ficheId = fiche.getIdFiche();
        LocalDate dateFiche = fiche.getDateFiche();
        List<Presence> saisies = table.getItems().stream().map(ligne -> {
            Presence presence = ligne.presenceExistante() == null ? new Presence() : ligne.presenceExistante();
            presence.setIdFiche(ficheId);
            presence.setIdOuvrier(ligne.ouvrier().getIdOuvrier());
            presence.setDatePresence(dateFiche);
            boolean estPresent = ligne.isPresent();
            presence.setStatutPresence(estPresent ? "PRESENT" : "ABSENT");
            BigDecimal h = estPresent ? ligne.heuresNumeriques() : BigDecimal.ZERO;
            presence.setHeuresTravaillees(h);
            presence.setHoraireComplet(estPresent && h.compareTo(heuresRequises) >= 0);
            String obs = ligne.observationProperty().get();
            presence.setObservation(obs == null || obs.isBlank() ? null : obs.trim());
            return presence;
        }).toList();
        Utilisateur responsable = acteur;
        executerEnArrierePlan(() -> {
            presences.enregistrerPresencesFiche(saisies, responsable);
            return presences.listerParFiche(ficheId);
        }, resultat -> {
            ficheEnregistree = true;
            transmettreButton.setDisable(false);
            long nbPresents = resultat.stream().filter(p -> !"ABSENT".equalsIgnoreCase(p.getStatutPresence())).count();
            etat.setText("Fiche enregistrée · " + nbPresents + "/" + resultat.size() + " présent(s) · " + fiche.getStatut());
        });
    }

    @FXML private void importerPresence() {
        if (fiche == null || !estModifiable(fiche)) {
            erreur("Préparez une fiche journalière modifiable avant d'importer une image.");
            return;
        }
        FileChooser choix = new FileChooser();
        choix.setTitle("Importer une image de présence");
        choix.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Images de présence (PNG, JPG)", "*.png", "*.jpg", "*.jpeg"));
        Window fenetre = importerPresenceButton.getScene() == null
                ? null : importerPresenceButton.getScene().getWindow();
        File fichier = choix.showOpenDialog(fenetre);
        if (fichier == null) return;

        Long utilisateurId = acteur.getIdUtilisateur();
        Long ficheId = fiche.getIdFiche();
        importerPresenceButton.setDisable(true);
        if (importEtat != null) importEtat.setText("Import de l'image en cours…");
        taskRunner.submit(() -> {
            Document doc = documents.attachDocument(utilisateurId, fichier.toPath(),
                    "Image de présence", "FICHE_PRESENCE", ficheId);
            List<PhotoFiche> photos = chargerPhotosFiche(ficheId);
            return new UploadResult(doc, photos);
        }, res -> {
            photosFiche = res.photos();
            mettreAJourBoutonPhotos();
            if (importEtat != null) importEtat.setText("Image importée : " + res.document().getNomFichier());
            importerPresenceButton.setDisable(fiche == null || !estModifiable(fiche));
        }, erreur -> {
            importerPresenceButton.setDisable(fiche == null || !estModifiable(fiche));
            if (importEtat != null) importEtat.setText("");
            new Alert(Alert.AlertType.ERROR, erreur == null || erreur.getMessage() == null
                    ? "Impossible d'importer l'image de présence." : erreur.getMessage()).showAndWait();
        });
    }

    @FXML private void voirPhotos() {
        if (photosFiche.isEmpty()) {
            new Alert(Alert.AlertType.INFORMATION, "Aucune photo importée pour cette fiche.").showAndWait();
            return;
        }
        ImageView image = new ImageView();
        image.setPreserveRatio(true);
        image.setFitWidth(620);
        ComboBox<PhotoFiche> choix = new ComboBox<>(FXCollections.observableArrayList(photosFiche));
        choix.setMaxWidth(Double.MAX_VALUE);
        Label info = new Label();
        choix.valueProperty().addListener((obs, oldV, photo) -> {
            if (photo == null) return;
            try {
                image.setImage(new Image(photo.chemin().toUri().toString(), false));
                info.setText(photo.nom());
            } catch (RuntimeException e) {
                image.setImage(null);
                info.setText("Impossible d'afficher l'image.");
            }
        });
        choix.getSelectionModel().selectFirst();
        ScrollPane scroll = new ScrollPane(image);
        scroll.setFitToWidth(true);
        scroll.setPrefSize(650, 420);
        VBox box = new VBox(10, choix, scroll, info);
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Photos de présence · " + Objects.toString(fiche.getDateFiche(), ""));
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    @FXML private void transmettre() {
        if (!ficheEnregistree) { erreur("Enregistrez la fiche avant de la transmettre au RH."); return; }
        Long idFiche = fiche.getIdFiche();
        Utilisateur responsable = acteur;
        executerEnArrierePlan(() -> {
            fiches.transmettreFiche(idFiche, responsable);
            return fiches.listerParFerme(responsable.getIdFerme(), responsable);
        }, ignored -> verrouiller("Fiche transmise au RH · verrouillée"));
    }

    private void afficher(FicheChargee chargee) {
        heuresRequises = chargee.heuresRequises();
        fiche = chargee.fiche();
        photosFiche = chargee.photos();
        mettreAJourBoutonPhotos();

        Map<Long, Presence> parOuvrier = new HashMap<>();
        chargee.presences().forEach(p -> parOuvrier.put(p.getIdOuvrier(), p));
        List<LignePresence> lignes = chargee.ouvriers().stream().map(o -> {
            Presence existante = parOuvrier.get(o.getIdOuvrier());
            boolean present = existante == null || !"ABSENT".equalsIgnoreCase(existante.getStatutPresence());
            BigDecimal h = existante != null && existante.getHeuresTravaillees() != null
                    ? existante.getHeuresTravaillees()
                    : (present ? heuresRequises : BigDecimal.ZERO);
            String obs = existante != null && existante.getObservation() != null ? existante.getObservation() : "";
            LignePresence ligne = new LignePresence(o, existante, present, h, obs);
            ligne.presentProperty().addListener((observable, avant, apres) -> {
                if (apres && ligne.heuresNumeriques().signum() <= 0) {
                    ligne.heuresProperty().set(heuresRequises.stripTrailingZeros().toPlainString());
                } else if (!apres) {
                    ligne.heuresProperty().set("0");
                }
                onLigneModifiee();
            });
            return ligne;
        }).toList();
        table.getItems().setAll(lignes);
        boolean modifiable = estModifiable(fiche);
        boolean complet = !lignes.isEmpty() && lignes.stream().allMatch(l -> l.presenceExistante() != null);
        ficheEnregistree = complet;
        table.setEditable(modifiable);
        enregistrerButton.setDisable(!modifiable);
        importerPresenceButton.setDisable(!modifiable);
        if (toutPresentButton != null) toutPresentButton.setDisable(!modifiable);
        if (toutAbsentButton != null) toutAbsentButton.setDisable(!modifiable);
        transmettreButton.setDisable(!modifiable || !complet || lignes.isEmpty());
        if (modifiable) {
            etat.setText(fiche.getStatut() + " · cochez Présent, ajustez les heures si < "
                    + heuresRequises.stripTrailingZeros().toPlainString() + "h puis enregistrez");
        } else {
            verrouiller("Fiche " + fiche.getStatut() + " · consultation seule");
        }
    }

    private void onLigneModifiee() {
        ficheEnregistree = false;
        transmettreButton.setDisable(true);
        table.refresh();
    }

    private List<PhotoFiche> chargerPhotosFiche(Long idFiche) {
        if (documents == null || idFiche == null || acteur == null) return List.of();
        return documents.getDocumentsForEntity(acteur.getIdUtilisateur(), "FICHE_PRESENCE", idFiche)
                .stream()
                .map(doc -> {
                    try {
                        Path p = documents.getDocumentPath(acteur.getIdUtilisateur(), doc.getIdDocument()).orElse(null);
                        return p == null ? null : new PhotoFiche(doc.getNomFichier(), p);
                    } catch (RuntimeException e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();
    }

    private void mettreAJourBoutonPhotos() {
        if (voirPhotosButton != null) {
            voirPhotosButton.setText("Voir photo (" + photosFiche.size() + ")");
            voirPhotosButton.setDisable(photosFiche.isEmpty());
        }
        if (importEtat != null) {
            importEtat.setText(photosFiche.isEmpty()
                    ? "Aucune photo jointe pour le moment."
                    : photosFiche.size() + " photo(s) jointe(s) à cette fiche.");
        }
    }

    private boolean verifierFicheModifiable() {
        if (fiche == null) { erreur("Préparez d'abord la fiche."); return false; }
        if (!estModifiable(fiche)) { erreur("Cette fiche est verrouillée après transmission au RH."); return false; }
        return true;
    }

    private static boolean estModifiable(FichePresence fiche) {
        return "BROUILLON".equalsIgnoreCase(fiche.getStatut())
                || "RETOURNEE".equalsIgnoreCase(fiche.getStatut())
                || "A_CORRIGER".equalsIgnoreCase(fiche.getStatut());
    }

    private void verrouiller(String message) {
        table.setEditable(false);
        enregistrerButton.setDisable(true);
        importerPresenceButton.setDisable(true);
        transmettreButton.setDisable(true);
        if (toutPresentButton != null) toutPresentButton.setDisable(true);
        if (toutAbsentButton != null) toutAbsentButton.setDisable(true);
        etat.setText(message);
    }

    private void erreur(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }

    private record PhotoFiche(String nom, Path chemin) {
        @Override public String toString() { return nom; }
    }

    private record UploadResult(Document document, List<PhotoFiche> photos) {}

    private record FicheChargee(FichePresence fiche, List<Ouvrier> ouvriers, List<Presence> presences,
                                BigDecimal heuresRequises, List<PhotoFiche> photos) {}

    public static final class LignePresence {
        private final Ouvrier ouvrier;
        private final Presence presenceExistante;
        private final BooleanProperty present;
        private final StringProperty heures;
        private final StringProperty observation;

        private LignePresence(Ouvrier ouvrier, Presence presenceExistante, boolean present,
                              BigDecimal heures, String observation) {
            this.ouvrier = ouvrier;
            this.presenceExistante = presenceExistante;
            this.present = new SimpleBooleanProperty(present);
            this.heures = new SimpleStringProperty(heures == null ? "0" : heures.stripTrailingZeros().toPlainString());
            this.observation = new SimpleStringProperty(observation == null ? "" : observation);
        }

        public Ouvrier ouvrier() { return ouvrier; }
        public Presence presenceExistante() { return presenceExistante; }
        public BooleanProperty presentProperty() { return present; }
        public StringProperty heuresProperty() { return heures; }
        public StringProperty observationProperty() { return observation; }
        public boolean isPresent() { return present.get(); }

        public BigDecimal heuresNumeriques() {
            if (!present.get()) return BigDecimal.ZERO;
            BigDecimal parsed = HeuresPointageCell.parseHeures(heures.get());
            return parsed == null ? BigDecimal.ZERO : parsed;
        }

        public String libelle() {
            String nom = ((ouvrier.getPrenom() == null ? "" : ouvrier.getPrenom() + " ")
                    + (ouvrier.getNom() == null ? "" : ouvrier.getNom())).trim();
            return nom + " · " + (ouvrier.getPoste() == null ? "Poste non précisé" : ouvrier.getPoste());
        }
    }
}
