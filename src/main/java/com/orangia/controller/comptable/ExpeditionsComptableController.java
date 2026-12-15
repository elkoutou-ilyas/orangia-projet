package com.orangia.controller.comptable;

import com.orangia.model.*;
import com.orangia.service.*;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Comptable-only review of operational shipments and their billing data. */
public class ExpeditionsComptableController implements TaskScopedController {
    private record FilterOption(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }
    public record Row(Expedition expedition, String ferme, String client, PaiementExpeditionService.SituationFinanciere financial) { }
    private record Data(List<Expedition> expeditions, List<Ferme> fermes, List<Client> clients, Map<Long,PaiementExpeditionService.SituationFinanciere> financial) { }
    @FXML private TableView<Row> table;
    @FXML private TableColumn<Row,String> reference, ferme, client, date, quantity, status, total, paid, remaining, paymentStatus;
    @FXML private ComboBox<String> farmFilter, clientFilter;
    @FXML private ComboBox<FilterOption> statusFilter, paymentFilter;
    @FXML private DatePicker dateFrom, dateTo;
    @FXML private TextField billedQuantity, unitPrice;
    @FXML private Label financialSummary;
    private ExpeditionService expeditions;
    private PaiementExpeditionService payments;
    private ClientService clients;
    private FermeService farms;
    private Utilisateur actor;
    private DatabaseTaskRunner tasks;
    private List<Row> allRows = List.of();

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner runner) { tasks=runner; }
    @FXML private void initialize() {
        reference.setCellValueFactory(c -> text(c.getValue().expedition().getReference()));
        ferme.setCellValueFactory(c -> text(c.getValue().ferme())); client.setCellValueFactory(c -> text(c.getValue().client()));
        date.setCellValueFactory(c -> text(c.getValue().expedition().getDateExpedition()));
        quantity.setCellValueFactory(c -> text(c.getValue().expedition().getQuantiteKg())); status.setCellValueFactory(c -> text(c.getValue().expedition().getStatut()));
        total.setCellValueFactory(c -> text(c.getValue().financial().totalFacture())); paid.setCellValueFactory(c -> text(c.getValue().financial().montantPaye()));
        remaining.setCellValueFactory(c -> text(c.getValue().financial().reste())); paymentStatus.setCellValueFactory(c -> text(c.getValue().financial().statut()));
        table.getSelectionModel().selectedItemProperty().addListener((o,a,r)->showDetails(r));
    }
    private static SimpleStringProperty text(Object value) { return new SimpleStringProperty(value==null?"—":value.toString()); }
    public void init(ExpeditionService e, PaiementExpeditionService p, ClientService c, FermeService f, Utilisateur u) {
        expeditions=e; payments=p; clients=c; farms=f; actor=u;
        farmFilter.setItems(FXCollections.observableArrayList("Toutes les fermes")); farmFilter.getSelectionModel().selectFirst();
        clientFilter.setItems(FXCollections.observableArrayList("Tous les clients")); clientFilter.getSelectionModel().selectFirst();
        statusFilter.setItems(FXCollections.observableArrayList(
                new FilterOption("Tous les statuts", ""),
                new FilterOption("En attente de confirmation", ExpeditionService.EN_ATTENTE_CONFIRMATION),
                new FilterOption("Révision en attente", ExpeditionService.REVISION_EN_ATTENTE),
                new FilterOption("Confirmée", ExpeditionService.CONFIRMEE),
                new FilterOption("Refusée", ExpeditionService.REFUSEE),
                new FilterOption("Annulée", ExpeditionService.ANNULEE)));
        statusFilter.getSelectionModel().selectFirst();
        paymentFilter.setItems(FXCollections.observableArrayList(
                new FilterOption("Tous les paiements", ""),
                new FilterOption("Non facturée", "NON FACTURÉE"),
                new FilterOption("À payer", "À PAYER"),
                new FilterOption("Paiement partiel", "PARTIEL"),
                new FilterOption("Payée", "PAYÉ")));
        paymentFilter.getSelectionModel().selectFirst();
        load();
    }
    @FXML private void load() {
        tasks.submit(() -> {
            List<Ferme> fs=farms.consulterFermes(Role.COMPTABLE,null);
            List<Client> cs=clients.getAllClients(actor.getIdUtilisateur());
            List<Expedition> es=expeditions.listerToutesComptable(actor);
            Map<Long,PaiementExpeditionService.SituationFinanciere> situations=payments.getAllSituations(actor.getIdUtilisateur());
            return new Data(es,fs,cs,situations);
        }, data -> {
            Map<Long,String> farmNames=data.fermes().stream().collect(Collectors.toMap(Ferme::getIdFerme, f->f.getNomFerme()+" ("+f.getCodeFerme()+")", (a,b)->a));
            Map<Long,String> clientNames=data.clients().stream().collect(Collectors.toMap(Client::getIdClient, Client::getNomClient, (a,b)->a));
            allRows=data.expeditions().stream().map(e->{
                var situation=data.financial().getOrDefault(e.getIdExpedition(),new PaiementExpeditionService.SituationFinanciere(e.getMontantTotal(),BigDecimal.ZERO,e.getMontantTotal(),e.getMontantTotal()==null?"NON FACTURÉE":"À PAYER"));
                return new Row(e,farmNames.getOrDefault(e.getIdFerme(),"Ferme #"+e.getIdFerme()),clientNames.getOrDefault(e.getIdClient(),"Client #"+e.getIdClient()),situation);
            }).toList();
            farmFilter.getItems().setAll("Toutes les fermes"); farmFilter.getItems().addAll(data.fermes().stream().map(Ferme::getNomFerme).toList());
            clientFilter.getItems().setAll("Tous les clients"); clientFilter.getItems().addAll(data.clients().stream().map(Client::getNomClient).toList());
            filter();
        }, this::error);
    }
    @FXML private void filter() {
        String f=farmFilter.getValue(), c=clientFilter.getValue();
        String s=statusFilter.getValue() == null ? "" : statusFilter.getValue().valeurBase();
        String p=paymentFilter.getValue() == null ? "" : paymentFilter.getValue().valeurBase();
        LocalDate from=dateFrom.getValue(), to=dateTo.getValue();
        table.getItems().setAll(allRows.stream().filter(r->f==null||f.startsWith("Toutes")||f.equals(r.ferme().split(" \\(")[0]))
          .filter(r->c==null||c.startsWith("Tous")||c.equals(r.client()))
          .filter(r->s.isEmpty()||s.equals(r.expedition().getStatut()))
          .filter(r->p.isEmpty()||p.equals(r.financial().statut()))
          .filter(r->from==null||!r.expedition().getDateExpedition().isBefore(from)).filter(r->to==null||!r.expedition().getDateExpedition().isAfter(to)).toList());
    }
    @FXML private void confirmer() { Row r=selected(); if(r==null)return; tasks.submit(()->expeditions.confirmer(r.expedition().getIdExpedition(),actor), x->load(),this::error); }
    @FXML private void refuser() { Row r=selected(); if(r==null)return; TextInputDialog d=new TextInputDialog(); d.setTitle("Refuser l’expédition"); d.setHeaderText("Un motif est obligatoire"); d.setContentText("Motif :"); d.showAndWait().filter(x->!x.isBlank()).ifPresent(m->tasks.submit(()->expeditions.refuser(r.expedition().getIdExpedition(),m,actor),x->load(),this::error)); }
    @FXML private void saveInvoice() { Row r=selected(); if(r==null)return; try { BigDecimal q=new BigDecimal(billedQuantity.getText().trim()), price=new BigDecimal(unitPrice.getText().trim()); tasks.submit(()->expeditions.definirFacturation(r.expedition().getIdExpedition(),q,price,actor),x->load(),this::error); } catch(RuntimeException e){error(e);} }
    private void showDetails(Row r) { if(r==null){financialSummary.setText("Sélectionnez une expédition.");return;} Expedition e=r.expedition(); billedQuantity.setText(e.getQuantiteFacturee()==null?"":e.getQuantiteFacturee().toPlainString()); unitPrice.setText(e.getPrixUnitaire()==null?"":e.getPrixUnitaire().toPlainString()); var f=r.financial(); financialSummary.setText("Total : "+(f.totalFacture()==null?"—":f.totalFacture())+" | Payé : "+f.montantPaye()+" | Reste : "+f.reste()+" | "+f.statut()); }
    @FXML private void paymentHistory(){ Row r=selected(); if(r==null)return; tasks.submit(()->payments.getOperationsByExpedition(actor.getIdUtilisateur(),r.expedition().getIdExpedition()),ops->{String body=ops.stream().map(o->o.getDatePaiement()+" · "+o.getTypeOperation()+" · "+o.getMontantPaye()+" · "+o.getReference()).reduce((a,b)->a+"\n"+b).orElse("Aucun paiement."); new Alert(Alert.AlertType.INFORMATION,body).showAndWait();},this::error); }
    private Row selected(){Row r=table.getSelectionModel().getSelectedItem();if(r==null)error(new IllegalArgumentException("Sélectionnez une expédition."));return r;}
    private void error(Throwable e){new Alert(Alert.AlertType.ERROR,e==null?"Erreur inattendue.":String.valueOf(e.getMessage())).showAndWait();}
}
