package com.orangia.controller.responsable;

import com.orangia.model.*;
import com.orangia.service.RecolteService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.util.List;

public class RecoltesController extends BaseResponsable {
    @FXML private TableView<Recolte> table;
    @FXML private TableColumn<Recolte, String> colReference, colDate, colQuantite, colStatut;
    @FXML private TextField parcelle, reference, quantite, qualite, recherche;
    @FXML private DatePicker date;

    private RecolteService service;
    private List<Recolte> recoltes = List.of();

    @FXML private void initialize() {
        colReference.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReference()));
        colDate.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getDateRecolte())));
        colQuantite.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getQuantiteKg())));
        colStatut.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatut()));
        recherche.textProperty().addListener((o, a, b) -> filtrer());
        table.getSelectionModel().selectedItemProperty().addListener((o, a, r) -> {
            if (r == null) return;
            parcelle.setText(String.valueOf(r.getParcelle().getIdParcelle()));
            reference.setText(r.getReference());
            date.setValue(r.getDateRecolte());
            quantite.setText(String.valueOf(r.getQuantiteKg()));
            qualite.setText(r.getQualite());
        });
    }

    /** À appeler après le chargement du FXML. */
    public void init(RecolteService service, Utilisateur acteur) {
        this.service = service;
        this.acteur = acteur;
        charger();
    }

    @FXML private void creer() {
        Recolte nouvelle;
        try { nouvelle = remplir(new Recolte()); }
        catch (RuntimeException e) { erreur(messageErreurSaisie(e)); return; }
        executerEnArrierePlan(() -> {
            service.creer(nouvelle, acteur);
            return service.listerParFerme(acteur.getIdFerme(), acteur);
        }, this::afficher);
    }

    @FXML private void modifier() {
        Long id;
        Recolte formulaire;
        try { id = selection().getIdRecolte(); formulaire = remplir(new Recolte()); }
        catch (RuntimeException e) { erreur(messageErreurSaisie(e)); return; }
        executerEnArrierePlan(() -> {
            Recolte r = service.trouverParId(id);
            r.setParcelle(formulaire.getParcelle());
            r.setReference(formulaire.getReference());
            r.setDateRecolte(formulaire.getDateRecolte());
            r.setQuantiteKg(formulaire.getQuantiteKg());
            r.setQualite(formulaire.getQualite());
            service.modifier(r, acteur);
            return service.listerParFerme(acteur.getIdFerme(), acteur);
        }, this::afficher);
    }

    @FXML private void annuler() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setHeaderText("Motif d'annulation");
        Long recolteId;
        try { recolteId = selection().getIdRecolte(); }
        catch (RuntimeException e) { erreur(e.getMessage()); return; }
        dialog.showAndWait().ifPresent(motif ->
                executerEnArrierePlan(() -> {
                    service.annuler(recolteId, motif, acteur);
                    return service.listerParFerme(acteur.getIdFerme(), acteur);
                }, this::afficher));
    }

    private Recolte remplir(Recolte r) {
        Parcelle p = new Parcelle();
        p.setIdParcelle(Long.valueOf(parcelle.getText().trim()));
        r.setParcelle(p);
        r.setReference(reference.getText().trim());
        r.setDateRecolte(date.getValue());
        r.setQuantiteKg(new BigDecimal(quantite.getText().trim()));
        r.setQualite(qualite.getText().trim());
        return r;
    }

    private Recolte selection() {
        Recolte r = table.getSelectionModel().getSelectedItem();
        if (r == null) throw new IllegalStateException("Sélectionnez une récolte.");
        return r;
    }

    private void filtrer() {
        String q = recherche.getText().toLowerCase();
        table.setItems(FXCollections.observableArrayList(recoltes.stream()
                .filter(r -> String.valueOf(r.getReference()).toLowerCase().contains(q)).toList()));
    }

    private void charger() {
        executerEnArrierePlan(() -> service.listerParFerme(acteur.getIdFerme(), acteur), this::afficher);
    }

    private void afficher(List<Recolte> lignes) {
        recoltes = lignes;
        filtrer();
    }

    private String messageErreurSaisie(RuntimeException e) {
        return e instanceof NumberFormatException ? "Parcelle et quantité doivent être des nombres." : e.getMessage();
    }

    private void erreur(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }
}
