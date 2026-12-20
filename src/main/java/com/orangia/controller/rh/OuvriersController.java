package com.orangia.controller.rh;

import com.orangia.dao.impl.TarifOuvrierDAOImpl;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Ferme;
import com.orangia.model.Ouvrier;
import com.orangia.model.Role;
import com.orangia.model.TarifOuvrier;
import com.orangia.model.Utilisateur;
import com.orangia.service.AffectationService;
import com.orangia.service.FermeService;
import com.orangia.service.OuvrierService;
import com.orangia.util.DashboardRefreshBus;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class OuvriersController extends BaseRH {
    private record DonneesPersonnel(List<Ferme> fermes, List<Ouvrier> ouvriers,
                                    Map<Long, AffectationOuvrier> affectationsActives) { }
    private record Option(String libelle, String valeurBase) {
        @Override public String toString() { return libelle; }
    }

    @FXML private TableView<Ouvrier> table;
    @FXML private TextField code, nom, prenom, cin, poste, telephone, recherche;
    @FXML private TextField montantRemuneration, ribBancaire;
    @FXML private Label montantLabel, statsLabel;
    @FXML private ComboBox<Option> contrat, categorie, typeRemuneration, modePaiement, typeFiltre;
    @FXML private ComboBox<Ferme> fermeFiltre, fermeCreation;
    @FXML private DatePicker embauche;
    @FXML private Button transfererButton;
    @FXML private Label messageLabel;

    private OuvrierService service;
    private AffectationService affectationService;
    private FermeService fermeService;
    private List<Ouvrier> tous = List.of();
    private List<Ferme> toutesLesFermes = List.of();
    private Map<Long, AffectationOuvrier> affectationsActives = Map.of();
    private Map<Long, Ferme> fermesParId = Map.of();

    @FXML private void initialize() {
        contrat.setItems(FXCollections.observableArrayList(
                new Option("Journalier", "JOURNALIER"),
                new Option("Temporaire", "TEMPORAIRE"),
                new Option("Permanent", "PERMANENT")));
        contrat.getSelectionModel().select(2);
        categorie.setItems(FXCollections.observableArrayList(
                new Option("Ouvrier standard", "NORMAL"),
                new Option("Cabran / Caporal", "CABRAN"),
                new Option("Naïb", "NAIB")));
        categorie.getSelectionModel().selectFirst();
        typeRemuneration.setItems(FXCollections.observableArrayList(
                new Option("Journalier (à la journée)", "JOURNALIER"),
                new Option("Horaire (taux admin DH/h)", "HORAIRE"),
                new Option("Mensuel / Caporal (fixe + prime)", "MENSUEL")));
        typeRemuneration.getSelectionModel().selectFirst();
        typeFiltre.setItems(FXCollections.observableArrayList(
                new Option("Tous les types", "ALL"),
                new Option("Journalier", "JOURNALIER"),
                new Option("Horaire", "HORAIRE"),
                new Option("Mensuel / Caporal", "MENSUEL")));
        typeFiltre.getSelectionModel().selectFirst();
        modePaiement.setItems(FXCollections.observableArrayList(
                new Option("Espèces", "ESPECE"),
                new Option("Virement RIB bancaire", "VIREMENT_RIB")));
        modePaiement.getSelectionModel().selectFirst();

        typeRemuneration.valueProperty().addListener((o, a, b) -> adapterChampMontant());
        modePaiement.valueProperty().addListener((o, a, b) -> adapterChampRib());
        adapterChampMontant();
        adapterChampRib();

        col(table, "Code", Ouvrier::getCodeOuvrier);
        col(table, "Nom & Prénom", o -> (Objects.toString(o.getNom(), "") + " " + Objects.toString(o.getPrenom(), "")).trim());
        col(table, "CIN", Ouvrier::getCin);
        col(table, "Poste", Ouvrier::getPoste);
        col(table, "Type", o -> libelleType(o.getTypeRemuneration()));
        col(table, "Catégorie", Ouvrier::getCategorieOuvrier);
        col(table, "Salaire / Taux", this::libelleRemuneration);
        col(table, "Paiement", o -> "VIREMENT_RIB".equalsIgnoreCase(o.getModePaiementDefaut()) ? "Virement RIB" : "Espèces");
        col(table, "RIB", Ouvrier::getRibMasque);
        col(table, "Ferme", o -> nomFermeCourante(o.getIdOuvrier()));
        col(table, "Statut", Ouvrier::getStatut);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        recherche.textProperty().addListener((o, a, b) -> filtrer());
        fermeFiltre.valueProperty().addListener((o, a, b) -> filtrer());
        typeFiltre.valueProperty().addListener((o, a, b) -> filtrer());
        table.getSelectionModel().selectedItemProperty().addListener((o, ancien, selection) -> {
            transfererButton.setDisable(selection == null);
            if (selection == null) return;
            code.setText(selection.getCodeOuvrier());
            nom.setText(selection.getNom());
            prenom.setText(selection.getPrenom());
            cin.setText(selection.getCin());
            poste.setText(selection.getPoste());
            selectionner(contrat, selection.getTypeContrat());
            selectionner(categorie, selection.getCategorieOuvrier());
            selectionner(typeRemuneration, selection.getTypeRemuneration() != null ? selection.getTypeRemuneration() : "JOURNALIER");
            selectionner(modePaiement, selection.getModePaiementDefaut() != null ? selection.getModePaiementDefaut() : "ESPECE");
            if ("MENSUEL".equalsIgnoreCase(selection.getTypeRemuneration()) && selection.getSalaireMensuelFixe() != null) {
                montantRemuneration.setText(selection.getSalaireMensuelFixe().stripTrailingZeros().toPlainString());
            } else if ("JOURNALIER".equalsIgnoreCase(selection.getTypeRemuneration()) && selection.getTauxJournalier() != null) {
                montantRemuneration.setText(selection.getTauxJournalier().stripTrailingZeros().toPlainString());
            } else {
                montantRemuneration.clear();
            }
            ribBancaire.setText(selection.getRibBancaire() == null ? "" : selection.getRibBancaire());
            telephone.setText(selection.getTelephone());
            embauche.setValue(selection.getDateEmbauche());
            adapterChampMontant();
            adapterChampRib();
        });
        transfererButton.setDisable(true);
    }

    private void adapterChampMontant() {
        String t = valeurBase(typeRemuneration);
        if ("HORAIRE".equalsIgnoreCase(t)) {
            montantLabel.setText("Taux horaire (auto Admin)");
            montantRemuneration.setDisable(true);
            montantRemuneration.setPromptText("Configuré dans Paramètres Admin");
        } else if ("MENSUEL".equalsIgnoreCase(t)) {
            montantLabel.setText("Salaire mensuel fixe (DH) *");
            montantRemuneration.setDisable(false);
            montantRemuneration.setPromptText("ex. 3000");
        } else {
            montantLabel.setText("Taux journalier (DH/jour)");
            montantRemuneration.setDisable(false);
            montantRemuneration.setPromptText("ex. 120 (sinon défaut Admin)");
        }
    }

    private void adapterChampRib() {
        boolean virement = "VIREMENT_RIB".equalsIgnoreCase(valeurBase(modePaiement));
        ribBancaire.setDisable(!virement);
        if (!virement) {
            ribBancaire.setPromptText("Non requis pour Espèces");
        } else {
            ribBancaire.setPromptText("24 chiffres (ex. 230810123456789012345678)");
        }
    }

    public void init(OuvrierService s, AffectationService affectations, FermeService fermes, Utilisateur u) {
        service = Objects.requireNonNull(s);
        affectationService = Objects.requireNonNull(affectations);
        fermeService = Objects.requireNonNull(fermes);
        acteur = Objects.requireNonNull(u);
        charger();
    }

    private void charger() { executerEnArrierePlan(this::chargerDonnees, this::afficher); }

    private DonneesPersonnel chargerDonnees() {
        List<Ferme> fermes = fermeService.consulterFermes(Role.RH, null);
        List<Ouvrier> ouvriers = service.listerTous().stream()
                .sorted(Comparator.comparing((Ouvrier o) -> Objects.toString(o.getNom(), ""), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(o -> Objects.toString(o.getPrenom(), ""), String.CASE_INSENSITIVE_ORDER))
                .toList();
        Map<Long, AffectationOuvrier> actives = new HashMap<>();
        LocalDate aujourdhui = LocalDate.now();
        for (Ouvrier ouvrier : ouvriers) {
            affectationService.consulterAffectationActive(ouvrier.getIdOuvrier(), aujourdhui, Role.RH)
                    .ifPresent(a -> actives.put(ouvrier.getIdOuvrier(), a));
        }
        return new DonneesPersonnel(fermes, ouvriers, actives);
    }

    private void afficher(DonneesPersonnel donnees) {
        toutesLesFermes = donnees.fermes();
        tous = donnees.ouvriers();
        affectationsActives = Map.copyOf(donnees.affectationsActives());
        Map<Long, Ferme> map = new HashMap<>();
        toutesLesFermes.forEach(f -> map.put(f.getIdFerme(), f));
        fermesParId = Map.copyOf(map);
        fermeFiltre.setItems(FXCollections.observableArrayList(toutesLesFermes));
        fermeCreation.setItems(FXCollections.observableArrayList(toutesLesFermes.stream()
                .filter(f -> "ACTIVE".equalsIgnoreCase(f.getStatut())).toList()));
        filtrer();
        messageLabel.setText(tous.size() + " ouvrier(s) · " + toutesLesFermes.size() + " ferme(s)");
    }

    @FXML private void filtrer() {
        String q = recherche.getText() == null ? "" : recherche.getText().trim().toLowerCase(Locale.ROOT);
        Ferme fermeSelectionnee = fermeFiltre.getValue();
        Long idFerme = fermeSelectionnee == null ? null : fermeSelectionnee.getIdFerme();
        String tf = valeurBase(typeFiltre);
        List<Ouvrier> filtres = tous.stream()
                .filter(o -> idFerme == null || idFerme.equals(idFermeCourante(o.getIdOuvrier())))
                .filter(o -> tf == null || "ALL".equals(tf)
                        || tf.equalsIgnoreCase(Objects.toString(o.getTypeRemuneration(), "JOURNALIER")))
                .filter(o -> (Objects.toString(o.getCodeOuvrier(), "") + " "
                        + Objects.toString(o.getNom(), "") + " "
                        + Objects.toString(o.getPrenom(), "") + " "
                        + Objects.toString(o.getCin(), "") + " "
                        + Objects.toString(o.getRibBancaire(), "")).toLowerCase(Locale.ROOT).contains(q))
                .toList();
        table.getItems().setAll(filtres);
        if (statsLabel != null) {
            long ribCount = filtres.stream().filter(o -> "VIREMENT_RIB".equalsIgnoreCase(o.getModePaiementDefaut())).count();
            statsLabel.setText(filtres.size() + " affiché(s) · " + ribCount + " Virement RIB · " + (filtres.size() - ribCount) + " Espèces");
        }
    }

    @FXML private void creer() {
        Ouvrier nouveau;
        Ferme fermeInitiale = fermeCreation.getValue();
        try {
            nouveau = remplir(new Ouvrier());
            if (fermeInitiale == null || !"ACTIVE".equalsIgnoreCase(fermeInitiale.getStatut()))
                throw new IllegalStateException("Sélectionnez une ferme active pour affecter l’ouvrier.");
            if (acteur.getRole() != Role.RH) throw new SecurityException("Action réservée au service RH.");
        } catch (RuntimeException e) {
            com.orangia.util.AlertUtil.showError("Ouvriers", e.getMessage());
            return;
        }
        executerEnArrierePlan(() -> {
            Ouvrier cree = service.creerOuvrier(nouveau);
            AffectationOuvrier affectation = new AffectationOuvrier();
            affectation.setIdOuvrier(cree.getIdOuvrier());
            affectation.setIdFerme(fermeInitiale.getIdFerme());
            affectation.setDateDebut(nouveau.getDateEmbauche());
            affectation.setMotif("Affectation initiale à la création");
            affectation.setCreePar(acteur.getIdUtilisateur());
            affectationService.affecterOuvrier(affectation, Role.RH);
            synchroniserTarif(cree);
            DashboardRefreshBus.notifyDataChanged();
            return chargerDonnees();
        }, donnees -> {
            afficher(donnees);
            messageLabel.setText("Ouvrier créé et affecté à " + fermeInitiale.getNomFerme() + ".");
            viderFormulaire();
        });
    }

    @FXML private void modifier() {
        Long id;
        Ouvrier formulaire;
        try {
            id = selection(table).getIdOuvrier();
            formulaire = remplir(new Ouvrier());
        } catch (RuntimeException e) {
            com.orangia.util.AlertUtil.showError("Ouvriers", e.getMessage());
            return;
        }
        executerEnArrierePlan(() -> {
            Ouvrier ouvrier = service.trouverParId(id).orElseThrow();
            appliquer(formulaire, ouvrier);
            service.modifierOuvrier(ouvrier);
            synchroniserTarif(ouvrier);
            DashboardRefreshBus.notifyDataChanged();
            return chargerDonnees();
        }, donnees -> {
            afficher(donnees);
            messageLabel.setText("Fiche ouvrier mise à jour.");
        });
    }

    private void synchroniserTarif(Ouvrier o) {
        String mode = o.getTypeRemuneration() == null ? "JOURNALIER" : o.getTypeRemuneration().toUpperCase(Locale.ROOT);
        BigDecimal montant = switch (mode) {
            case "MENSUEL" -> o.getSalaireMensuelFixe();
            case "JOURNALIER" -> o.getTauxJournalier();
            default -> null;
        };
        if (montant != null && montant.signum() > 0) {
            try {
                TarifOuvrier tarif = new TarifOuvrier();
                tarif.setIdOuvrier(o.getIdOuvrier());
                tarif.setModeRemuneration(mode);
                tarif.setMontant(montant);
                tarif.setDateDebut(o.getDateEmbauche() != null ? o.getDateEmbauche() : LocalDate.now());
                new TarifOuvrierDAOImpl().save(tarif);
            } catch (RuntimeException ignored) {
                // Tarif optionnel si déjà créé manuellement ou conflit.
            }
        }
    }

    @FXML private void desactiver() { statut("INACTIF"); }
    @FXML private void reactiver() { statut("ACTIF"); }

    @FXML private void ouvrirTransfert() {
        Ouvrier selection;
        try { selection = selection(table); }
        catch (RuntimeException e) {
            com.orangia.util.AlertUtil.showError("Transfert", e.getMessage());
            return;
        }
        Long idFermeActuelle = idFermeCourante(selection.getIdOuvrier());
        List<Ferme> destinations = toutesLesFermes.stream()
                .filter(f -> "ACTIVE".equalsIgnoreCase(f.getStatut()))
                .filter(f -> !Objects.equals(f.getIdFerme(), idFermeActuelle))
                .toList();
        if (destinations.isEmpty()) {
            com.orangia.util.AlertUtil.showError("Transfert", "Aucune autre ferme active n’est disponible.");
            return;
        }
        ComboBox<Ferme> fermeDestination = new ComboBox<>(FXCollections.observableArrayList(destinations));
        fermeDestination.setPromptText("Ferme de destination");
        DatePicker dateTransfert = new DatePicker(LocalDate.now());
        TextField motifTransfert = new TextField();
        motifTransfert.setPromptText("Motif (facultatif)");
        Dialog<ButtonType> dialogue = new Dialog<>();
        dialogue.setTitle("Transférer un ouvrier");
        dialogue.setHeaderText("Choisir une ferme pour " + selection.getPrenom() + " " + selection.getNom());
        dialogue.getDialogPane().setContent(new VBox(10,
                new Label("Ferme disponible"), fermeDestination,
                new Label("Date d’effet"), dateTransfert, motifTransfert));
        dialogue.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button confirmer = (Button) dialogue.getDialogPane().lookupButton(ButtonType.OK);
        confirmer.setText("Confirmer le transfert");
        if (dialogue.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        Ferme destination = fermeDestination.getValue();
        LocalDate date = dateTransfert.getValue();
        if (destination == null || date == null || date.isBefore(LocalDate.now())) {
            com.orangia.util.AlertUtil.showError("Transfert",
                    "Choisissez une ferme et une date valide (aujourd’hui ou ultérieure).");
            return;
        }
        AffectationOuvrier actuelle = affectationsActives.get(selection.getIdOuvrier());
        if (actuelle != null && actuelle.getDateDebut() != null && !date.isAfter(actuelle.getDateDebut())) {
            com.orangia.util.AlertUtil.showError("Transfert",
                    "La date doit être postérieure au début de l’affectation actuelle.");
            return;
        }
        String motifValeur = motifTransfert.getText() == null ? "" : motifTransfert.getText().trim();
        transfererButton.setDisable(true);
        taskRunner.submit(() -> {
            affectationService.transfererOuvrier(selection.getIdOuvrier(), destination.getIdFerme(),
                    date, motifValeur, acteur.getIdUtilisateur(), Role.RH);
            DashboardRefreshBus.notifyDataChanged();
            return chargerDonnees();
        }, donnees -> {
            afficher(donnees);
            messageLabel.setText("Transfert confirmé vers " + destination.getNomFerme() + ".");
        }, erreur -> {
            transfererButton.setDisable(false);
            com.orangia.util.AlertUtil.showError("Transfert",
                    erreur == null || erreur.getMessage() == null ? "Le transfert a échoué." : erreur.getMessage());
        });
    }

    private void statut(String statut) {
        Long id;
        try { id = selection(table).getIdOuvrier(); }
        catch (RuntimeException e) {
            com.orangia.util.AlertUtil.showError("Ouvriers", e.getMessage());
            return;
        }
        executerEnArrierePlan(() -> {
            service.changerStatut(id, statut);
            DashboardRefreshBus.notifyDataChanged();
            return chargerDonnees();
        }, this::afficher);
    }

    private void viderFormulaire() {
        code.clear(); nom.clear(); prenom.clear(); cin.clear(); poste.clear(); telephone.clear();
        montantRemuneration.clear(); ribBancaire.clear();
        embauche.setValue(null);
        categorie.getSelectionModel().selectFirst();
        contrat.getSelectionModel().select(2);
        typeRemuneration.getSelectionModel().selectFirst();
        modePaiement.getSelectionModel().selectFirst();
        fermeCreation.getSelectionModel().clearSelection();
    }

    private Ouvrier remplir(Ouvrier o) {
        o.setCodeOuvrier(valeur(code)); o.setNom(valeur(nom)); o.setPrenom(valeur(prenom));
        o.setCin(valeur(cin)); o.setPoste(valeur(poste));
        o.setTypeContrat(valeurBase(contrat)); o.setCategorieOuvrier(valeurBase(categorie));
        o.setTelephone(valeur(telephone)); o.setDateEmbauche(embauche.getValue());
        String typeRem = valeurBase(typeRemuneration);
        o.setTypeRemuneration(typeRem != null ? typeRem : "JOURNALIER");
        String rawMontant = valeur(montantRemuneration);
        if ("MENSUEL".equalsIgnoreCase(o.getTypeRemuneration())) {
            if (rawMontant == null) {
                throw new IllegalStateException("Saisissez le salaire mensuel fixe pour un ouvrier Mensuel / Caporal (ex. 3000 DH).");
            }
            o.setSalaireMensuelFixe(new BigDecimal(rawMontant.replace(',', '.')));
            o.setTauxJournalier(null);
        } else if ("JOURNALIER".equalsIgnoreCase(o.getTypeRemuneration())) {
            o.setTauxJournalier(rawMontant == null ? null : new BigDecimal(rawMontant.replace(',', '.')));
            o.setSalaireMensuelFixe(null);
        } else {
            o.setSalaireMensuelFixe(null);
            o.setTauxJournalier(null);
        }
        String mode = valeurBase(modePaiement);
        o.setModePaiementDefaut(mode != null ? mode : "ESPECE");
        o.setRibBancaire(valeur(ribBancaire));
        return o;
    }

    private String libelleRemuneration(Ouvrier o) {
        String t = o.getTypeRemuneration() == null ? "JOURNALIER" : o.getTypeRemuneration().toUpperCase(Locale.ROOT);
        return switch (t) {
            case "MENSUEL" -> o.getSalaireMensuelFixe() != null ? o.getSalaireMensuelFixe().stripTrailingZeros().toPlainString() + " DH/mois" : "À définir";
            case "HORAIRE" -> "Taux Admin (DH/h)";
            default -> o.getTauxJournalier() != null ? o.getTauxJournalier().stripTrailingZeros().toPlainString() + " DH/jour" : "Défaut Admin";
        };
    }

    private static String libelleType(String type) {
        if (type == null) return "Journalier";
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "HORAIRE" -> "Horaire";
            case "MENSUEL" -> "Mensuel / Caporal";
            default -> "Journalier";
        };
    }

    private static String valeur(TextField f) {
        return f.getText() == null || f.getText().isBlank() ? null : texte(f);
    }
    private static String valeurBase(ComboBox<Option> choix) {
        return choix.getValue() == null ? null : choix.getValue().valeurBase();
    }
    private static void selectionner(ComboBox<Option> choix, String base) {
        choix.setValue(choix.getItems().stream()
                .filter(option -> Objects.equals(option.valeurBase(), base)).findFirst().orElse(null));
    }
    private String nomFermeCourante(Long idOuvrier) {
        Long idFerme = idFermeCourante(idOuvrier);
        Ferme ferme = idFerme == null ? null : fermesParId.get(idFerme);
        return ferme == null ? "Non affecté" : ferme.getNomFerme();
    }
    private Long idFermeCourante(Long idOuvrier) {
        AffectationOuvrier affectation = affectationsActives.get(idOuvrier);
        return affectation == null ? null : affectation.getIdFerme();
    }
    private static void appliquer(Ouvrier source, Ouvrier cible) {
        cible.setCodeOuvrier(source.getCodeOuvrier()); cible.setNom(source.getNom());
        cible.setPrenom(source.getPrenom()); cible.setCin(source.getCin());
        cible.setPoste(source.getPoste()); cible.setTypeContrat(source.getTypeContrat());
        cible.setCategorieOuvrier(source.getCategorieOuvrier());
        cible.setTelephone(source.getTelephone()); cible.setDateEmbauche(source.getDateEmbauche());
        cible.setTypeRemuneration(source.getTypeRemuneration());
        cible.setSalaireMensuelFixe(source.getSalaireMensuelFixe());
        cible.setTauxJournalier(source.getTauxJournalier());
        cible.setModePaiementDefaut(source.getModePaiementDefaut());
        cible.setRibBancaire(source.getRibBancaire());
    }
}
