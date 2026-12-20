package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.util.AlertUtil;
import com.orangia.util.DashboardRefreshBus;
import com.orangia.util.HeuresPointageCell;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.*;

public class ValidationPresencesController extends BaseRH {

    public static final class LignePointage {
        private final Ouvrier ouvrier;
        private final String typeRemuneration;
        private final BigDecimal tauxApplique;
        private final BigDecimal heuresRequises;
        private final long absencesMois;
        private final int maxAbsencesPrime;
        private final BigDecimal primeCabran;
        private final BooleanProperty present;
        private final SimpleStringProperty heuresEffectuees;
        private final SimpleStringProperty heureArrivee;
        private final SimpleStringProperty heureDepart;
        private final SimpleStringProperty observation;

        public LignePointage(Ouvrier ouvrier, String typeRemuneration, BigDecimal tauxApplique,
                             BigDecimal heuresRequises, long absencesMois, int maxAbsencesPrime,
                             BigDecimal primeCabran, boolean present, BigDecimal heuresEff,
                             LocalTime arr, LocalTime dep, String obs) {
            this.ouvrier = ouvrier;
            this.typeRemuneration = typeRemuneration;
            this.tauxApplique = tauxApplique == null ? BigDecimal.ZERO : tauxApplique;
            this.heuresRequises = heuresRequises == null ? BigDecimal.valueOf(7) : heuresRequises;
            this.absencesMois = absencesMois;
            this.maxAbsencesPrime = maxAbsencesPrime;
            this.primeCabran = primeCabran == null ? BigDecimal.ZERO : primeCabran;
            this.present = new SimpleBooleanProperty(present);
            this.heuresEffectuees = new SimpleStringProperty(heuresEff == null ? "0" : heuresEff.stripTrailingZeros().toPlainString());
            this.heureArrivee = new SimpleStringProperty(arr == null ? "" : arr.toString());
            this.heureDepart = new SimpleStringProperty(dep == null ? "" : dep.toString());
            this.observation = new SimpleStringProperty(obs == null ? "" : obs);
        }

        public Ouvrier ouvrier() { return ouvrier; }
        public String type() { return typeRemuneration; }
        public BooleanProperty presentProperty() { return present; }
        public SimpleStringProperty heuresEffectueesProperty() { return heuresEffectuees; }
        public SimpleStringProperty observationProperty() { return observation; }
        public BigDecimal heuresRequises() { return heuresRequises; }

        public String nomComplet() {
            if (ouvrier == null) return "Ouvrier";
            String nom = Objects.toString(ouvrier.getNom(), "").trim();
            String prenom = Objects.toString(ouvrier.getPrenom(), "").trim();
            String full = (nom + " " + prenom).trim();
            return full.isEmpty() ? ("Ouvrier #" + ouvrier.getIdOuvrier()) : full;
        }

        public BigDecimal heuresNumeriques() {
            if (!present.get()) return BigDecimal.ZERO;
            BigDecimal parsed = HeuresPointageCell.parseHeures(heuresEffectuees.get());
            if (parsed == null) return BigDecimal.ZERO;
            return parsed.max(BigDecimal.ZERO);
        }

        public boolean horaireEstComplet() {
            if (!present.get()) return false;
            return heuresNumeriques().compareTo(heuresRequises) >= 0;
        }

        public BigDecimal montantEstimeJour() {
            if (!present.get()) return BigDecimal.ZERO;
            return switch (typeRemuneration.toUpperCase(Locale.ROOT)) {
                case "HORAIRE" -> tauxApplique.multiply(heuresNumeriques()).setScale(2, RoundingMode.HALF_UP);
                case "MENSUEL" -> BigDecimal.ZERO;
                default -> tauxApplique.setScale(2, RoundingMode.HALF_UP);
            };
        }

        public String statutDetail() {
            if (!present.get()) {
                if ("MENSUEL".equalsIgnoreCase(typeRemuneration)) {
                    long total = absencesMois + 1;
                    return total > maxAbsencesPrime ? "Absent · Prime perdue (" + total + "/" + maxAbsencesPrime + ")"
                            : "Absent (" + total + "/" + maxAbsencesPrime + " max)";
                }
                return "Absent · 0 DH";
            }
            String hStr = heuresNumeriques().stripTrailingZeros().toPlainString();
            String reqStr = heuresRequises.stripTrailingZeros().toPlainString();
            return switch (typeRemuneration.toUpperCase(Locale.ROOT)) {
                case "HORAIRE" -> horaireEstComplet()
                        ? "✓ Complet (" + hStr + "/" + reqStr + "h)"
                        : "⚠ Incomplet (" + hStr + "/" + reqStr + "h)";
                case "MENSUEL" -> {
                    String base = absencesMois <= maxAbsencesPrime
                            ? "✓ Présent · Prime conservée (" + absencesMois + "/" + maxAbsencesPrime + ")"
                            : "⚠ Présent · Prime perdue (" + absencesMois + "/" + maxAbsencesPrime + ")";
                    yield horaireEstComplet() ? base : base + " · " + hStr + "/" + reqStr + "h";
                }
                default -> horaireEstComplet()
                        ? "✓ Complet (" + hStr + "/" + reqStr + "h)"
                        : "⚠ Heures partielles (" + hStr + "/" + reqStr + "h)";
            };
        }

        public String montantLibelle() {
            if ("MENSUEL".equalsIgnoreCase(typeRemuneration)) {
                return absencesMois <= maxAbsencesPrime && present.get()
                        ? "Mensuel + Prime" : "Mensuel fixe";
            }
            return NumberFormat.getNumberInstance(Locale.FRANCE).format(montantEstimeJour()) + " DH";
        }
    }

