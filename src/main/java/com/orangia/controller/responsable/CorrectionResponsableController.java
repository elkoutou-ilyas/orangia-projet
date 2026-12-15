package com.orangia.controller.responsable;

import com.orangia.model.DemandeCorrection;
import com.orangia.model.Presence;
import com.orangia.model.Utilisateur;
import com.orangia.service.CorrectionService;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.collections.FXCollections;
import javafx.beans.property.SimpleStringProperty;

import java.time.LocalTime;
import java.util.List;

public class CorrectionResponsableController extends BaseResponsable {
    private record StatutOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }

    @FXML private TableView<Presence> presences;
    @FXML private TableView<DemandeCorrection> demandes;
    @FXML private ComboBox<StatutOption> statutDemande;
    @FXML private TextField heureArrivee;
    @FXML private TextField heureDepart;
    @FXML private TextField motif;
    @FXML private TextField description;
    @FXML private Label resultat;
    private CorrectionService service;

    @FXML private void initialize() {
        addColumn(presences, "Date", p -> p.getDatePresence() == null ? "" : p.getDatePresence().toString());
        addColumn(presences, "Ouvrier", p -> String.valueOf(p.getIdOuvrier()));
        addColumn(presences, "Statut actuel", Presence::getStatutPresence);
        addColumn(demandes, "Demande", d -> String.valueOf(d.getIdDemandeCorrection()));
        addColumn(demandes, "Présence", d -> String.valueOf(d.getIdPresence()));
        addColumn(demandes, "Statut demandé", DemandeCorrection::getStatutPresenceDemande);
        addColumn(demandes, "Motif", DemandeCorrection::getMotif);
        addColumn(demandes, "Statut RH", DemandeCorrection::getStatut);
        statutDemande.setItems(FXCollections.observableArrayList(
                new StatutOption("Présent", "PRESENT"),
                new StatutOption("Absent", "ABSENT"),
                new StatutOption("En retard", "RETARD"),
                new StatutOption("Journée partielle", "PARTIEL"),
                new StatutOption("Congé", "CONGE")));
        statutDemande.getSelectionModel().selectFirst();
    }

    public void init(CorrectionService service, Utilisateur acteur) {
        this.service = service;
        this.acteur = acteur;
        if (service != null && acteur != null)
            executerEnArrierePlan(() -> new Donnees(service.listerPresencesResponsable(acteur),
                    service.listerMesDemandes(acteur)), this::afficher);
    }

    @FXML private void soumettre() {
        if (service == null || acteur == null) { erreur("Contexte de correction non initialisé."); return; }
        Presence presence = presences.getSelectionModel().getSelectedItem();
        if (presence == null) { erreur("Sélectionnez la présence à corriger."); return; }
        DemandeCorrection demande = new DemandeCorrection();
        demande.setIdPresence(presence.getIdPresence());
        demande.setDemandePar(acteur.getIdUtilisateur());
        demande.setMotif(valeur(motif));
        demande.setDescription(valeur(description));
        StatutOption statut = statutDemande.getValue();
        if (statut == null) { erreur("Sélectionnez le nouveau statut demandé."); return; }
        demande.setStatutPresenceDemande(statut.valeurBase());
        try {
            demande.setHeureArriveeDemandee(heure(heureArrivee));
            demande.setHeureDepartDemandee(heure(heureDepart));
        } catch (RuntimeException e) { erreur(e.getMessage()); return; }
        executerEnArrierePlan(() -> {
            service.soumettreDemande(demande, acteur);
            return new Donnees(service.listerPresencesResponsable(acteur), service.listerMesDemandes(acteur));
        }, donnees -> {
            afficher(donnees);
            motif.clear(); description.clear(); heureArrivee.clear(); heureDepart.clear();
            resultat.setText("Demande transmise au service RH.");
        });
    }

    private void afficher(Donnees donnees) {
        presences.getItems().setAll(donnees.presences());
        demandes.getItems().setAll(donnees.demandes());
    }

    private static <T> void addColumn(TableView<T> table, String titre,
                                      java.util.function.Function<T, ?> getter) {
        TableColumn<T, String> colonne = new TableColumn<>(titre);
        colonne.setCellValueFactory(cell -> new SimpleStringProperty(
                java.util.Objects.toString(getter.apply(cell.getValue()), "")));
        colonne.setPrefWidth(150);
        table.getColumns().add(colonne);
    }

    private static String valeur(TextField field) { return field.getText() == null ? "" : field.getText().trim(); }
    private static LocalTime heure(TextField field) {
        String texte = valeur(field);
        if (texte.isEmpty()) return null;
        try { return LocalTime.parse(texte); }
        catch (RuntimeException e) { throw new IllegalArgumentException("Utilisez le format horaire HH:mm."); }
    }
    private void erreur(String message) { com.orangia.util.AlertUtil.showError("Correction", message); }
    private record Donnees(List<Presence> presences, List<DemandeCorrection> demandes) { }
}
