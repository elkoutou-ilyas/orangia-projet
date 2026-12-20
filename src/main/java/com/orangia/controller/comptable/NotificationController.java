package com.orangia.controller.comptable;

import com.orangia.model.Ferme;
import com.orangia.model.Notification;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.NotificationService;
import com.orangia.service.NotificationService.DestinataireOption;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public class NotificationController implements TaskScopedController {

    private record NotificationsChargees(
            List<Notification> recues,
            List<Notification> envoyees,
            int nonLues,
            List<DestinataireOption> destinataires,
            Map<Long, String> fermesParId
    ) {}

    private record TypeVisuel(String code, String libelle, String badgeStyle, String rowAccentStyle) {}

    private static final List<TypeVisuel> TYPES_VISUELS = List.of(
            new TypeVisuel("INFO", "Information",
                    "-fx-background-color: #E0F2FE; -fx-text-fill: #0369A1; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3 9; -fx-background-radius: 12;",
                    "-fx-border-color: #0EA5E9; -fx-border-width: 0 0 0 4;"),
            new TypeVisuel("URGENT", "Urgent",
                    "-fx-background-color: #FEE2E2; -fx-text-fill: #B91C1C; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3 9; -fx-background-radius: 12;",
                    "-fx-border-color: #DC2626; -fx-border-width: 0 0 0 4;"),
            new TypeVisuel("ALERTE", "Alerte",
                    "-fx-background-color: #FEF3C7; -fx-text-fill: #B45309; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3 9; -fx-background-radius: 12;",
                    "-fx-border-color: #F59E0B; -fx-border-width: 0 0 0 4;"),
            new TypeVisuel("RAPPEL", "Rappel",
                    "-fx-background-color: #EDE9FE; -fx-text-fill: #6D28D9; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3 9; -fx-background-radius: 12;",
                    "-fx-border-color: #7C3AED; -fx-border-width: 0 0 0 4;"),
            new TypeVisuel("TACHE", "Demande / Action",
                    "-fx-background-color: #DCFCE7; -fx-text-fill: #15803D; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3 9; -fx-background-radius: 12;",
                    "-fx-border-color: #16A34A; -fx-border-width: 0 0 0 4;")
    );

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final NotificationService notificationService;
    private final Supplier<List<Ferme>> fermesSupplier;
    private Runnable onNotificationsChanged;
    private DatabaseTaskRunner taskRunner;

    public NotificationController(NotificationService notificationService) {
        this(notificationService, null);
    }

    public NotificationController(NotificationService notificationService, Supplier<List<Ferme>> fermesSupplier) {
        this.notificationService = Objects.requireNonNull(notificationService, "notificationService obligatoire");
        this.fermesSupplier = fermesSupplier;
    }

    @Override
    public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) {
        this.taskRunner = taskRunner;
    }

    public void setOnNotificationsChanged(Runnable onNotificationsChanged) {
        this.onNotificationsChanged = onNotificationsChanged;
    }

    private Utilisateur utilisateurConnecte;
    private boolean afficherSeulementNonLues = false;

    @FXML private Label lblEspaceBadge;
    @FXML private Label lblSousTitre;
    @FXML private Label lblNombreNotifications;
    @FXML private Label lblNombreNonLues;
    @FXML private Label lblNombreEnvoyees;
    @FXML private ComboBox<String> filtreTypeCombo;

    @FXML private TableView<Notification> tableNotifications;
    @FXML private TableColumn<Notification, String> colType;
    @FXML private TableColumn<Notification, String> colExpediteur;
    @FXML private TableColumn<Notification, String> colTitre;
    @FXML private TableColumn<Notification, String> colMessage;
    @FXML private TableColumn<Notification, String> colDate;
    @FXML private TableColumn<Notification, String> colStatut;

    @FXML private TableView<Notification> tableEnvoyees;
    @FXML private TableColumn<Notification, String> colEnvType;
    @FXML private TableColumn<Notification, String> colEnvDestinataire;
    @FXML private TableColumn<Notification, String> colEnvTitre;
    @FXML private TableColumn<Notification, String> colEnvMessage;
    @FXML private TableColumn<Notification, String> colEnvDate;
    @FXML private TableColumn<Notification, String> colEnvStatut;

    @FXML private VBox detailCard;
    @FXML private Label detailTypeBadge;
    @FXML private Label detailTitre;
    @FXML private Label detailMeta;
    @FXML private Label detailMessage;

    private final ObservableList<Notification> toutesRecues = FXCollections.observableArrayList();
    private final ObservableList<Notification> notifications = FXCollections.observableArrayList();
    private final ObservableList<Notification> envoyees = FXCollections.observableArrayList();
    private List<DestinataireOption> destinatairesDisponibles = List.of();
    private Map<Long, String> nomsFermes = Map.of();

    @FXML
    public void initialize() {
        configurerColonnesRecues();
        configurerColonnesEnvoyees();

        if (filtreTypeCombo != null) {
            filtreTypeCombo.setItems(FXCollections.observableArrayList(
                    "Tous les types", "INFO", "URGENT", "ALERTE", "RAPPEL", "TACHE"));
            filtreTypeCombo.getSelectionModel().selectFirst();
            filtreTypeCombo.valueProperty().addListener((o, a, b) -> appliquerFiltreLocal());
        }

        if (tableNotifications != null) {
            tableNotifications.setItems(notifications);
            tableNotifications.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            tableNotifications.setRowFactory(tv -> new TableRow<>() {
                @Override
                protected void updateItem(Notification item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setStyle("");
                        return;
                    }
                    String base = item.isLu()
                            ? "-fx-background-color: transparent;"
                            : "-fx-background-color: #FFF7ED; -fx-font-weight: bold;";
                    setStyle(base);
                }
            });
            tableNotifications.getSelectionModel().selectedItemProperty()
                    .addListener((obs, oldV, sel) -> afficherDetail(sel));
        }

        if (tableEnvoyees != null) {
            tableEnvoyees.setItems(envoyees);
            tableEnvoyees.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        }
    }

    public void setUtilisateurConnecte(Utilisateur utilisateur) {
        this.utilisateurConnecte = utilisateur;
        personnaliserEntetePourRole(utilisateur);
        chargerNotifications();
    }

    private void personnaliserEntetePourRole(Utilisateur utilisateur) {
        if (utilisateur == null || lblEspaceBadge == null) return;
        Role role = utilisateur.getRole();
        String roleNom = libelleRole(role);
        String badgeStyle = switch (role) {
            case ADMINISTRATEUR -> "-fx-background-color: #EDE9FE; -fx-text-fill: #6D28D9;";
            case RH -> "-fx-background-color: #DBEAFE; -fx-text-fill: #1D4ED8;";
            case COMPTABLE -> "-fx-background-color: #DCFCE7; -fx-text-fill: #15803D;";
            case RESPONSABLE -> "-fx-background-color: #FFEDD5; -fx-text-fill: #C2410C;";
            case null -> "-fx-background-color: #F1F5F9; -fx-text-fill: #475569;";
        };
        lblEspaceBadge.setText("Vue " + roleNom);
        lblEspaceBadge.setStyle(badgeStyle + " -fx-font-size: 11.5px; -fx-font-weight: bold; -fx-padding: 4 12; -fx-background-radius: 20;");
        if (lblSousTitre != null) {
            String prenom = Objects.toString(utilisateur.getPrenom(), "").trim();
            String nom = Objects.toString(utilisateur.getNom(), "").trim();
            String full = (prenom + " " + nom).trim();
            lblSousTitre.setText((full.isEmpty() ? "" : full + " · ")
                    + "Vos notifications reçues apparaissent selon leur priorité et l'expéditeur.");
        }
    }

    private void configurerColonnesRecues() {
        if (colType != null) {
            colType.setCellValueFactory(d -> new SimpleStringProperty(valeur(d.getValue().getTypeNotification())));
            colType.setCellFactory(col -> badgeTypeCell());
        }
        if (colExpediteur != null) {
            colExpediteur.setCellValueFactory(d -> new SimpleStringProperty(libelleExpediteur(d.getValue())));
        }
        if (colTitre != null) {
            colTitre.setCellValueFactory(d -> new SimpleStringProperty(valeur(d.getValue().getTitre())));
        }
        if (colMessage != null) {
            colMessage.setCellValueFactory(d -> new SimpleStringProperty(valeur(d.getValue().getMessage())));
        }
        if (colDate != null) {
            colDate.setCellValueFactory(d -> new SimpleStringProperty(formaterDate(d.getValue().getDateCreation())));
        }
        if (colStatut != null) {
            colStatut.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().isLu() ? "Lue" : "Non lue"));
            colStatut.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setGraphic(null);
                        setText(null);
                        return;
                    }
                    Label pill = new Label(item);
                    boolean lue = "Lue".equalsIgnoreCase(item);
                    pill.setStyle(lue
                            ? "-fx-background-color: #F1F5F9; -fx-text-fill: #64748B; -fx-font-size: 11px; -fx-padding: 2 8; -fx-background-radius: 10;"
                            : "-fx-background-color: #FFEDD5; -fx-text-fill: #C2410C; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 2 8; -fx-background-radius: 10;");
                    setGraphic(pill);
                    setText(null);
                }
            });
        }
    }

    private void configurerColonnesEnvoyees() {
        if (colEnvType != null) {
            colEnvType.setCellValueFactory(d -> new SimpleStringProperty(valeur(d.getValue().getTypeNotification())));
            colEnvType.setCellFactory(col -> badgeTypeCell());
        }
        if (colEnvDestinataire != null) {
            colEnvDestinataire.setCellValueFactory(d -> new SimpleStringProperty(libelleDestinataire(d.getValue())));
        }
        if (colEnvTitre != null) {
            colEnvTitre.setCellValueFactory(d -> new SimpleStringProperty(valeur(d.getValue().getTitre())));
        }
        if (colEnvMessage != null) {
            colEnvMessage.setCellValueFactory(d -> new SimpleStringProperty(valeur(d.getValue().getMessage())));
        }
        if (colEnvDate != null) {
            colEnvDate.setCellValueFactory(d -> new SimpleStringProperty(formaterDate(d.getValue().getDateCreation())));
        }
        if (colEnvStatut != null) {
            colEnvStatut.setCellValueFactory(d -> new SimpleStringProperty(
                    d.getValue().isLu() ? "✓ Lue" : "● Envoyée (non lue)"));
        }
    }

    private TableCell<Notification, String> badgeTypeCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank()) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                TypeVisuel tv = resoudreTypeVisuel(item);
                Label pill = new Label(tv.libelle());
                pill.setStyle(tv.badgeStyle());
                setGraphic(pill);
                setText(null);
            }
        };
    }

    @FXML
    public void chargerNotifications() {
        if (!verifierSession()) return;
        afficherSeulementNonLues = false;
        charger(false);
    }

    @FXML
    public void chargerNotificationsNonLues() {
        if (!verifierSession()) return;
        afficherSeulementNonLues = true;
        charger(true);
    }

    @FXML
    public void ouvrirNouvelleNotification() {
        ouvrirDialogueCreation(null, null);
    }

    @FXML
    public void repondreSelection() {
        if (!verifierSession() || tableNotifications == null) return;
        Notification sel = tableNotifications.getSelectionModel().getSelectedItem();
        if (sel == null) {
            afficherAlerte(Alert.AlertType.WARNING, "Sélection requise", "Sélectionnez une notification à laquelle répondre.");
            return;
        }
        if (sel.getIdExpediteur() == null) {
            afficherAlerte(Alert.AlertType.INFORMATION, "Notification système",
                    "Cette notification provient du système ORANGIA et n'a pas d'expéditeur utilisateur.");
            return;
        }
        String sujetRe = sel.getTitre() != null && sel.getTitre().startsWith("Re:")
                ? sel.getTitre() : "Re: " + valeur(sel.getTitre());
        ouvrirDialogueCreation(sel.getIdExpediteur(), sujetRe);
    }

    private void ouvrirDialogueCreation(Long idDestinatairePreselectionne, String titreInitial) {
        if (!verifierSession()) return;
        if (destinatairesDisponibles.isEmpty()) {
            afficherAlerte(Alert.AlertType.INFORMATION, "Aucun destinataire",
                    "Aucun autre utilisateur actif n'est disponible.");
            return;
        }

        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("Créer & envoyer une notification");
        dialog.setHeaderText("Choisissez le ou les destinataires et la forme de la notification");

        ComboBox<String> modeEnvoi = new ComboBox<>(FXCollections.observableArrayList(
                "Un utilisateur précis",
                "Plusieurs utilisateurs (sélection)",
                "Tous les Responsables de ferme",
                "Service RH",
                "Comptabilité",
                "Administrateur",
                "Tous les utilisateurs actifs"
        ));
        modeEnvoi.getSelectionModel().selectFirst();
        modeEnvoi.setMaxWidth(Double.MAX_VALUE);

        ComboBox<DestinataireOption> comboDestinataire = new ComboBox<>(
                FXCollections.observableArrayList(destinatairesDisponibles));
        comboDestinataire.setMaxWidth(Double.MAX_VALUE);
        comboDestinataire.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(DestinataireOption item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatOption(item));
            }
        });
        comboDestinataire.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(DestinataireOption item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatOption(item));
            }
        });

        List<CheckDestinataire> checkItems = destinatairesDisponibles.stream()
                .map(d -> new CheckDestinataire(d, Objects.equals(d.idUtilisateur(), idDestinatairePreselectionne)))
                .toList();
        ListView<CheckDestinataire> multiList = new ListView<>(FXCollections.observableArrayList(checkItems));
        multiList.setPrefHeight(135);
        multiList.setCellFactory(lv -> new ListCell<>() {
            private final CheckBox cb = new CheckBox();
            @Override protected void updateItem(CheckDestinataire item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    cb.setText(formatOption(item.option()));
                    cb.selectedProperty().unbind();
                    cb.setSelected(item.selected().get());
                    cb.selectedProperty().addListener((o, a, b) -> item.selected().set(b));
                    setGraphic(cb);
                }
            }
        });
        multiList.setVisible(false);
        multiList.setManaged(false);

        if (idDestinatairePreselectionne != null) {
            destinatairesDisponibles.stream()
                    .filter(d -> Objects.equals(d.idUtilisateur(), idDestinatairePreselectionne))
                    .findFirst()
                    .ifPresent(comboDestinataire::setValue);
        } else if (!destinatairesDisponibles.isEmpty()) {
            comboDestinataire.getSelectionModel().selectFirst();
        }

        modeEnvoi.valueProperty().addListener((obs, oldV, mode) -> {
            boolean unSeul = "Un utilisateur précis".equals(mode);
            boolean multi = "Plusieurs utilisateurs (sélection)".equals(mode);
            comboDestinataire.setVisible(unSeul);
            comboDestinataire.setManaged(unSeul);
            multiList.setVisible(multi);
            multiList.setManaged(multi);
            dialog.getDialogPane().getScene().getWindow().sizeToScene();
        });

        ComboBox<TypeVisuel> comboType = new ComboBox<>(FXCollections.observableArrayList(TYPES_VISUELS));
        comboType.getSelectionModel().selectFirst();
        comboType.setMaxWidth(Double.MAX_VALUE);
        comboType.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(TypeVisuel item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.libelle() + " (" + item.code() + ")");
            }
        });
        comboType.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(TypeVisuel item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.libelle() + " (" + item.code() + ")");
            }
        });

        TextField champTitre = new TextField(titreInitial == null ? "" : titreInitial);
        champTitre.setPromptText("Ex: Pointage Ferme Agadir, Vérification heures…");

        TextArea champMessage = new TextArea();
        champMessage.setPromptText("Saisissez le contenu de la notification…");
        champMessage.setPrefRowCount(4);
        champMessage.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(10, 10, 10, 10));
        grid.setPrefWidth(520);

        grid.add(new Label("Mode d'envoi :"), 0, 0);
        grid.add(modeEnvoi, 1, 0);
        grid.add(new Label("Destinataire(s) :"), 0, 1);
        VBox boxDest = new VBox(6, comboDestinataire, multiList);
        grid.add(boxDest, 1, 1);
        grid.add(new Label("Type / Style :"), 0, 2);
        grid.add(comboType, 1, 2);
        grid.add(new Label("Titre :"), 0, 3);
        grid.add(champTitre, 1, 3);
        grid.add(new Label("Message :"), 0, 4);
        grid.add(champMessage, 1, 4);
        GridPane.setHgrow(boxDest, Priority.ALWAYS);
        GridPane.setHgrow(champTitre, Priority.ALWAYS);
        GridPane.setHgrow(champMessage, Priority.ALWAYS);

        ButtonType btnEnvoyer = new ButtonType("Envoyer", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(btnEnvoyer, ButtonType.CANCEL);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(btnEnvoyer);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            List<Long> cibles = resoudreDestinataires(modeEnvoi.getValue(), comboDestinataire.getValue(), checkItems);
            if (cibles.isEmpty()) {
                afficherAlerte(Alert.AlertType.WARNING, "Destinataire requis",
                        "Sélectionnez au moins un destinataire.");
                event.consume();
                return;
            }
            if (champTitre.getText() == null || champTitre.getText().isBlank()
                    || champMessage.getText() == null || champMessage.getText().isBlank()) {
                afficherAlerte(Alert.AlertType.WARNING, "Champs obligatoires",
                        "Le titre et le message sont obligatoires.");
                event.consume();
            }
        });

        dialog.setResultConverter(bt -> bt == btnEnvoyer);
        if (Boolean.TRUE.equals(dialog.showAndWait().orElse(false))) {
            List<Long> cibles = resoudreDestinataires(modeEnvoi.getValue(), comboDestinataire.getValue(), checkItems);
            String titre = champTitre.getText().trim();
            String msg = champMessage.getText().trim();
            String type = comboType.getValue() == null ? "INFO" : comboType.getValue().code();
            Long expediteurId = utilisateurConnecte.getIdUtilisateur();
            taskRunner.submit(() -> {
                List<Notification> creees = notificationService.envoyerNotification(expediteurId, cibles, titre, msg, type);
                NotificationsChargees donnees = chargerDonnees(expediteurId, afficherSeulementNonLues);
                return new EnvoiResult(creees.size(), donnees);
            }, res -> {
                afficher(res.donnees());
                afficherAlerte(Alert.AlertType.INFORMATION, "Notification envoyée",
                        res.nbEnvoyees() + " notification(s) envoyée(s) avec succès.");
            }, e -> afficherErreur("Impossible d'envoyer la notification.", exception(e)));
        }
    }

    private List<Long> resoudreDestinataires(String mode, DestinataireOption unique, List<CheckDestinataire> checks) {
        if (mode == null) return List.of();
        return switch (mode) {
            case "Un utilisateur précis" -> unique == null ? List.of() : List.of(unique.idUtilisateur());
            case "Plusieurs utilisateurs (sélection)" -> checks.stream()
                    .filter(c -> c.selected().get())
                    .map(c -> c.option().idUtilisateur())
                    .toList();
            case "Tous les Responsables de ferme" -> parRole(Role.RESPONSABLE);
            case "Service RH" -> parRole(Role.RH);
            case "Comptabilité" -> parRole(Role.COMPTABLE);
            case "Administrateur" -> parRole(Role.ADMINISTRATEUR);
            case "Tous les utilisateurs actifs" -> destinatairesDisponibles.stream()
                    .map(DestinataireOption::idUtilisateur).toList();
            default -> List.of();
        };
    }

    private List<Long> parRole(Role role) {
        return destinatairesDisponibles.stream()
                .filter(d -> d.role() == role)
                .map(DestinataireOption::idUtilisateur)
                .toList();
    }

    @FXML
    public void marquerCommeLue() {
        if (!verifierSession() || tableNotifications == null) return;
        Notification notification = tableNotifications.getSelectionModel().getSelectedItem();
        if (notification == null) {
            afficherAlerte(Alert.AlertType.WARNING, "Sélection obligatoire",
                    "Veuillez sélectionner une notification.");
            return;
        }
        if (notification.isLu()) {
            afficherAlerte(Alert.AlertType.INFORMATION, "Information",
                    "Cette notification est déjà lue.");
            return;
        }

        Long utilisateurId = utilisateurConnecte.getIdUtilisateur();
        Long notificationId = notification.getIdNotification();
        taskRunner.submit(() -> {
            notificationService.marquerCommeLue(notificationId, utilisateurId);
            return chargerDonnees(utilisateurId, afficherSeulementNonLues);
        }, donnees -> {
            afficher(donnees);
        }, e -> afficherErreur("Impossible de marquer cette notification comme lue.", exception(e)));
    }

    @FXML
    public void marquerToutesCommeLues() {
        if (!verifierSession()) return;
        Long utilisateurId = utilisateurConnecte.getIdUtilisateur();
        taskRunner.submit(() -> {
            notificationService.marquerToutesCommeLues(utilisateurId);
            return chargerDonnees(utilisateurId, afficherSeulementNonLues);
        }, this::afficher,
                e -> afficherErreur("Impossible de marquer toutes les notifications comme lues.", exception(e)));
    }

    private void charger(boolean nonLues) {
        Long utilisateurId = utilisateurConnecte.getIdUtilisateur();
        taskRunner.submit(() -> chargerDonnees(utilisateurId, nonLues), this::afficher,
                e -> afficherErreur("Erreur lors du chargement des notifications.", exception(e)));
    }

    private NotificationsChargees chargerDonnees(Long utilisateurId, boolean nonLues) {
        List<Notification> recues = nonLues
                ? notificationService.listerNonLues(utilisateurId)
                : notificationService.listerParUtilisateur(utilisateurId);
        List<Notification> env = notificationService.listerEnvoyeesParUtilisateur(utilisateurId);
        int nbNonLues = notificationService.compterNonLues(utilisateurId);
        List<DestinataireOption> dests = notificationService.listerDestinatairesDisponibles(utilisateurId);
        Map<Long, String> fermesMap = new LinkedHashMap<>();
        if (fermesSupplier != null) {
            try {
                for (Ferme f : fermesSupplier.get()) {
                    if (f.getIdFerme() != null) fermesMap.put(f.getIdFerme(), f.getNomFerme());
                }
            } catch (RuntimeException ignored) {}
        }
        return new NotificationsChargees(recues, env, nbNonLues, dests, Map.copyOf(fermesMap));
    }

    private void afficher(NotificationsChargees resultat) {
        destinatairesDisponibles = resultat.destinataires();
        nomsFermes = resultat.fermesParId();
        toutesRecues.setAll(resultat.recues());
        envoyees.setAll(resultat.envoyees());
        appliquerFiltreLocal();

        if (lblNombreNotifications != null) {
            lblNombreNotifications.setText("Nombre de notifications : " + toutesRecues.size());
        }
        if (lblNombreNonLues != null) {
            lblNombreNonLues.setText("Notifications non lues : " + resultat.nonLues());
        }
        if (lblNombreEnvoyees != null) {
            lblNombreEnvoyees.setText("Notifications envoyées : " + envoyees.size());
        }
        if (onNotificationsChanged != null) {
            onNotificationsChanged.run();
        }
    }

    private void appliquerFiltreLocal() {
        String filtreType = filtreTypeCombo == null ? null : filtreTypeCombo.getValue();
        List<Notification> filtrees = toutesRecues.stream()
                .filter(n -> filtreType == null || "Tous les types".equals(filtreType)
                        || filtreType.equalsIgnoreCase(valeur(n.getTypeNotification())))
                .toList();
        notifications.setAll(filtrees);
    }

    private void afficherDetail(Notification n) {
        if (detailCard == null) return;
        if (n == null) {
            detailTypeBadge.setText("INFO");
            detailTypeBadge.setStyle(resoudreTypeVisuel("INFO").badgeStyle());
            detailTitre.setText("Sélectionnez une notification pour afficher le détail");
            detailMeta.setText("");
            detailMessage.setText("");
            detailCard.setStyle("-fx-background-color: -orn-surface; -fx-background-radius: 10; -fx-border-color: -orn-line; -fx-border-radius: 10; -fx-padding: 12 16;");
            return;
        }
        TypeVisuel tv = resoudreTypeVisuel(n.getTypeNotification());
        detailTypeBadge.setText(tv.libelle().toUpperCase(Locale.ROOT));
        detailTypeBadge.setStyle(tv.badgeStyle());
        detailTitre.setText(valeur(n.getTitre()));
        detailMeta.setText("De : " + libelleExpediteur(n) + "  ·  " + formaterDate(n.getDateCreation()));
        detailMessage.setText(valeur(n.getMessage()));
        detailCard.setStyle("-fx-background-color: -orn-surface; -fx-background-radius: 10; -fx-border-color: -orn-line; -fx-border-radius: 10; -fx-padding: 12 16; " + tv.rowAccentStyle());
    }

    private String formatOption(DestinataireOption opt) {
        StringBuilder sb = new StringBuilder(opt.nomComplet());
        sb.append(" · ").append(libelleRole(opt.role()));
        if (opt.idFerme() != null) {
            String fermeNom = nomsFermes.get(opt.idFerme());
            sb.append(" (").append(fermeNom != null ? fermeNom : "Ferme #" + opt.idFerme()).append(")");
        }
        return sb.toString();
    }

    private static String libelleExpediteur(Notification n) {
        if (n.getIdExpediteur() == null) return "Système ORANGIA";
        String nom = n.getNomExpediteur() != null ? n.getNomExpediteur() : ("Utilisateur #" + n.getIdExpediteur());
        if (n.getRoleExpediteur() != null && !n.getRoleExpediteur().isBlank()) {
            return nom + " (" + libelleRoleStr(n.getRoleExpediteur()) + ")";
        }
        return nom;
    }

    private static String libelleDestinataire(Notification n) {
        String nom = n.getNomDestinataire() != null ? n.getNomDestinataire() : ("Utilisateur #" + n.getIdUtilisateur());
        if (n.getRoleDestinataire() != null && !n.getRoleDestinataire().isBlank()) {
            return nom + " (" + libelleRoleStr(n.getRoleDestinataire()) + ")";
        }
        return nom;
    }

    private static String libelleRole(Role role) {
        return role == null ? "Utilisateur" : libelleRoleStr(role.name());
    }

    private static String libelleRoleStr(String role) {
        if (role == null) return "Utilisateur";
        return switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMINISTRATEUR" -> "Administrateur";
            case "RESPONSABLE" -> "Responsable";
            case "RH" -> "RH";
            case "COMPTABLE" -> "Comptable";
            default -> role;
        };
    }

    private static TypeVisuel resoudreTypeVisuel(String type) {
        String norm = type == null ? "INFO" : type.trim().toUpperCase(Locale.ROOT);
        for (TypeVisuel tv : TYPES_VISUELS) {
            if (tv.code().equals(norm)) return tv;
        }
        return new TypeVisuel(norm, norm,
                "-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3 9; -fx-background-radius: 12;",
                "-fx-border-color: #94A3B8; -fx-border-width: 0 0 0 4;");
    }

    private static Exception exception(Throwable erreur) {
        return erreur instanceof Exception e ? e : new RuntimeException(erreur);
    }

    private boolean verifierSession() {
        if (utilisateurConnecte == null || utilisateurConnecte.getIdUtilisateur() == null) {
            afficherAlerte(Alert.AlertType.WARNING, "Session", "Aucun utilisateur connecté.");
            return false;
        }
        return true;
    }

    private String formaterDate(OffsetDateTime date) {
        return date == null ? "" : date.format(DATE_FORMAT);
    }

    private String valeur(String texte) {
        return texte == null ? "" : texte;
    }

    private void afficherErreur(String message, Exception e) {
        afficherAlerte(Alert.AlertType.ERROR, "Erreur", message + "\n" + e.getMessage());
    }

    private void afficherAlerte(Alert.AlertType type, String titre, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private record CheckDestinataire(DestinataireOption option, BooleanProperty selected) {
        private CheckDestinataire(DestinataireOption option, boolean initial) {
            this(option, new SimpleBooleanProperty(initial));
        }
    }

    private record EnvoiResult(int nbEnvoyees, NotificationsChargees donnees) {}
}
