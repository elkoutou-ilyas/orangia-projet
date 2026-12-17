package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.nio.file.Path;
import java.util.*;

public class ValidationPresencesController extends BaseRH {
    @FXML private TableView<FichePresence> table;
    @FXML private ListView<String> lignes;
    @FXML private TextField commentaire;
    @FXML private ComboBox<Ferme> fermeFiltre;
    @FXML private Button voirPhotoButton, validerButton, retournerButton;
    private FichePresenceService fiches;
    private PresenceService presences;
    private FermeService fermes;
    private DocumentService documents;
    private Map<Long, Ferme> fermesParId = Map.of();

    @FXML private void initialize() {
        col(table, "Fiche", FichePresence::getIdFiche);
        col(table, "Ferme", f -> {
            Ferme ferme = f == null ? null : fermesParId.get(f.getIdFerme());
            return ferme == null ? (f == null ? "" : Objects.toString(f.getIdFerme(), "")) : ferme.getNomFerme();
        });
        col(table, "Date", FichePresence::getDateFiche);
        col(table, "Statut", FichePresence::getStatut);
        col(table, "Observation", FichePresence::getObservation);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        TableColumn<FichePresence, ?> ficheColonne = table.getColumns().get(0);
        TableColumn<FichePresence, ?> fermeColonne = table.getColumns().get(1);
        TableColumn<FichePresence, ?> dateColonne = table.getColumns().get(2);
        TableColumn<FichePresence, ?> statutColonne = table.getColumns().get(3);
        TableColumn<FichePresence, ?> observationColonne = table.getColumns().get(4);
        ficheColonne.setMinWidth(85); ficheColonne.setPrefWidth(110);
        fermeColonne.setMinWidth(150); fermeColonne.setPrefWidth(270);
        dateColonne.setMinWidth(130); dateColonne.setPrefWidth(165);
        statutColonne.setMinWidth(125); statutColonne.setPrefWidth(170);
        observationColonne.setMinWidth(180); observationColonne.setPrefWidth(360);
        table.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> {
            lignes.getItems().clear();
            voirPhotoButton.setDisable(f == null);
            boolean transmise = f != null && "TRANSMISE".equalsIgnoreCase(f.getStatut());
            validerButton.setDisable(!transmise);
            retournerButton.setDisable(!transmise);
            if (f != null) chargerLignes(f.getIdFiche());
        });
    }
    public void init(FichePresenceService f, PresenceService p, FermeService fermes,
                     DocumentService documents, Utilisateur u) {
        fiches = f; presences = p; this.fermes = fermes; this.documents = documents; acteur = u;
        executerEnArrierePlan(() -> {
            List<Ferme> disponibles = fermes.consulterFermes(Role.RH, null);
            List<FichePresence> feuilles = fiches.listerToutes(acteur);
            return new ChargementInitial(disponibles, feuilles);
        }, resultat -> {
            Map<Long, Ferme> map = new HashMap<>();
            resultat.fermes().forEach(ferme -> map.put(ferme.getIdFerme(), ferme));
            fermesParId = Map.copyOf(map);
            fermeFiltre.setItems(FXCollections.observableArrayList(resultat.fermes()));
            table.refresh();
            table.getItems().setAll(resultat.fiches());
        });
    }
    @FXML private void filtrer() {
        Ferme selection = fermeFiltre.getValue();
        executerEnArrierePlan(() -> fiches.listerToutes(acteur).stream()
                        .filter(f -> selection == null || Objects.equals(f.getIdFerme(), selection.getIdFerme()))
                        .toList(), resultat -> {
                    table.getItems().setAll(resultat);
                    lignes.getItems().clear();
                });
    }
    @FXML private void valider() {
        Long id;
        try { id = transmise().getIdFiche(); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Présences", e.getMessage()); return; }
        executerEnArrierePlan(() -> { fiches.validerFiche(id, acteur); return fiches.listerToutes(acteur); },
                resultat -> appliquerFiltre(resultat));
    }
    @FXML private void retourner() {
        Long id; String note;
        try {
            if (texte(commentaire).isEmpty()) throw new IllegalStateException("Le commentaire RH est obligatoire.");
            id = transmise().getIdFiche(); note = texte(commentaire);
        } catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Présences", e.getMessage()); return; }
        executerEnArrierePlan(() -> { fiches.rejeterFiche(id, note, acteur); return fiches.listerToutes(acteur); },
                resultat -> appliquerFiltre(resultat));
    }
    @FXML private void voirPhoto() {
        FichePresence fiche;
        try { fiche = selection(table); }
        catch (RuntimeException e) { com.orangia.util.AlertUtil.showError("Présences", e.getMessage()); return; }
        Long idFiche = fiche.getIdFiche();
        Long idUtilisateur = acteur.getIdUtilisateur();
        executerEnArrierePlan(() -> {
            List<PhotoFiche> photos = documents.getDocumentsForEntity(idUtilisateur, "FICHE_PRESENCE", idFiche)
                    .stream().map(doc -> {
                        try { return new PhotoFiche(doc.getNomFichier(), documents.getDocumentPath(idUtilisateur,
                                doc.getIdDocument()).orElse(null)); }
                        catch (RuntimeException e) { return new PhotoFiche(doc.getNomFichier(), null); }
                    }).filter(photo -> photo.chemin() != null).toList();
            List<String> presencesFiche = presences.listerParFiche(idFiche).stream()
                    .map(p -> "Ouvrier " + p.getIdOuvrier() + " · " + p.getStatutPresence()
                            + (p.getHeureArrivee() == null ? "" : " · arrivée " + p.getHeureArrivee())
                            + (p.getHeureDepart() == null ? "" : " · départ " + p.getHeureDepart()))
                    .toList();
            return new DonneesPhoto(photos, presencesFiche);
        }, resultat -> afficherPhoto(fiche, resultat));
    }
    private FichePresence transmise() {
        FichePresence f = selection(table);
        if (!"TRANSMISE".equalsIgnoreCase(f.getStatut())) throw new IllegalStateException("Seule une fiche TRANSMISE peut être traitée.");
        return f;
    }
    private void appliquerFiltre(List<FichePresence> resultat) {
        Ferme selection = fermeFiltre.getValue();
        table.getItems().setAll(resultat.stream()
                .filter(f -> selection == null || Objects.equals(f.getIdFerme(), selection.getIdFerme()))
                .toList());
    }
    private void chargerLignes(Long idFiche) {
        executerEnArrierePlan(() -> presences.listerParFiche(idFiche), resultat ->
                lignes.getItems().setAll(resultat.stream().map(p -> "Présence " + p.getIdPresence()
                        + " | Ouvrier " + p.getIdOuvrier() + " : " + p.getStatutPresence()).toList()));
    }

    private void afficherPhoto(FichePresence fiche, DonneesPhoto donnees) {
        ImageView image = new ImageView();
        image.setPreserveRatio(true);
        image.setFitWidth(520);
        image.setFitHeight(360);
        Label etatImage = new Label(donnees.photos().isEmpty()
                ? "Aucune photo n’est jointe à cette fiche." : "Sélectionnez une photo à consulter.");
        ComboBox<PhotoFiche> choixPhoto = new ComboBox<>(FXCollections.observableArrayList(donnees.photos()));
        choixPhoto.setPromptText("Photos envoyées par le Responsable");
        choixPhoto.setMaxWidth(Double.MAX_VALUE);
        choixPhoto.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(PhotoFiche item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.nom());
            }
        });
        choixPhoto.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(PhotoFiche item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.nom());
            }
        });
        choixPhoto.valueProperty().addListener((obs, avant, photo) -> {
            if (photo == null) return;
            try {
                image.setImage(new Image(photo.chemin().toUri().toString(), false));
                etatImage.setText(photo.nom());
            } catch (RuntimeException e) {
                image.setImage(null);
                etatImage.setText("Impossible d’afficher cette photo.");
            }
        });
        if (!donnees.photos().isEmpty()) choixPhoto.getSelectionModel().selectFirst();

        ListView<String> listePresences = new ListView<>(FXCollections.observableArrayList(donnees.presences()));
        listePresences.setPlaceholder(new Label("Aucune présence enregistrée pour cette fiche."));
        VBox panneauImage = new VBox(8, choixPhoto, image, etatImage);
        panneauImage.setPrefWidth(540);
        VBox panneauPresences = new VBox(8, new Label("Liste des présences de la ferme"), listePresences);
        panneauPresences.setPrefWidth(360);
        HBox contenu = new HBox(14, panneauImage, panneauPresences);
        contenu.setPrefSize(930, 440);
        Dialog<Void> dialogue = new Dialog<>();
        dialogue.setTitle("Présence transmise · Ferme " + Objects.toString(fiche.getIdFerme(), ""));
        Ferme ferme = fermesParId.get(fiche.getIdFerme());
        dialogue.setHeaderText((ferme == null ? "Ferme " + fiche.getIdFerme() : ferme.getNomFerme())
                + " · " + Objects.toString(fiche.getDateFiche(), ""));
        dialogue.getDialogPane().setContent(contenu);
        dialogue.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        dialogue.showAndWait();
    }

    private record ChargementInitial(List<Ferme> fermes, List<FichePresence> fiches) { }
    private record PhotoFiche(String nom, Path chemin) {
        @Override public String toString() { return nom; }
    }
    private record DonneesPhoto(List<PhotoFiche> photos, List<String> presences) { }
}
