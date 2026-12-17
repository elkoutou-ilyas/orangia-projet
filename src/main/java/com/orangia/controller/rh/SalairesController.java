package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

public class SalairesController extends BaseRH {
    private record Ligne(Ouvrier ouvrier, TarifOuvrier tarif, BigDecimal heures, Salaire salaire) {}
    @FXML private TableView<Ligne> table;
    @FXML private ComboBox<Ferme> ferme;
    @FXML private Button periodeButton;
    private SalaireService service;
    private OuvrierService ouvriers;
    private FermeService fermes;
    private TarifService tarifs;
    private LocalDate dateReference = LocalDate.now();
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private void initialize() {
        mettreAJourTextePeriode();
        col(table, "Code", l -> l.ouvrier().getCodeOuvrier());
        col(table, "Ouvrier", l -> l.ouvrier().getNom() + " " + l.ouvrier().getPrenom());
        col(table, "Poste", l -> l.ouvrier().getPoste());
        col(table, "Catégorie", l -> l.ouvrier().getCategorieOuvrier());
        col(table, "Type de salaire", l -> libelleMode(l.tarif() == null ? null : l.tarif().getModeRemuneration()));
        col(table, "Tarif", l -> l.tarif() == null ? "—" : l.tarif().getMontant());
        col(table, "Heures travaillées", Ligne::heures);
        col(table, "Salaire de base", l -> l.salaire().getMontantBase());
        col(table, "Prime", l -> l.salaire().getMontantPrime());
        col(table, "Salaire total", l -> l.salaire().getMontantTotal());
        col(table, "Statut", l -> l.salaire().getStatut());
        ferme.valueProperty().addListener((o,a,b) -> charger());
    }
    public void init(SalaireService s, OuvrierService o, FermeService f, TarifService t, Utilisateur u) {
        service=s; ouvriers=o; fermes=f; tarifs=t; acteur=u;
        executerEnArrierePlan(() -> fermes.consulterFermes(Role.RH, null), liste -> {
            ferme.setItems(FXCollections.observableArrayList(liste));
            if (!liste.isEmpty()) ferme.getSelectionModel().selectFirst();
        });
    }

    @FXML private void choisirPeriode() {
        DatePicker picker = new DatePicker(dateReference);
        Dialog<LocalDate> dialog = new Dialog<>();
        dialog.setTitle("Période de paie");
        dialog.setHeaderText("Choisissez une date dans la quinzaine à afficher.");
        dialog.getDialogPane().setContent(picker);
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(button -> button == ButtonType.OK ? picker.getValue() : null);
        dialog.showAndWait().ifPresent(date -> {
            dateReference = date;
            mettreAJourTextePeriode();
            charger();
        });
    }

    private void mettreAJourTextePeriode() {
        YearMonth mois = YearMonth.from(dateReference);
        LocalDate d = dateReference.getDayOfMonth() <= 15 ? mois.atDay(1) : mois.atDay(16);
        LocalDate f = dateReference.getDayOfMonth() <= 15 ? mois.atDay(15) : mois.atEndOfMonth();
        periodeButton.setText("Période de paie : " + d.format(FORMAT) + " au " + f.format(FORMAT));
    }

    private LocalDate[] periodeSelectionnee() {
        YearMonth mois = YearMonth.from(dateReference);
        if (dateReference.getDayOfMonth() <= 15) return new LocalDate[]{mois.atDay(1), mois.atDay(15)};
        return new LocalDate[]{mois.atDay(16), mois.atEndOfMonth()};
    }

    private static String libelleMode(String mode) {
        if (mode == null) return "Tarif non défini";
        return switch (mode.toUpperCase(Locale.ROOT)) {
            case "HORAIRE" -> "Horaire";
            case "JOURNALIER" -> "Journalier";
            case "MENSUEL" -> "Mensuel";
            default -> mode;
        };
    }
    private void charger() {
        Ferme selected=ferme.getValue();
        LocalDate[] periode = periodeSelectionnee(); LocalDate d=periode[0], finPeriode=periode[1];
        if(service==null || selected==null) return;
        executerEnArrierePlan(() -> {
            List<Ligne> lignes=new ArrayList<>();
            Map<Long,Salaire> dejaCalcules=new HashMap<>();
            for(Salaire s:service.listerParFerme(selected.getIdFerme()))
                if(d.equals(s.getPeriodeDebut()) && finPeriode.equals(s.getPeriodeFin())) dejaCalcules.put(s.getIdOuvrier(),s);
            for(Ouvrier o: ouvriers.listerParFerme(selected.getIdFerme())) {
                if(!"ACTIF".equalsIgnoreCase(o.getStatut())) continue;
                Salaire salaire=dejaCalcules.get(o.getIdOuvrier());
                if(salaire==null) salaire=service.calculerSalairePeriode(o.getIdOuvrier(),d,finPeriode);
                BigDecimal heures=service.heuresValideesPeriode(o.getIdOuvrier(),d,finPeriode);
                TarifOuvrier tarif=tarifs.consulterTarifApplicable(o.getIdOuvrier(),d,acteur.getRole()).orElse(null);
                lignes.add(new Ligne(o,tarif,heures,salaire));
            }
            return lignes;
        }, lignes -> table.getItems().setAll(lignes));
    }
}