    // Tab 1 (Pointage direct)
    @FXML private ComboBox<Ferme> fermePointage;
    @FXML private ComboBox<String> typeOuvrierFiltre;
    @FXML private DatePicker datePointage;
    @FXML private TableView<LignePointage> pointageTable;
    @FXML private Label reglesAdminLabel, pointageStatsBadge;
    @FXML private Label kpiTotal, kpiPresents, kpiAbsents, kpiMontantJour;
    @FXML private Button enregistrerPointageButton, voirPhotoPointageButton;

    // Tab 2 (Fiches transmises par Responsable)
    @FXML private TableView<FichePresence> table;
    @FXML private TableView<LignePointage> ficheDetailTable;
    @FXML private TextField commentaire;
    @FXML private ComboBox<Ferme> fermeFiltre;
    @FXML private Button voirPhotoButton, sauverAjustementsButton, validerButton, retournerButton;

    private FichePresenceService fiches;
    private PresenceService presences;
    private FermeService fermes;
    private DocumentService documents;
    private OuvrierService ouvrierService;
    private ParametreSystemeService parametreSystemeService;

    private Map<Long, Ferme> fermesParId = Map.of();
    private Map<Long, Ouvrier> ouvriersParId = Map.of();
    private final ObservableList<LignePointage> toutesLignesPointage = FXCollections.observableArrayList();
    private final ObservableList<LignePointage> lignesFicheSelectionnee = FXCollections.observableArrayList();
    private ParametresTravailSnapshot paramsCourants;
    private FichePresence fichePointageCourante;
    private List<PhotoFiche> photosPointageCourantes = List.of();

    @FXML private void initialize() {
        datePointage.setValue(LocalDate.now());
        typeOuvrierFiltre.setItems(FXCollections.observableArrayList(
                "Tous les types", "Journalier", "Horaire", "Mensuel / Caporal"));
        typeOuvrierFiltre.getSelectionModel().selectFirst();

        configurerTablePointage();
        configurerTableFiches();
        configurerTableDetailFiche();

        fermePointage.valueProperty().addListener((o, a, b) -> chargerPointage());
        datePointage.valueProperty().addListener((o, a, b) -> chargerPointage());
        typeOuvrierFiltre.valueProperty().addListener((o, a, b) -> filtrerPointage());
    }

