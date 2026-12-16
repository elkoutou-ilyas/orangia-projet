
package com.orangia.controller.comptable;

import com.orangia.model.Utilisateur;
import com.orangia.service.RapportService;
import com.orangia.service.RapportService.RapportActivite;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;

import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.stage.FileChooser;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class RapportController implements TaskScopedController {
    private record TypeRapportOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }
    private record CategorieOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }

    // ========== SERVICE ==========

    private final RapportService rapportService;
    private DatabaseTaskRunner taskRunner;

    public RapportController(RapportService rapportService) {
        this.rapportService = java.util.Objects.requireNonNull(rapportService, "rapportService obligatoire");
    }

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    private Utilisateur utilisateurConnecte;
    private RapportActivite rapportActuel;
    private RapportService.RapportDetail rapportDetailActuel;

    // ========== FXML COMPONENTS ==========

    @FXML
    private DatePicker dateDebutPicker;

    @FXML
    private DatePicker dateFinPicker;

    @FXML
    private Label nombreRecoltesLabel;

    @FXML
    private Label totalRecolteKgLabel;

    @FXML
    private Label nombreExpeditionsLabel;

    @FXML
    private Label totalExpedieKgLabel;

    @FXML
    private Label chiffreAffairesLabel;

    @FXML
    private Label nombreDepensesLabel;

    @FXML
    private Label totalDepensesLabel;

    @FXML
    private Label resultatBrutLabel;

    @FXML
    private Label periodeLabel;

    @FXML
    private Label messageLabel;

    @FXML private ComboBox<TypeRapportOption> typeRapport;
    @FXML private TextField fermeFilter;
    @FXML private TextField clientFilter;
    @FXML private ComboBox<CategorieOption> categorieFilter;
    @FXML private TextField statutFilter;
    @FXML private TableView<ObservableList<String>> detailTable;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // ========== SESSION ==========

    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
    }

    // ========== INITIALISATION ==========

    @FXML
    public void initialize() {

        LocalDate aujourdHui = LocalDate.now();

        if (dateDebutPicker != null && dateDebutPicker.getValue() == null) {
            dateDebutPicker.setValue(aujourdHui.withDayOfMonth(1));
        }

        if (dateFinPicker != null && dateFinPicker.getValue() == null) {
            dateFinPicker.setValue(aujourdHui);
        }

        if (typeRapport != null) {
            typeRapport.setItems(FXCollections.observableArrayList(
                    new TypeRapportOption("Rapport global", "GLOBAL"),
                    new TypeRapportOption("Ventes", "VENTES"),
                    new TypeRapportOption("Paiements", "PAIEMENTS"),
                    new TypeRapportOption("Dépenses", "DEPENSES"),
                    new TypeRapportOption("Demandes de dépenses", "DEMANDES"),
                    new TypeRapportOption("Récoltes et stock", "STOCK_RECOLTES")));
            typeRapport.getSelectionModel().selectFirst();
        }
        if (categorieFilter != null) {
            categorieFilter.setItems(FXCollections.observableArrayList(
                    new CategorieOption("Main-d'œuvre", "MAIN_OEUVRE"),
                    new CategorieOption("Matériel et équipements", "MATERIEL"),
                    new CategorieOption("Carburant et transport", "CARBURANT"),
                    new CategorieOption("Entretien et réparation", "ENTRETIEN"),
                    new CategorieOption("Irrigation et eau", "IRRIGATION"),
                    new CategorieOption("Engrais", "ENGRAIS"),
                    new CategorieOption("Électricité", "ELECTRICITE"),
                    new CategorieOption("Autres", "AUTRES")));
        }

        viderResultats();
    }

    // ========== GENERATION DU RAPPORT ==========

    @FXML
    public void genererRapport() {

        try {
            // Vérifier la session
            if (utilisateurConnecte == null) {
                afficherErreur("Aucun utilisateur connecté.");
                return;
            }

            // Récupérer la période
            if (dateDebutPicker == null || dateFinPicker == null) {
                afficherErreur("Les champs de période ne sont pas configurés.");
                return;
            }

            LocalDate debut = dateDebutPicker.getValue();
            LocalDate fin = dateFinPicker.getValue();

            // Vérifier les dates
            if (debut == null || fin == null) {
                afficherErreur("Veuillez sélectionner les deux dates.");
                return;
            }

            if (fin.isBefore(debut)) {
                afficherErreur(
                        "La date de fin doit être supérieure ou égale à la date de début.");
                return;
            }

            Utilisateur demandeur = utilisateurConnecte;
            TypeRapportOption selectionRapport = typeRapport == null ? null : typeRapport.getValue();
            RapportService.TypeRapport type = RapportService.TypeRapport.valueOf(
                    selectionRapport == null ? "GLOBAL" : selectionRapport.valeurBase());
            RapportService.FiltresRapport filtres = new RapportService.FiltresRapport(
                    lireIdentifiant(fermeFilter, "ferme"), lireIdentifiant(clientFilter, "client"),
                    categorieFilter == null || categorieFilter.getValue() == null
                            ? null : categorieFilter.getValue().valeurBase(),
                    valeur(statutFilter));
            taskRunner.submit(() -> new RapportsGeneres(
                    rapportService.genererRapportActivite(debut, fin, demandeur),
                    rapportService.genererRapportDetail(debut, fin, type, filtres, demandeur)), rapports -> {
                afficherRapport(rapports.resume());
                afficherDetail(rapports.detail());
                afficherSucces("Rapport généré avec succès.");
            }, erreur -> afficherErreur(erreur == null || erreur.getMessage() == null
                    ? "Erreur lors de la génération du rapport." : erreur.getMessage()));

        } catch (Exception e) {
            afficherErreur(
                    e.getMessage() != null
                            ? e.getMessage()
                            : "Erreur lors de la génération du rapport.");
        }
    }

    private Long lireIdentifiant(TextField field, String nom) {
        String valeur = valeur(field);
        if (valeur.isBlank()) return null;
        try { return Long.valueOf(valeur); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("ID " + nom + " invalide."); }
    }

    private String valeur(TextField field) { return field == null || field.getText() == null ? "" : field.getText().trim(); }

    private void afficherDetail(RapportService.RapportDetail detail) {
        rapportDetailActuel = detail;
        if (detailTable == null) return;
        detailTable.getColumns().clear();
        for (int index = 0; index < detail.colonnes().size(); index++) {
            final int colonneIndex = index;
            TableColumn<ObservableList<String>, String> colonne = new TableColumn<>(detail.colonnes().get(index));
            colonne.setCellValueFactory(cell -> new SimpleStringProperty(
                    colonneIndex < cell.getValue().size() ? cell.getValue().get(colonneIndex) : ""));
            colonne.setPrefWidth(135);
            detailTable.getColumns().add(colonne);
        }
        ObservableList<ObservableList<String>> rows = FXCollections.observableArrayList();
        detail.lignes().forEach(ligne -> rows.add(FXCollections.observableArrayList(ligne)));
        detailTable.setItems(rows);
        if (messageLabel != null) {
            String recapitulatif = detail.synthese().entrySet().stream()
                    .map(entry -> entry.getKey() + " : " + entry.getValue())
                    .reduce((a, b) -> a + " · " + b).orElse("");
            messageLabel.setText(recapitulatif);
        }
    }

    // ========== AFFICHAGE DES RESULTATS ==========

    private void afficherRapport(RapportActivite rapport) {

        if (rapport == null) {
            afficherErreur("Aucun résultat disponible.");
            return;
        }

        rapportActuel = rapport;

        setLabel(
                nombreRecoltesLabel,
                String.valueOf(rapport.getNombreRecoltes()));

        setLabel(
                totalRecolteKgLabel,
                formatNombre(rapport.getTotalRecolteKg()) + " kg");

        setLabel(
                nombreExpeditionsLabel,
                String.valueOf(rapport.getNombreExpeditionsConfirmees()));

        setLabel(
                totalExpedieKgLabel,
                formatNombre(rapport.getTotalExpedieKg()) + " kg");

        setLabel(
                chiffreAffairesLabel,
                formatMontant(rapport.getChiffreAffaires()));

        setLabel(
                nombreDepensesLabel,
                String.valueOf(rapport.getNombreDepenses()));

        setLabel(
                totalDepensesLabel,
                formatMontant(rapport.getTotalDepenses()));

        setLabel(
                resultatBrutLabel,
                formatMontant(rapport.getResultatBrut()));

        setLabel(
                periodeLabel,
                rapport.getDateDebut().format(DATE_FORMAT)
                        + " - "
                        + rapport.getDateFin().format(DATE_FORMAT));

    }

    @FXML
    private void exporterCsv() {
        exporter(false);
    }

    @FXML
    private void exporterPdf() {
        exporter(true);
    }

    private void exporter(boolean pdf) {
        if (rapportDetailActuel == null && rapportActuel == null) {
            afficherErreur("Générez d'abord un rapport.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exporter le rapport comptable");
        chooser.setInitialFileName(pdf ? "rapport-comptable.pdf" : "rapport-comptable.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                pdf ? "Document PDF" : "Fichier CSV", pdf ? "*.pdf" : "*.csv"));
        java.io.File fichier = chooser.showSaveDialog(messageLabel == null || messageLabel.getScene() == null
                ? null : messageLabel.getScene().getWindow());
        if (fichier == null) {
            return;
        }

        RapportService.RapportDetail detail = rapportDetailActuel;
        List<String> headers = detail == null ? List.of("Indicateur", "Valeur") : detail.colonnes();
        List<List<String>> rows = detail == null
                ? List.of(List.of("Période", rapportActuel.getDateDebut() + " - " + rapportActuel.getDateFin()),
                        List.of("Ventes confirmées (DH)", formatMontant(rapportActuel.getChiffreAffaires())),
                        List.of("Dépenses (DH)", formatMontant(rapportActuel.getTotalDepenses())))
                : detail.lignes();
        String resume = detail == null ? "Rapport comptable" : "Période : " + detail.dateDebut()
                + " - " + detail.dateFin() + " · Type : " + detail.type();
        try {
            if (pdf) {
                com.orangia.util.PdfGenerator.generateTableReport(fichier.toPath(),
                        "Rapport comptable", resume,
                        headers, rows);
            } else {
                com.orangia.util.CsvGenerator.generate(fichier.toPath(), headers, rows);
            }
            afficherSucces("Rapport exporté.");
        } catch (Exception erreur) {
            afficherErreur(erreur.getMessage() == null ? "Échec de l'export du rapport." : erreur.getMessage());
        }
    }

    // ========== VIDER LES RESULTATS ==========

    @FXML
    public void viderResultats() {

        rapportActuel = null;
        rapportDetailActuel = null;
        if (detailTable != null) {
            detailTable.getColumns().clear();
            detailTable.getItems().clear();
        }

        setLabel(nombreRecoltesLabel, "0");
        setLabel(totalRecolteKgLabel, "0 kg");

        setLabel(nombreExpeditionsLabel, "0");
        setLabel(totalExpedieKgLabel, "0 kg");

        setLabel(chiffreAffairesLabel, "0.00 DH");

        setLabel(nombreDepensesLabel, "0");
        setLabel(totalDepensesLabel, "0.00 DH");

        setLabel(resultatBrutLabel, "0.00 DH");
        setLabel(periodeLabel, "-");

        setLabel(messageLabel, "");
    }

    // ========== FORMATAGE ==========

    private String formatMontant(BigDecimal montant) {

        if (montant == null) {
            montant = BigDecimal.ZERO;
        }

        return montant.setScale(
                2,
                java.math.RoundingMode.HALF_UP).toPlainString() + " DH";
    }

    private String formatNombre(BigDecimal nombre) {

        if (nombre == null) {
            nombre = BigDecimal.ZERO;
        }

        return nombre.stripTrailingZeros().toPlainString();
    }

    private void setLabel(Label label, String valeur) {

        if (label != null) {
            label.setText(valeur);
        }
    }

    // ========== ALERTES ==========

    private void afficherErreur(String message) {

        setLabel(messageLabel, message);

        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Erreur");
        alert.setHeaderText("Génération du rapport");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void afficherSucces(String message) {

        setLabel(messageLabel, message);

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Succès");
        alert.setHeaderText("Rapport d'activité");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private record RapportsGeneres(RapportActivite resume, RapportService.RapportDetail detail) { }
}
