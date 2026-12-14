
package com.orangia.controller.comptable;

import com.orangia.model.Recolte;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.RecolteService;
import com.orangia.service.StockService;
import com.orangia.service.RecoltesStockServices;
import com.orangia.util.DatabaseTaskRunner;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.concurrent.Callable;

public class RecoltesStockComptableController implements AutoCloseable {
    private record Donnees(List<Recolte> recoltes, Map<Long, BigDecimal> stocks) {}

    // ==================== RECOLTES ====================

    @FXML
    private TableView<Recolte> tableRecoltes;

    @FXML
    private TableColumn<Recolte, Long> colIdRecolte;

    @FXML
    private TableColumn<Recolte, String> colReference;

    @FXML
    private TableColumn<Recolte, String> colParcelle;

    @FXML
    private TableColumn<Recolte, Long> colIdFermeRecolte;

    @FXML
    private TableColumn<Recolte, LocalDate> colDateRecolte;

    @FXML
    private TableColumn<Recolte, BigDecimal> colQuantiteRecolte;

    @FXML
    private TableColumn<Recolte, String> colQualite;

    @FXML
    private TableColumn<Recolte, String> colStatutRecolte;

    @FXML
    private TableColumn<Recolte, String> colObservation;

    @FXML
    private TableColumn<Recolte, String> colMotifAnnulation;

    // ==================== STOCK ====================

    @FXML
    private TableView<Map.Entry<Long, BigDecimal>> tableStocks;

    @FXML
    private TableColumn<Map.Entry<Long, BigDecimal>, Long> colIdFermeStock;

    @FXML
    private TableColumn<Map.Entry<Long, BigDecimal>, BigDecimal> colStockDisponible;

    // ==================== FILTRES ET LABELS ====================

    @FXML
    private DatePicker dateDebut;

    @FXML
    private DatePicker dateFin;

    @FXML
    private Label lblTotalRecoltes;

    @FXML
    private Label lblTotalStock;

    @FXML
    private Label lblNombreRecoltes;

    @FXML
    private Label lblNombreFermes;

    // ==================== SERVICES ====================

    private RecolteService recolteService;
    private StockService stockService;

    private Utilisateur utilisateurConnecte;
    private final DatabaseTaskRunner taskRunner;
    private final Callable<RecoltesStockServices> servicesFactory;
    private volatile boolean closeRequested;

    public RecoltesStockComptableController(DatabaseTaskRunner taskRunner,
                                            Callable<RecoltesStockServices> servicesFactory) {
        this.taskRunner = java.util.Objects.requireNonNull(taskRunner, "taskRunner obligatoire");
        this.servicesFactory = java.util.Objects.requireNonNull(servicesFactory, "servicesFactory obligatoire");
    }

    // ==================== INITIALISATION ====================

    @FXML
    public void initialize() {
        configurerColonnesRecoltes();
        configurerColonnesStock();
    }

    // ==================== SESSION ====================

    public void setUtilisateurConnecte(Utilisateur utilisateur) {

        this.utilisateurConnecte = utilisateur;

        if (!autoriserConsultation()) {
            afficherErreur(
                    "Accès refusé",
                    "Cette interface est réservée au Comptable et à l'Administrateur.");
            viderTableaux();
            return;
        }

        initialiserServices();
    }

    private void initialiserServices() {
        if (recolteService != null && stockService != null) { actualiserDonnees(); return; }
        taskRunner.submit(servicesFactory, services -> {
            recolteService = services.recoltes();
            stockService = services.stock();
            actualiserDonnees();
        }, erreur -> afficherErreur("Connexion à la base de données impossible",
                erreur == null ? "Erreur inconnue." : erreur.getMessage()));
    }

    private boolean autoriserConsultation() {

        if (utilisateurConnecte == null
                || utilisateurConnecte.getRole() == null) {
            return false;
        }

        Role role = utilisateurConnecte.getRole();

        return role == Role.COMPTABLE
                || role == Role.ADMINISTRATEUR;
    }

    // ==================== CONFIGURATION TABLE RECOLTES ====================

