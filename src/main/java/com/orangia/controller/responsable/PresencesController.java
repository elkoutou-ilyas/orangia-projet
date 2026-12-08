package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
public class PresencesController extends BaseResponsable {
    @FXML private DatePicker date;
    @FXML private TextField ouvrier, statut;
    @FXML private ListView<String> liste;
    private FichePresenceService fiches;
    private PresenceService presences;
    private FichePresence fiche;
    public void init(FichePresenceService f, PresenceService p, Utilisateur u) { fiches = f; presences = p; acteur = u; }
    @FXML private void preparer() {
        executer(() -> {
            fiche = null;
            fiche = fiches.creerOuRecupererFiche(acteur.getIdFerme(), date.getValue(), acteur.getIdUtilisateur());
            afficher();
        });
    }
    @FXML private void ajouter() {
        executer(() -> {
            exiger();
            Presence p = new Presence();
            p.setIdFiche(fiche.getIdFiche());
            p.setIdOuvrier(id(ouvrier));
            p.setDatePresence(fiche.getDateFiche());
            p.setStatutPresence(statut.getText().trim().toUpperCase());
            presences.enregistrerPresence(p);
            afficher();
        });
    }
    @FXML private void transmettre() {
        executer(() -> { exiger(); fiches.transmettreFiche(fiche.getIdFiche(), acteur.getIdUtilisateur()); });
    }
    private void exiger() { if (fiche == null) throw new IllegalStateException("Préparez d'abord la fiche."); }
    private void afficher() {
        liste.getItems().setAll(presences.listerParFiche(fiche.getIdFiche()).stream()
            .map(p -> "Ouvrier " + p.getIdOuvrier() + " : " + p.getStatutPresence()).toList());
    }
}