    private void configurerTablePointage() {
        pointageTable.setEditable(true);
        pointageTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<LignePointage, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().ouvrier().getCodeOuvrier()));
        colCode.setPrefWidth(85);

        TableColumn<LignePointage, String> colNom = new TableColumn<>("Ouvrier (ordre A→Z)");
        colNom.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().nomComplet()));
        colNom.setPrefWidth(185);

        TableColumn<LignePointage, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(d -> new SimpleStringProperty(libelleType(d.getValue().type())));
        colType.setPrefWidth(110);

        TableColumn<LignePointage, Boolean> colPresent = new TableColumn<>("Présent ?");
        colPresent.setCellValueFactory(d -> d.getValue().presentProperty());
        colPresent.setCellFactory(CheckBoxTableCell.forTableColumn(colPresent));
        colPresent.setEditable(true);
        colPresent.setPrefWidth(85);

        TableColumn<LignePointage, String> colHeures = new TableColumn<>("Heures faites");
        colHeures.setCellValueFactory(d -> d.getValue().heuresEffectueesProperty());
        colHeures.setCellFactory(HeuresPointageCell.forColumn(
                LignePointage::presentProperty,
                LignePointage::heuresEffectueesProperty,
                () -> true,
                () -> {
                    mettreAJourKpisPointage();
                    pointageTable.refresh();
                }));
        colHeures.setEditable(true);
        colHeures.setPrefWidth(115);

        TableColumn<LignePointage, String> colTaux = new TableColumn<>("Taux / Base");
        colTaux.setCellValueFactory(d -> new SimpleStringProperty(switch (d.getValue().type().toUpperCase(Locale.ROOT)) {
            case "HORAIRE" -> d.getValue().tauxApplique.stripTrailingZeros().toPlainString() + " DH/h";
            case "MENSUEL" -> d.getValue().tauxApplique.stripTrailingZeros().toPlainString() + " DH/mois";
            default -> d.getValue().tauxApplique.stripTrailingZeros().toPlainString() + " DH/j";
        }));
        colTaux.setPrefWidth(110);

        TableColumn<LignePointage, String> colStatut = new TableColumn<>("Statut horaire / Prime");
        colStatut.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().statutDetail()));
        colStatut.setPrefWidth(210);

        TableColumn<LignePointage, String> colMontant = new TableColumn<>("Salaire jour estimé");
        colMontant.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().montantLibelle()));
        colMontant.setPrefWidth(130);

        TableColumn<LignePointage, String> colObs = new TableColumn<>("Observation");
        colObs.setCellValueFactory(d -> d.getValue().observationProperty());
        colObs.setCellFactory(HeuresPointageCell.forTextColumn(
                LignePointage::observationProperty,
                () -> true,
                "Note…",
                null));
        colObs.setEditable(true);
        colObs.setPrefWidth(155);

        pointageTable.getColumns().setAll(colCode, colNom, colType, colPresent, colHeures, colTaux, colStatut, colMontant, colObs);
    }

    private void configurerTableFiches() {
        col(table, "Fiche", FichePresence::getIdFiche);
        col(table, "Ferme", f -> {
            Ferme ferme = f == null ? null : fermesParId.get(f.getIdFerme());
            return ferme == null ? (f == null ? "" : Objects.toString(f.getIdFerme(), "")) : ferme.getNomFerme();
        });
        col(table, "Date", FichePresence::getDateFiche);
        col(table, "Statut", FichePresence::getStatut);
        col(table, "Observation", FichePresence::getObservation);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> {
            lignesFicheSelectionnee.clear();
            voirPhotoButton.setDisable(f == null);
            boolean transmise = f != null && "TRANSMISE".equalsIgnoreCase(f.getStatut());
            boolean modifiableRH = f != null && !"VALIDEE".equalsIgnoreCase(f.getStatut());
            if (sauverAjustementsButton != null) sauverAjustementsButton.setDisable(!modifiableRH);
            validerButton.setDisable(!transmise);
            retournerButton.setDisable(!transmise);
            ficheDetailTable.setEditable(modifiableRH);
            if (f != null) chargerLignes(f);
        });
    }

    private void configurerTableDetailFiche() {
        ficheDetailTable.setItems(lignesFicheSelectionnee);
        ficheDetailTable.setEditable(true);
        ficheDetailTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<LignePointage, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().ouvrier() == null ? "" : Objects.toString(d.getValue().ouvrier().getCodeOuvrier(), "")));
        colCode.setPrefWidth(85);

        TableColumn<LignePointage, String> colNom = new TableColumn<>("Ouvrier");
        colNom.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().nomComplet()));
        colNom.setPrefWidth(210);

        TableColumn<LignePointage, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(d -> new SimpleStringProperty(libelleType(d.getValue().type())));
        colType.setPrefWidth(115);

        TableColumn<LignePointage, Boolean> colPresent = new TableColumn<>("Présent ?");
        colPresent.setCellValueFactory(d -> d.getValue().presentProperty());
        colPresent.setCellFactory(CheckBoxTableCell.forTableColumn(colPresent));
        colPresent.setEditable(true);
        colPresent.setPrefWidth(85);

        TableColumn<LignePointage, String> colHeures = new TableColumn<>("Heures déclarées");
        colHeures.setCellValueFactory(d -> d.getValue().heuresEffectueesProperty());
        colHeures.setCellFactory(HeuresPointageCell.forColumn(
                LignePointage::presentProperty,
                LignePointage::heuresEffectueesProperty,
                () -> {
                    FichePresence f = table.getSelectionModel().getSelectedItem();
                    return f != null && !"VALIDEE".equalsIgnoreCase(f.getStatut());
                },
                () -> ficheDetailTable.refresh()));
        colHeures.setEditable(true);
        colHeures.setPrefWidth(125);

        TableColumn<LignePointage, String> colStatut = new TableColumn<>("Statut horaire");
        colStatut.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().statutDetail()));
        colStatut.setPrefWidth(200);

        TableColumn<LignePointage, String> colObs = new TableColumn<>("Observation");
        colObs.setCellValueFactory(d -> d.getValue().observationProperty());
        colObs.setCellFactory(HeuresPointageCell.forTextColumn(
                LignePointage::observationProperty,
                () -> {
                    FichePresence f = table.getSelectionModel().getSelectedItem();
                    return f != null && !"VALIDEE".equalsIgnoreCase(f.getStatut());
                },
                "Note…",
                null));
        colObs.setEditable(true);
        colObs.setPrefWidth(175);

        ficheDetailTable.getColumns().setAll(colCode, colNom, colType, colPresent, colHeures, colStatut, colObs);
    }

    public void init(FichePresenceService f, PresenceService p, FermeService fermes,
                     DocumentService documents, Utilisateur u) {
        init(f, p, fermes, documents, null, null, u);
    }

    public void init(FichePresenceService f, PresenceService p, FermeService fermes,
                     DocumentService documents, OuvrierService ouvriers,
                     ParametreSystemeService paramsService, Utilisateur u) {
        this.fiches = f;
        this.presences = p;
        this.fermes = fermes;
        this.documents = documents;
        this.ouvrierService = ouvriers;
        this.parametreSystemeService = paramsService;
        this.acteur = u;
        executerEnArrierePlan(() -> {
            List<Ferme> disponibles = fermes.consulterFermes(Role.RH, null);
            List<FichePresence> feuilles = fiches.listerToutes(acteur);
            ParametresTravailSnapshot snap = loadParamsSafe();
            Map<Long, Ouvrier> mapOuvriers = chargerMapOuvriers(disponibles);
            return new ChargementInitial(disponibles, feuilles, snap, mapOuvriers);
        }, resultat -> {
            paramsCourants = resultat.params();
            afficherReglesAdmin(paramsCourants);
            Map<Long, Ferme> map = new HashMap<>();
            resultat.fermes().forEach(ferme -> map.put(ferme.getIdFerme(), ferme));
            fermesParId = Map.copyOf(map);
            ouvriersParId = resultat.ouvriersParId();
            fermeFiltre.setItems(FXCollections.observableArrayList(resultat.fermes()));
            fermePointage.setItems(FXCollections.observableArrayList(resultat.fermes()));
            table.refresh();
            table.getItems().setAll(resultat.fiches());
            if (!resultat.fermes().isEmpty()) {
                fermePointage.getSelectionModel().selectFirst();
            }
        });
    }

    private Map<Long, Ouvrier> chargerMapOuvriers(List<Ferme> disponibles) {
        Map<Long, Ouvrier> map = new HashMap<>();
        if (ouvrierService == null) return map;
        try {
            for (Ouvrier o : ouvrierService.listerTous()) {
                if (o.getIdOuvrier() != null) map.put(o.getIdOuvrier(), o);
            }
        } catch (RuntimeException e) {
            for (Ferme ferme : disponibles) {
                try {
                    for (Ouvrier o : ouvrierService.listerParFerme(ferme.getIdFerme())) {
                        if (o.getIdOuvrier() != null) map.put(o.getIdOuvrier(), o);
                    }
                } catch (RuntimeException ignored) {}
            }
        }
        return Map.copyOf(map);
    }

    private ParametresTravailSnapshot loadParamsSafe() {
        try {
            if (parametreSystemeService != null) return parametreSystemeService.getParametresTravailSnapshot();
        } catch (RuntimeException ignored) {}
        return new ParametresTravailSnapshot(
                ParametreSystemeService.DEFAULT_HEURE_DEBUT,
                ParametreSystemeService.DEFAULT_HEURE_FIN,
                ParametreSystemeService.DEFAULT_JOURS_REPOS,
                ParametreSystemeService.DEFAULT_PRIME_CABRAN,
                ParametreSystemeService.DEFAULT_ABSENCES_MAX_CABRAN,
                ParametreSystemeService.DEFAULT_TAUX_HORAIRE,
                ParametreSystemeService.DEFAULT_TAUX_JOURNALIER,
                ParametreSystemeService.DEFAULT_HEURES_TRAVAIL_JOUR
        );
    }

    private void afficherReglesAdmin(ParametresTravailSnapshot p) {
        if (p == null || reglesAdminLabel == null) return;
        reglesAdminLabel.setText(String.format(Locale.FRANCE,
                "Règles Admin actives : Horaire %s–%s · %.1fh/jour · Taux horaire : %s DH/h · Taux journalier défaut : %s DH/j · Prime Cabran : %s DH (max %d abs.)",
                p.heureDebutTravail(), p.heureFinTravail(), p.heuresTravailJour().doubleValue(),
                p.tauxHoraire().stripTrailingZeros().toPlainString(),
                p.tauxJournalier().stripTrailingZeros().toPlainString(),
                p.primeCabran().stripTrailingZeros().toPlainString(),
                p.nombreAbsencesMaxPrimeCabran()));
    }

    private void chargerPointage() {
        Ferme selected = fermePointage.getValue();
        LocalDate date = datePointage.getValue();
        if (selected == null || date == null || ouvrierService == null) return;
        executerEnArrierePlan(() -> {
            ParametresTravailSnapshot p = loadParamsSafe();
            List<Ouvrier> roster = ouvrierService.listerParFerme(selected.getIdFerme()).stream()
                    .filter(o -> "ACTIF".equalsIgnoreCase(o.getStatut()))
                    .sorted(Comparator.comparing((Ouvrier o) -> Objects.toString(o.getNom(), ""), String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(o -> Objects.toString(o.getPrenom(), ""), String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(o -> Objects.toString(o.getCodeOuvrier(), ""), String.CASE_INSENSITIVE_ORDER))
                    .toList();
            Map<Long, Presence> presExist = new HashMap<>();
            presences.listerParPeriode(date, date).forEach(pr -> presExist.put(pr.getIdOuvrier(), pr));

            YearMonth mois = YearMonth.from(date);
            Map<Long, Long> absMois = new HashMap<>();
            for (Presence pr : presences.listerParPeriode(mois.atDay(1), mois.atEndOfMonth())) {
                if ("ABSENT".equalsIgnoreCase(pr.getStatutPresence())
                        && !(pr.isAbsenceJustifiee() && pr.isJustificationAcceptee())
                        && !date.equals(pr.getDatePresence())) {
                    absMois.merge(pr.getIdOuvrier(), 1L, Long::sum);
                }
            }

            FichePresence ficheExistante = fiches.listerToutes(acteur).stream()
                    .filter(f -> selected.getIdFerme().equals(f.getIdFerme()) && date.equals(f.getDateFiche()))
                    .findFirst()
                    .orElse(null);
            List<PhotoFiche> photos = ficheExistante == null ? List.of() : chargerPhotosFiche(ficheExistante.getIdFiche());

            List<LignePointage> out = construireLignesPointage(roster, presExist, absMois, p, false);
            return new PointagePayload(p, out, ficheExistante, photos);
        }, payload -> {
            paramsCourants = payload.params();
            fichePointageCourante = payload.fiche();
            photosPointageCourantes = payload.photos();
            afficherReglesAdmin(paramsCourants);
            mettreAJourBoutonPhotoPointage();
            attacherListenersPresence(payload.lignes(), pointageTable, this::mettreAJourKpisPointage);
            toutesLignesPointage.setAll(payload.lignes());
            filtrerPointage();
        });
    }

    private List<LignePointage> construireLignesPointage(
            List<Ouvrier> roster,
            Map<Long, Presence> presExist,
            Map<Long, Long> absMois,
            ParametresTravailSnapshot p,
            boolean seulementExistantes) {
        List<LignePointage> out = new ArrayList<>();
        for (Ouvrier o : roster) {
            Presence ex = presExist.get(o.getIdOuvrier());
            if (seulementExistantes && ex == null) continue;
            String type = o.getTypeRemuneration() == null || o.getTypeRemuneration().isBlank()
                    ? "JOURNALIER" : o.getTypeRemuneration().toUpperCase(Locale.ROOT);
            BigDecimal taux = switch (type) {
                case "HORAIRE" -> p.tauxHoraire();
                case "MENSUEL" -> o.getSalaireMensuelFixe() != null ? o.getSalaireMensuelFixe() : BigDecimal.ZERO;
                default -> o.getTauxJournalier() != null ? o.getTauxJournalier() : p.tauxJournalier();
            };
            boolean estPresent = ex == null || !"ABSENT".equalsIgnoreCase(ex.getStatutPresence());
            BigDecimal heuresEff = ex != null && ex.getHeuresTravaillees() != null
                    ? ex.getHeuresTravaillees()
                    : (estPresent ? p.heuresTravailJour() : BigDecimal.ZERO);
            LignePointage lp = new LignePointage(o, type, taux, p.heuresTravailJour(),
                    absMois.getOrDefault(o.getIdOuvrier(), 0L),
                    p.nombreAbsencesMaxPrimeCabran(), p.primeCabran(),
                    estPresent, heuresEff,
                    ex != null ? ex.getHeureArrivee() : p.heureDebutTravail(),
                    ex != null ? ex.getHeureDepart() : p.heureFinTravail(),
                    ex != null ? ex.getObservation() : "");
            out.add(lp);
        }
        return out;
    }

    private void attacherListenersPresence(List<LignePointage> lignes, TableView<LignePointage> targetTable, Runnable onUpdate) {
        for (LignePointage lp : lignes) {
            lp.presentProperty().addListener((obs, oldV, newV) -> {
                if (newV && lp.heuresNumeriques().signum() <= 0) {
                    lp.heuresEffectueesProperty().set(lp.heuresRequises.stripTrailingZeros().toPlainString());
                } else if (!newV) {
                    lp.heuresEffectueesProperty().set("0");
                }
                if (onUpdate != null) onUpdate.run();
                if (targetTable != null) targetTable.refresh();
            });
        }
    }

    private void mettreAJourBoutonPhotoPointage() {
        if (voirPhotoPointageButton == null) return;
        if (photosPointageCourantes.isEmpty()) {
            voirPhotoPointageButton.setText("📷 Aucune photo");
            voirPhotoPointageButton.setDisable(fichePointageCourante == null);
        } else {
            voirPhotoPointageButton.setText("📷 Voir photo (" + photosPointageCourantes.size() + ")");
            voirPhotoPointageButton.setDisable(false);
        }
    }

    private void filtrerPointage() {
        String tf = typeOuvrierFiltre.getValue();
        List<LignePointage> filtres = toutesLignesPointage.stream()
                .filter(lp -> tf == null || "Tous les types".equals(tf)
                        || ("Journalier".equals(tf) && "JOURNALIER".equalsIgnoreCase(lp.type()))
                        || ("Horaire".equals(tf) && "HORAIRE".equalsIgnoreCase(lp.type()))
                        || ("Mensuel / Caporal".equals(tf) && "MENSUEL".equalsIgnoreCase(lp.type())))
                .toList();
        pointageTable.getItems().setAll(filtres);
        mettreAJourKpisPointage();
    }

    private void mettreAJourKpisPointage() {
        List<LignePointage> list = pointageTable.getItems();
        long total = list.size();
        long presents = list.stream().filter(lp -> lp.presentProperty().get()).count();
        long absents = total - presents;
        BigDecimal totalDh = list.stream().map(LignePointage::montantEstimeJour).reduce(BigDecimal.ZERO, BigDecimal::add);
        kpiTotal.setText(String.valueOf(total));
        kpiPresents.setText(String.valueOf(presents));
        kpiAbsents.setText(String.valueOf(absents));
        kpiMontantJour.setText(NumberFormat.getNumberInstance(Locale.FRANCE).format(totalDh) + " DH");
        pointageStatsBadge.setText(total + " ouvrier(s) affiché(s)");
    }

    @FXML private void toutPresent() {
        for (LignePointage lp : pointageTable.getItems()) {
            lp.presentProperty().set(true);
            if (lp.heuresNumeriques().signum() <= 0) {
                lp.heuresEffectueesProperty().set(lp.heuresRequises.stripTrailingZeros().toPlainString());
            }
        }
        mettreAJourKpisPointage();
        pointageTable.refresh();
    }

    @FXML private void toutAbsent() {
        for (LignePointage lp : pointageTable.getItems()) {
            lp.presentProperty().set(false);
            lp.heuresEffectueesProperty().set("0");
        }
        mettreAJourKpisPointage();
        pointageTable.refresh();
    }

    @FXML private void enregistrerPointage() {
        Ferme selected = fermePointage.getValue();
        LocalDate date = datePointage.getValue();
        List<LignePointage> items = List.copyOf(toutesLignesPointage);
        if (selected == null || date == null || items.isEmpty()) {
            AlertUtil.showError("Pointage", "Sélectionnez une ferme contenant des ouvriers actifs.");
            return;
        }
        if (!validerHeuresLignes(items)) return;

        ParametresTravailSnapshot p = paramsCourants != null ? paramsCourants : loadParamsSafe();
        executerEnArrierePlan(() -> {
            FichePresence fiche = fiches.creerOuRecupererFiche(selected.getIdFerme(), date, acteur.getIdUtilisateur());
            List<Presence> aSauver = convertirLignesEnPresences(fiche.getIdFiche(), date, items, p);
            presences.enregistrerPointageRH(fiche.getIdFiche(), aSauver, acteur);
            if ("BROUILLON".equalsIgnoreCase(fiche.getStatut()) || "RETOURNEE".equalsIgnoreCase(fiche.getStatut())) {
                fiches.transmettreFiche(fiche.getIdFiche(), acteur.getIdUtilisateur());
            }
            try {
                fiches.validerFiche(fiche.getIdFiche(), acteur);
            } catch (RuntimeException ignored) {}
            DashboardRefreshBus.notifyDataChanged();
            return aSauver.size();
        }, count -> {
            AlertUtil.showInfo("Pointage enregistré", count + " présence(s) enregistrée(s) et validée(s) pour " + selected.getNomFerme() + " (" + date + ").\nLes heures travaillées et les salaires ont été actualisés.");
            chargerPointage();
            filtrer();
        });
    }

    private boolean validerHeuresLignes(List<LignePointage> items) {
        for (LignePointage lp : items) {
            if (lp.presentProperty().get()) {
                BigDecimal h = lp.heuresNumeriques();
                if (h.compareTo(BigDecimal.ZERO) <= 0 || h.compareTo(BigDecimal.valueOf(24)) > 0) {
                    AlertUtil.showError("Heures invalides",
                            "Vérifiez les heures travaillées pour " + lp.nomComplet() + " (entre 0.25 et 24h).");
                    return false;
                }
            }
        }
        return true;
    }

    private List<Presence> convertirLignesEnPresences(Long idFiche, LocalDate date,
                                                      List<LignePointage> items,
                                                      ParametresTravailSnapshot p) {
        List<Presence> list = new ArrayList<>(items.size());
        for (LignePointage lp : items) {
            Presence pr = new Presence();
            pr.setIdFiche(idFiche);
            pr.setIdOuvrier(lp.ouvrier().getIdOuvrier());
            pr.setDatePresence(date);
            boolean present = lp.presentProperty().get();
            BigDecimal h = lp.heuresNumeriques();
            if (!present) {
                pr.setStatutPresence("ABSENT");
                pr.setHeuresTravaillees(BigDecimal.ZERO);
                pr.setHoraireComplet(false);
            } else if ("HORAIRE".equalsIgnoreCase(lp.type()) && h.compareTo(lp.heuresRequises) < 0) {
                pr.setStatutPresence("PARTIEL");
                pr.setHeuresTravaillees(h);
                pr.setHoraireComplet(false);
            } else {
                pr.setStatutPresence("PRESENT");
                pr.setHeuresTravaillees(h);
                pr.setHoraireComplet(h.compareTo(lp.heuresRequises) >= 0);
            }
            pr.setHeureDebutAppliquee(p.heureDebutTravail());
            pr.setHeureFinAppliquee(p.heureFinTravail());
            pr.setHeureArrivee(present ? p.heureDebutTravail() : null);
            pr.setHeureDepart(present ? p.heureDebutTravail().plusMinutes(Math.round(h.doubleValue() * 60)) : null);
            String obs = lp.observationProperty().get();
            pr.setObservation(obs == null || obs.isBlank() ? null : obs.trim());
            list.add(pr);
        }
        return list;
    }

    private static String libelleType(String type) {
        if (type == null) return "Journalier";
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "HORAIRE" -> "Horaire";
            case "MENSUEL" -> "Mensuel / Caporal";
            default -> "Journalier";
        };
    }

    // ---- Tab 2 (Fiches transmises par Responsable) ----
    @FXML private void filtrer() {
        Ferme selection = fermeFiltre.getValue();
        executerEnArrierePlan(() -> fiches.listerToutes(acteur).stream()
                .filter(f -> selection == null || Objects.equals(f.getIdFerme(), selection.getIdFerme()))
                .toList(), resultat -> {
            table.getItems().setAll(resultat);
            lignesFicheSelectionnee.clear();
        });
    }

    @FXML private void enregistrerAjustements() {
        FichePresence f;
        try { f = selection(table); }
        catch (RuntimeException e) { AlertUtil.showError("Présences", e.getMessage()); return; }
        if ("VALIDEE".equalsIgnoreCase(f.getStatut())) {
            AlertUtil.showError("Présences", "Une fiche déjà validée ne peut pas être modifiée ici.");
            return;
        }
        List<LignePointage> items = List.copyOf(lignesFicheSelectionnee);
        if (items.isEmpty() || !validerHeuresLignes(items)) return;

        ParametresTravailSnapshot p = paramsCourants != null ? paramsCourants : loadParamsSafe();
        executerEnArrierePlan(() -> {
            List<Presence> aSauver = convertirLignesEnPresences(f.getIdFiche(), f.getDateFiche(), items, p);
            presences.enregistrerPointageRH(f.getIdFiche(), aSauver, acteur);
            return aSauver.size();
        }, count -> {
            AlertUtil.showInfo("Ajustements enregistrés",
                    count + " ligne(s) mise(s) à jour pour la fiche #" + f.getIdFiche() + ".");
            chargerLignes(f);
            chargerPointage();
        });
    }

    @FXML private void valider() {
        FichePresence f;
        try { f = transmise(); }
        catch (RuntimeException e) { AlertUtil.showError("Présences", e.getMessage()); return; }
        List<LignePointage> items = List.copyOf(lignesFicheSelectionnee);
        if (!items.isEmpty() && !validerHeuresLignes(items)) return;
        ParametresTravailSnapshot p = paramsCourants != null ? paramsCourants : loadParamsSafe();
        Long id = f.getIdFiche();
        executerEnArrierePlan(() -> {
            if (!items.isEmpty()) {
                List<Presence> aSauver = convertirLignesEnPresences(id, f.getDateFiche(), items, p);
                presences.enregistrerPointageRH(id, aSauver, acteur);
            }
            fiches.validerFiche(id, acteur);
            DashboardRefreshBus.notifyDataChanged();
            return fiches.listerToutes(acteur);
        }, resultat -> {
            appliquerFiltre(resultat);
            chargerPointage();
        });
    }

    @FXML private void retourner() {
        Long id;
        String note;
        try {
            if (texte(commentaire).isEmpty()) throw new IllegalStateException("Le commentaire RH est obligatoire.");
            id = transmise().getIdFiche();
            note = texte(commentaire);
        } catch (RuntimeException e) { AlertUtil.showError("Présences", e.getMessage()); return; }
        executerEnArrierePlan(() -> {
            fiches.rejeterFiche(id, note, acteur);
            DashboardRefreshBus.notifyDataChanged();
            return fiches.listerToutes(acteur);
        }, this::appliquerFiltre);
    }

    @FXML private void voirPhotoPointage() {
        if (fichePointageCourante == null) {
            AlertUtil.showInfo("Photo Responsable",
                    "Aucune fiche transmise ou créée par le Responsable pour cette ferme et cette date.");
            return;
        }
        ouvrirDialogueVerificationPhoto(fichePointageCourante, List.copyOf(toutesLignesPointage), true);
    }

    @FXML private void voirPhoto() {
        FichePresence fiche;
        try { fiche = selection(table); }
        catch (RuntimeException e) { AlertUtil.showError("Présences", e.getMessage()); return; }
        ouvrirDialogueVerificationPhoto(fiche, List.copyOf(lignesFicheSelectionnee), false);
    }

    private void ouvrirDialogueVerificationPhoto(FichePresence fiche, List<LignePointage> lignesActuelles, boolean depuisOngletPointage) {
        Long idFiche = fiche.getIdFiche();
        executerEnArrierePlan(() -> {
            List<PhotoFiche> photos = chargerPhotosFiche(idFiche);
            List<LignePointage> lignesChargees = lignesActuelles.isEmpty()
                    ? chargerLignesPourFicheSync(fiche) : lignesActuelles;
            return new DonneesVerification(photos, lignesChargees);
        }, donnees -> afficherDialogueVerificationPhoto(fiche, donnees, depuisOngletPointage));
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

    private void chargerLignes(FichePresence fiche) {
        executerEnArrierePlan(() -> chargerLignesPourFicheSync(fiche), resultat -> {
            attacherListenersPresence(resultat, ficheDetailTable, null);
            lignesFicheSelectionnee.setAll(resultat);
        });
    }

    private List<LignePointage> chargerLignesPourFicheSync(FichePresence fiche) {
        ParametresTravailSnapshot p = paramsCourants != null ? paramsCourants : loadParamsSafe();
        List<Presence> presencesFiche = presences.listerParFiche(fiche.getIdFiche());
        Map<Long, Presence> parOuvrier = new HashMap<>();
        List<Ouvrier> roster = new ArrayList<>();
        for (Presence pr : presencesFiche) {
            parOuvrier.put(pr.getIdOuvrier(), pr);
            Ouvrier o = ouvriersParId.get(pr.getIdOuvrier());
            if (o == null && ouvrierService != null) {
                try { o = ouvrierService.trouverParId(pr.getIdOuvrier()).orElse(null); } catch (RuntimeException ignored) {}
            }
            if (o == null) {
                o = new Ouvrier();
                o.setIdOuvrier(pr.getIdOuvrier());
                o.setCodeOuvrier("OUV-" + pr.getIdOuvrier());
                o.setNom("Ouvrier #" + pr.getIdOuvrier());
                o.setPrenom("");
                o.setTypeRemuneration("JOURNALIER");
            }
            roster.add(o);
        }
        roster.sort(Comparator.comparing((Ouvrier o) -> Objects.toString(o.getNom(), ""), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(o -> Objects.toString(o.getPrenom(), ""), String.CASE_INSENSITIVE_ORDER));
        return construireLignesPointage(roster, parOuvrier, Map.of(), p, true);
    }

    private List<PhotoFiche> chargerPhotosFiche(Long idFiche) {
        if (documents == null || idFiche == null || acteur == null) return List.of();
        return documents.getDocumentsForEntity(acteur.getIdUtilisateur(), "FICHE_PRESENCE", idFiche)
                .stream()
                .map(doc -> {
                    try {
                        Path p = documents.getDocumentPath(acteur.getIdUtilisateur(), doc.getIdDocument()).orElse(null);
                        return p == null ? null : new PhotoFiche(doc.getNomFichier(), p);
                    } catch (RuntimeException e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();
    }

    private void afficherDialogueVerificationPhoto(FichePresence fiche, DonneesVerification donnees, boolean depuisOngletPointage) {
        ImageView image = new ImageView();
        image.setPreserveRatio(true);
        image.setFitWidth(540);
        ScrollPane scrollImage = new ScrollPane(image);
        scrollImage.setFitToWidth(false);
        scrollImage.setPrefSize(560, 410);

        Label etatImage = new Label(donnees.photos().isEmpty()
                ? "Aucune photo n'est jointe à cette fiche." : "Sélectionnez une photo à consulter.");
        ComboBox<PhotoFiche> choixPhoto = new ComboBox<>(FXCollections.observableArrayList(donnees.photos()));
        choixPhoto.setPromptText("Photos envoyées par le Responsable");
        choixPhoto.setMaxWidth(Double.MAX_VALUE);
        choixPhoto.valueProperty().addListener((obs, avant, photo) -> {
            if (photo == null) return;
            try {
                image.setImage(new Image(photo.chemin().toUri().toString(), false));
                image.setFitWidth(540);
                etatImage.setText(photo.nom());
            } catch (RuntimeException e) {
                image.setImage(null);
                etatImage.setText("Impossible d'afficher cette photo.");
            }
        });
        if (!donnees.photos().isEmpty()) choixPhoto.getSelectionModel().selectFirst();

        Button zoomIn = new Button("Zoom +");
        zoomIn.setOnAction(e -> image.setFitWidth(Math.min(1800, image.getFitWidth() * 1.25)));
        Button zoomOut = new Button("Zoom -");
        zoomOut.setOnAction(e -> image.setFitWidth(Math.max(300, image.getFitWidth() * 0.8)));
        Button zoomReset = new Button("Ajuster");
        zoomReset.setOnAction(e -> image.setFitWidth(540));
        HBox zoomBar = new HBox(8, choixPhoto, zoomIn, zoomOut, zoomReset);
        HBox.setHgrow(choixPhoto, Priority.ALWAYS);

        VBox panneauImage = new VBox(8, zoomBar, scrollImage, etatImage);
        panneauImage.setPrefWidth(560);

        TableView<LignePointage> tableVerif = new TableView<>(FXCollections.observableArrayList(donnees.lignes()));
        boolean modifiable = depuisOngletPointage || !"VALIDEE".equalsIgnoreCase(fiche.getStatut());
        tableVerif.setEditable(modifiable);
        tableVerif.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<LignePointage, String> colOuv = new TableColumn<>("Ouvrier");
        colOuv.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().nomComplet()));
        colOuv.setPrefWidth(165);

        TableColumn<LignePointage, Boolean> colPres = new TableColumn<>("Présent");
        colPres.setCellValueFactory(d -> d.getValue().presentProperty());
        colPres.setCellFactory(CheckBoxTableCell.forTableColumn(colPres));
        colPres.setEditable(modifiable);
        colPres.setPrefWidth(65);

        TableColumn<LignePointage, String> colHrs = new TableColumn<>("Heures");
        colHrs.setCellValueFactory(d -> d.getValue().heuresEffectueesProperty());
        colHrs.setCellFactory(HeuresPointageCell.forColumn(
                LignePointage::presentProperty,
                LignePointage::heuresEffectueesProperty,
                () -> modifiable,
                tableVerif::refresh));
        colHrs.setEditable(modifiable);
        colHrs.setPrefWidth(80);

        TableColumn<LignePointage, String> colSt = new TableColumn<>("Statut");
        colSt.setCellValueFactory(d -> new SimpleStringProperty(
                HeuresPointageCell.formatStatutHoraire(
                        d.getValue().presentProperty().get(),
                        d.getValue().heuresNumeriques(),
                        d.getValue().heuresRequises())));
        colSt.setPrefWidth(155);

        tableVerif.getColumns().setAll(colOuv, colPres, colHrs, colSt);
        attacherListenersPresence(donnees.lignes(), tableVerif, null);

        Button sauverBtn = new Button("Enregistrer les heures vérifiées");
        sauverBtn.getStyleClass().add("dash-btn-green");
        sauverBtn.setDisable(!modifiable || donnees.lignes().isEmpty());
        sauverBtn.setOnAction(e -> {
            if (!validerHeuresLignes(donnees.lignes())) return;
            ParametresTravailSnapshot p = paramsCourants != null ? paramsCourants : loadParamsSafe();
            executerEnArrierePlan(() -> {
                List<Presence> aSauver = convertirLignesEnPresences(
                        fiche.getIdFiche(), fiche.getDateFiche(), donnees.lignes(), p);
                presences.enregistrerPointageRH(fiche.getIdFiche(), aSauver, acteur);
                return aSauver.size();
            }, count -> {
                AlertUtil.showInfo("Vérification enregistrée",
                        count + " ligne(s) enregistrée(s) après vérification de la photo.");
                pointageTable.refresh();
                mettreAJourKpisPointage();
                ficheDetailTable.refresh();
            });
        });

        VBox panneauPresences = new VBox(8,
                new Label("Vérification des ouvriers & heures (comparez avec la photo)"),
                tableVerif,
                sauverBtn);
        VBox.setVgrow(tableVerif, Priority.ALWAYS);
        panneauPresences.setPrefWidth(480);

        HBox contenu = new HBox(14, panneauImage, panneauPresences);
        contenu.setPrefSize(1070, 500);
        HBox.setHgrow(panneauImage, Priority.ALWAYS);

        Dialog<Void> dialogue = new Dialog<>();
        Ferme ferme = fermesParId.get(fiche.getIdFerme());
        String nomFerme = ferme == null ? "Ferme " + fiche.getIdFerme() : ferme.getNomFerme();
        dialogue.setTitle("Vérification photo · " + nomFerme);
        dialogue.setHeaderText(nomFerme + " · Date : " + Objects.toString(fiche.getDateFiche(), "")
                + " · Statut fiche : " + Objects.toString(fiche.getStatut(), ""));
        dialogue.getDialogPane().setContent(contenu);
        dialogue.getDialogPane().getButtonTypes().setAll(ButtonType.CLOSE);
        dialogue.showAndWait();
    }

    private record ChargementInitial(List<Ferme> fermes, List<FichePresence> fiches,
                                    ParametresTravailSnapshot params, Map<Long, Ouvrier> ouvriersParId) { }
    private record PointagePayload(ParametresTravailSnapshot params, List<LignePointage> lignes,
                                   FichePresence fiche, List<PhotoFiche> photos) { }
    private record PhotoFiche(String nom, Path chemin) { @Override public String toString() { return nom; } }
    private record DonneesVerification(List<PhotoFiche> photos, List<LignePointage> lignes) { }
}