    private void configurerColonnesRecoltes() {

        if (colIdRecolte == null)
            return;

        colIdRecolte.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getIdRecolte()));

        colReference.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                valeur(cell.getValue().getReference())));

        colParcelle.setCellValueFactory(cell -> {

            Recolte recolte = cell.getValue();

            if (recolte.getParcelle() == null) {
                return new ReadOnlyStringWrapper("");
            }

            String code = valeur(
                    recolte.getParcelle().getCodeParcelle());

            String nom = valeur(
                    recolte.getParcelle().getNomParcelle());

            return new ReadOnlyStringWrapper(
                    code + " - " + nom);
        });

        colIdFermeRecolte.setCellValueFactory(cell -> {

            if (cell.getValue().getParcelle() == null) {
                return new ReadOnlyObjectWrapper<>(null);
            }

            return new ReadOnlyObjectWrapper<>(
                    cell.getValue().getParcelle().getIdFerme());
        });

        colDateRecolte.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getDateRecolte()));

        colQuantiteRecolte.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getQuantiteKg()));

        colQualite.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                valeur(cell.getValue().getQualite())));

        colStatutRecolte.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                valeur(cell.getValue().getStatut())));

        colObservation.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                valeur(cell.getValue().getObservation())));

        colMotifAnnulation.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                valeur(cell.getValue().getMotifAnnulation())));
    }

    // ==================== CONFIGURATION TABLE STOCK ====================

    private void configurerColonnesStock() {

        if (colIdFermeStock == null)
            return;

        colIdFermeStock.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getKey()));

        colStockDisponible.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getValue()));
    }

    // ==================== CHARGEMENT DES RECOLTES ====================

    @FXML
    public void chargerRecoltes() {

        if (!verifierAcces())
            return;

        LocalDate debut = dateDebut != null ? dateDebut.getValue() : null;
        LocalDate fin = dateFin != null ? dateFin.getValue() : null;
        if ((debut == null) != (fin == null)) {
            afficherErreur("Période invalide", "Veuillez sélectionner les deux dates.");
            return;
        }
        if (debut != null && fin.isBefore(debut)) {
            afficherErreur("Période invalide", "La date de fin doit être après la date de début.");
            return;
        }
        Utilisateur demandeur = utilisateurConnecte;
        executerEnArrierePlan(
                () -> debut == null ? recolteService.listerToutes(demandeur)
                        : recolteService.listerParPeriode(debut, fin, demandeur),
                recoltes -> {
                    if (tableRecoltes != null) tableRecoltes.setItems(FXCollections.observableArrayList(recoltes));
                    calculerStatistiquesRecoltes(recoltes);
                }, "Erreur de chargement des récoltes");
    }

    // ==================== CHARGEMENT DU STOCK ====================

    @FXML
    public void chargerStocks() {

        if (!verifierAcces())
            return;

        Utilisateur demandeur = utilisateurConnecte;
        executerEnArrierePlan(
                () -> stockService.consulterTousLesStocks(demandeur),
                stocks -> {
            ObservableList<Map.Entry<Long, BigDecimal>> lignes = FXCollections.observableArrayList(
                    new ArrayList<>(stocks.entrySet()));

            if (tableStocks != null) {
                tableStocks.setItems(lignes);
            }

            calculerStatistiquesStocks(stocks);
                }, "Erreur de chargement du stock");
    }

    // ==================== ACTUALISATION ====================

    @FXML
    public void actualiserDonnees() {

        if (!verifierAcces())
            return;
        LocalDate debut = dateDebut == null ? null : dateDebut.getValue();
        LocalDate fin = dateFin == null ? null : dateFin.getValue();
        if ((debut == null) != (fin == null) || (debut != null && fin.isBefore(debut))) {
            afficherErreur("Période invalide", "Vérifiez les deux dates et leur ordre.");
            chargerStocks();
            return;
        }
        Utilisateur demandeur = utilisateurConnecte;
        taskRunner.submit(() -> new Donnees(
                        debut == null ? recolteService.listerToutes(demandeur)
                                : recolteService.listerParPeriode(debut, fin, demandeur),
                        stockService.consulterTousLesStocks(demandeur)),
                donnees -> {
                    if (tableRecoltes != null) tableRecoltes.setItems(FXCollections.observableArrayList(donnees.recoltes()));
                    if (tableStocks != null) tableStocks.setItems(FXCollections.observableArrayList(donnees.stocks().entrySet()));
                    calculerStatistiquesRecoltes(donnees.recoltes());
                    calculerStatistiquesStocks(donnees.stocks());
                }, erreur -> afficherErreur("Actualisation des données impossible",
                        erreur == null ? "Erreur inconnue." : erreur.getMessage()));
    }

    // ==================== STATISTIQUES RECOLTES ====================

    private void calculerStatistiquesRecoltes(
            List<Recolte> recoltes) {

        BigDecimal total = BigDecimal.ZERO;

        for (Recolte recolte : recoltes) {

            if (recolte.getQuantiteKg() != null) {
                total = total.add(recolte.getQuantiteKg());
            }
        }

        if (lblTotalRecoltes != null) {
            lblTotalRecoltes.setText(
                    total.toPlainString() + " kg");
        }

        if (lblNombreRecoltes != null) {
            lblNombreRecoltes.setText(
                    String.valueOf(recoltes.size()));
        }
    }

    // ==================== STATISTIQUES STOCK ====================

    private void calculerStatistiquesStocks(
            Map<Long, BigDecimal> stocks) {

        BigDecimal total = BigDecimal.ZERO;

        for (BigDecimal stock : stocks.values()) {

            if (stock != null) {
                total = total.add(stock);
            }
        }

        if (lblTotalStock != null) {
            lblTotalStock.setText(
                    total.toPlainString() + " kg");
        }

        if (lblNombreFermes != null) {
            lblNombreFermes.setText(
                    String.valueOf(stocks.size()));
        }
    }

    // ==================== VERIFICATION ACCES ====================

    private boolean verifierAcces() {

        if (utilisateurConnecte == null) {
            afficherErreur(
                    "Session absente",
                    "Aucun utilisateur connecté.");
            return false;
        }

        if (!autoriserConsultation()) {
            afficherErreur(
                    "Accès refusé",
                    "Vous n'avez pas l'autorisation de consulter ces données.");
            return false;
        }

        if (recolteService == null || stockService == null) {
            afficherErreur(
                    "Services indisponibles",
                    "Les services n'ont pas pu être initialisés.");
            return false;
        }

        return true;
    }

    // ==================== VIDER LES TABLEAUX ====================

    private void viderTableaux() {

        if (tableRecoltes != null) {
            tableRecoltes.getItems().clear();
        }

        if (tableStocks != null) {
            tableStocks.getItems().clear();
        }

        if (lblTotalRecoltes != null) {
            lblTotalRecoltes.setText("0 kg");
        }

        if (lblTotalStock != null) {
            lblTotalStock.setText("0 kg");
        }

        if (lblNombreRecoltes != null) {
            lblNombreRecoltes.setText("0");
        }

        if (lblNombreFermes != null) {
            lblNombreFermes.setText("0");
        }
    }

    // ==================== FERMETURE DES CONNEXIONS ====================

    @Override
    public void close() {
        closeRequested = true;
        taskRunner.close();
    }

    // ==================== UTILITAIRES ====================

    private String valeur(String texte) {
        return texte != null ? texte : "";
    }

    private void afficherErreur(String titre, String message) {

        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(
                message != null ? message : "Une erreur inconnue est survenue.");
        alert.showAndWait();
    }

    private <T> void executerEnArrierePlan(Callable<T> operation,
                                           Consumer<T> miseAJour, String titreErreur) {
        if (closeRequested) return;
        taskRunner.submit(operation, result -> {
            if (!closeRequested) miseAJour.accept(result);
        }, error -> {
            if (!closeRequested) afficherErreur(titreErreur, error == null ? "Erreur inconnue." : error.getMessage());
        });
    }
}
