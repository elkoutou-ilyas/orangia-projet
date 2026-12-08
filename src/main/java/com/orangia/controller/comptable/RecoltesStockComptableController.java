
package com.orangia.controller.comptable;

import com.orangia.dao.impl.FermeDAOImpl;
import com.orangia.dao.impl.ParcelleDAOImpl;
import com.orangia.dao.impl.RecolteDAOImpl;
import com.orangia.dao.impl.StockDAOImpl;
import com.orangia.database.DatabaseConnection;
import com.orangia.model.Recolte;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.RecolteService;
import com.orangia.service.StockService;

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
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class RecoltesStockComptableController {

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

    // Connexions utilisées par les DAO qui exigent une Connection.
    private Connection parcelleConnection;
    private Connection fermeConnection;

    // ==================== INITIALISATION ====================

    @FXML
    public void initialize() {
        try {
            initialiserServices();
            configurerColonnesRecoltes();
            configurerColonnesStock();

            if (utilisateurConnecte != null) {
                actualiserDonnees();
            }

        } catch (SQLException e) {
            afficherErreur(
                    "Connexion à la base de données impossible",
                    e.getMessage());
        }
    }

    private void initialiserServices() throws SQLException {

        parcelleConnection = DatabaseConnection.getConnection();
        fermeConnection = DatabaseConnection.getConnection();

        recolteService = new RecolteService(
                new RecolteDAOImpl(),
                new ParcelleDAOImpl(parcelleConnection));

        stockService = new StockService(
                new StockDAOImpl(),
                new FermeDAOImpl(fermeConnection));
    }

    // ==================== SESSION ====================

    public void setUtilisateurConnecte(Utilisateur utilisateur) {

        this.utilisateurConnecte = utilisateur;

        if (recolteService == null || stockService == null) {
            return;
        }

        if (!autoriserConsultation()) {
            afficherErreur(
                    "Accès refusé",
                    "Cette interface est réservée au Comptable et à l'Administrateur.");
            viderTableaux();
            return;
        }

        actualiserDonnees();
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

        try {
            List<Recolte> recoltes;

            LocalDate debut = dateDebut != null
                    ? dateDebut.getValue()
                    : null;

            LocalDate fin = dateFin != null
                    ? dateFin.getValue()
                    : null;

            if (debut == null && fin == null) {

                recoltes = recolteService.listerToutes(
                        utilisateurConnecte);

            } else {

                if (debut == null || fin == null) {
                    afficherErreur(
                            "Période invalide",
                            "Veuillez sélectionner les deux dates.");
                    return;
                }

                if (fin.isBefore(debut)) {
                    afficherErreur(
                            "Période invalide",
                            "La date de fin doit être après la date de début.");
                    return;
                }

                recoltes = recolteService.listerParPeriode(
                        debut,
                        fin,
                        utilisateurConnecte);
            }

            if (tableRecoltes != null) {
                tableRecoltes.setItems(
                        FXCollections.observableArrayList(recoltes));
            }

            calculerStatistiquesRecoltes(recoltes);

        } catch (RuntimeException e) {
            afficherErreur(
                    "Erreur de chargement des récoltes",
                    e.getMessage());
        }
    }

    // ==================== CHARGEMENT DU STOCK ====================

    @FXML
    public void chargerStocks() {

        if (!verifierAcces())
            return;

        try {
            Map<Long, BigDecimal> stocks = stockService.consulterTousLesStocks(
                    utilisateurConnecte);

            ObservableList<Map.Entry<Long, BigDecimal>> lignes = FXCollections.observableArrayList(
                    new ArrayList<>(stocks.entrySet()));

            if (tableStocks != null) {
                tableStocks.setItems(lignes);
            }

            calculerStatistiquesStocks(stocks);

        } catch (RuntimeException e) {
            afficherErreur(
                    "Erreur de chargement du stock",
                    e.getMessage());
        }
    }

    // ==================== ACTUALISATION ====================

    @FXML
    public void actualiserDonnees() {

        if (!verifierAcces())
            return;

        chargerRecoltes();
        chargerStocks();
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

    public void fermerConnexions() {

        fermerConnexion(parcelleConnection);
        fermerConnexion(fermeConnection);

        parcelleConnection = null;
        fermeConnection = null;
    }

    private void fermerConnexion(Connection connection) {

        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                System.err.println(
                        "Erreur lors de la fermeture de la connexion : "
                                + e.getMessage());
            }
        }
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
}
