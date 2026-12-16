package com.orangia.controller.responsable;

import com.orangia.model.FichePresence;
import com.orangia.model.Ouvrier;
import com.orangia.model.Presence;
import com.orangia.model.Utilisateur;
import com.orangia.service.FichePresenceService;
import com.orangia.service.DocumentService;
import com.orangia.service.OuvrierService;
import com.orangia.service.PresenceService;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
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
    @FXML private Label importEtat;

    private FichePresenceService fiches;
    private PresenceService presences;
    private OuvrierService ouvriers;
    private DocumentService documents;
    private FichePresence fiche;
    private boolean ficheEnregistree;

    @FXML private void initialize() {
        TableColumn<LignePresence, String> ouvrierColumn = new TableColumn<>("Ouvrier");
        ouvrierColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().libelle()));
        ouvrierColumn.setPrefWidth(380);
        TableColumn<LignePresence, Boolean> absenceColumn = new TableColumn<>("Absence");
        absenceColumn.setCellValueFactory(cell -> cell.getValue().absenceProperty());
        absenceColumn.setCellFactory(CheckBoxTableCell.forTableColumn(absenceColumn));
        absenceColumn.setEditable(true);
        absenceColumn.setPrefWidth(120);
        table.getColumns().setAll(ouvrierColumn, absenceColumn);
        table.setEditable(true);
        enregistrerButton.setDisable(true);
        transmettreButton.setDisable(true);
        importerPresenceButton.setDisable(true);
    }

    public void init(FichePresenceService fiches, PresenceService presences, OuvrierService ouvriers,
                     DocumentService documents, Utilisateur acteur) {
        this.fiches = Objects.requireNonNull(fiches);
        this.presences = Objects.requireNonNull(presences);
        this.ouvriers = Objects.requireNonNull(ouvriers);
        this.documents = Objects.requireNonNull(documents);
        this.acteur = acteur;
    }

    @FXML private void preparer() {
        LocalDate dateFiche = date.getValue();
        if (dateFiche == null) { erreur("Sélectionnez une date."); return; }
        if (dateFiche.isAfter(LocalDate.now())) { erreur("La date de présence ne peut pas être dans le futur."); return; }
        executerEnArrierePlan(() -> {
            FichePresence ficheChargee = fiches.creerOuRecupererFiche(acteur.getIdFerme(), dateFiche, acteur);
            List<Ouvrier> listeOuvriers = ouvriers.listerAffectesActifsParFermeEtDate(acteur, dateFiche);
            List<Presence> existantes = presences.listerParFiche(ficheChargee.getIdFiche());
            return new FicheChargee(ficheChargee, listeOuvriers, existantes);
        }, chargee -> afficher(chargee));
    }

    @FXML private void enregistrer() {
        if (!verifierFicheModifiable()) return;
        if (table.getItems().isEmpty()) { erreur("Aucun ouvrier actif n'est affecté à cette ferme à cette date."); return; }
        Long ficheId = fiche.getIdFiche();
        LocalDate dateFiche = fiche.getDateFiche();
        List<Presence> saisies = table.getItems().stream().map(ligne -> {
            Presence presence = ligne.presenceExistante() == null ? new Presence() : ligne.presenceExistante();
            presence.setIdFiche(ficheId);
            presence.setIdOuvrier(ligne.ouvrier().getIdOuvrier());
            presence.setDatePresence(dateFiche);
            presence.setStatutPresence(ligne.isAbsent() ? "ABSENT" : "PRESENT");
            return presence;
        }).toList();
        Utilisateur responsable = acteur;
        executerEnArrierePlan(() -> {
            presences.enregistrerPresencesFiche(saisies, responsable);
            return presences.listerParFiche(ficheId);
        }, resultat -> {
            ficheEnregistree = true;
            transmettreButton.setDisable(false);
            etat.setText("Fiche enregistrée · " + resultat.size() + " ouvrier(s) · BROUILLON");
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
        if (importEtat != null) importEtat.setText("Import de l’image en cours…");
        taskRunner.submit(() -> documents.attachDocument(utilisateurId, fichier.toPath(),
                "Image de présence", "FICHE_PRESENCE", ficheId), document -> {
            if (importEtat != null) importEtat.setText("Image importée : " + document.getNomFichier());
            importerPresenceButton.setDisable(fiche == null || !estModifiable(fiche));
        }, erreur -> {
            importerPresenceButton.setDisable(fiche == null || !estModifiable(fiche));
            if (importEtat != null) importEtat.setText("");
            new Alert(Alert.AlertType.ERROR, erreur == null || erreur.getMessage() == null
                    ? "Impossible d’importer l’image de présence." : erreur.getMessage()).showAndWait();
        });
    }

    @FXML private void transmettre() {
        if (!ficheEnregistree) { erreur("Enregistrez la fiche avant de la transmettre au RH."); return; }
        Long idFiche = fiche.getIdFiche();
        Utilisateur responsable = acteur;
        executerEnArrierePlan(() -> {
            fiches.transmettreFiche(idFiche, responsable);
            return fiches.listerParFerme(responsable.getIdFerme(), responsable);
        }, ignored -> {
            verrouiller("Fiche transmise au RH · verrouillée");
        });
    }

    private void afficher(FicheChargee chargee) {
        fiche = chargee.fiche();
        Map<Long, Presence> parOuvrier = new HashMap<>();
        chargee.presences().forEach(p -> parOuvrier.put(p.getIdOuvrier(), p));
        List<LignePresence> lignes = chargee.ouvriers().stream().map(o -> {
            Presence existante = parOuvrier.get(o.getIdOuvrier());
            LignePresence ligne = new LignePresence(o, existante,
                    existante != null && "ABSENT".equalsIgnoreCase(existante.getStatutPresence()));
            ligne.absenceProperty().addListener((observable, avant, apres) -> {
                ficheEnregistree = false;
                transmettreButton.setDisable(true);
            });
            return ligne;
        }).toList();
        table.getItems().setAll(lignes);
        boolean brouillon = estModifiable(fiche);
        boolean complet = lignes.stream().allMatch(l -> l.presenceExistante() != null);
        ficheEnregistree = complet;
        table.setEditable(brouillon);
        enregistrerButton.setDisable(!brouillon);
        importerPresenceButton.setDisable(!brouillon);
        transmettreButton.setDisable(!brouillon || !complet || lignes.isEmpty());
        if (brouillon) etat.setText("Brouillon · cochez les absences puis enregistrez la fiche");
        else verrouiller("Fiche " + fiche.getStatut() + " · consultation seule");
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
        etat.setText(message);
    }

    private void erreur(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }

    private record FicheChargee(FichePresence fiche, List<Ouvrier> ouvriers, List<Presence> presences) { }

    private record LignePresence(Ouvrier ouvrier, Presence presenceExistante, BooleanProperty absence) {
        private LignePresence(Ouvrier ouvrier, Presence presenceExistante, boolean absent) {
            this(ouvrier, presenceExistante, new SimpleBooleanProperty(absent));
        }
        private String libelle() {
            String nom = ((ouvrier.getPrenom() == null ? "" : ouvrier.getPrenom() + " ")
                    + (ouvrier.getNom() == null ? "" : ouvrier.getNom())).trim();
            return nom + " · " + (ouvrier.getPoste() == null ? "Poste non précisé" : ouvrier.getPoste());
        }
        private boolean isAbsent() { return absence.get(); }
        private BooleanProperty absenceProperty() { return absence; }
    }
}
