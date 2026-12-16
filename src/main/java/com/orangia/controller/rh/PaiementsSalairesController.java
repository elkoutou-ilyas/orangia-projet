package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class PaiementsSalairesController extends BaseRH {
    private record Ligne(Salaire salaire, Ouvrier ouvrier, BigDecimal dejaPaye, BigDecimal reste) {}
    @FXML private TableView<Ligne> table;
    @FXML private ComboBox<Ferme> ferme;
    @FXML private DatePicker date;
    private PaiementService service;
    private OuvrierService ouvriers;

    @FXML private void initialize() {
        date.setValue(LocalDate.now());
        col(table,"Ouvrier",l -> l.ouvrier()==null ? "Ouvrier #"+l.salaire().getIdOuvrier() : l.ouvrier().getNom()+" "+l.ouvrier().getPrenom());
        col(table,"Période",l -> l.salaire().getPeriodeDebut()+" – "+l.salaire().getPeriodeFin());
        col(table,"Salaire",l -> l.salaire().getMontantTotal()); col(table,"Déjà payé",Ligne::dejaPaye);
        col(table,"Reste à payer",Ligne::reste); col(table,"État",l -> l.reste().signum()==0 ? "Payé" : "À payer");
        ferme.valueProperty().addListener((o,a,b)->charger());
    }
    public void init(PaiementService s, FermeService f, OuvrierService o, Utilisateur u) {
        service=s; ouvriers=o; acteur=u;
        executerEnArrierePlan(() -> f.consulterFermes(Role.RH,null), liste -> ferme.setItems(FXCollections.observableArrayList(liste)));
    }
    private void charger() {
        Ferme selected=ferme.getValue();
        if(selected==null || service==null) return;
        executerEnArrierePlan(() -> {
            Map<Long,Ouvrier> parId=new HashMap<>(); ouvriers.listerParFerme(selected.getIdFerme()).forEach(o->parId.put(o.getIdOuvrier(),o));
            List<Ligne> lignes=new ArrayList<>();
            for(Salaire s:service.listerSalairesParFerme(selected.getIdFerme(),acteur.getRole())) {
                BigDecimal total=s.getMontantTotal()==null?BigDecimal.ZERO:s.getMontantTotal();
                BigDecimal reste=service.calculerResteAPayer(s.getIdSalaire(),acteur.getRole());
                lignes.add(new Ligne(s,parId.get(s.getIdOuvrier()),total.subtract(reste),reste));
            }
            return lignes;
        }, lignes->table.getItems().setAll(lignes));
    }
    @FXML private void payerTous() {
        LocalDate jour=date.getValue(); List<Ligne> lignes=List.copyOf(table.getItems());
        if(ferme.getValue()==null || jour==null) { com.orangia.util.AlertUtil.showError("Paiement salaires","Sélectionnez une ferme et une date de paiement."); return; }
        if(lignes.isEmpty()) { com.orangia.util.AlertUtil.showError("Paiement salaires","Aucun salaire à payer pour cette ferme."); return; }
        executerEnArrierePlan(() -> {
            int payes=0;
            for(Ligne l:lignes) if(l.reste().signum()>0) {
                PaiementSalaire p=new PaiementSalaire(); p.setIdSalaire(l.salaire().getIdSalaire()); p.setMontantPaye(l.reste());
                p.setDatePaiement(jour); p.setModePaiement("Virement bancaire"); p.setObservation("Paiement groupé de la ferme");
                p.setEnregistrePar(acteur.getIdUtilisateur()); service.enregistrerPaiementSalaire(p,acteur.getRole()); payes++;
            }
            return payes;
        }, n->{charger(); com.orangia.util.AlertUtil.showInfo("Paiement salaires",n+" salaire(s) payé(s). Mode : virement bancaire.");});
    }
}
