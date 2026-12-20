package com.orangia.controller.common;

import com.orangia.controller.admin.AdminDashboardController;
import com.orangia.controller.admin.AuditController;
import com.orangia.controller.admin.FermeController;
import com.orangia.controller.admin.ParametresController;
import com.orangia.controller.admin.ParcelleController;
import com.orangia.controller.admin.ProfilController;
import com.orangia.controller.admin.SauvegardesController;
import com.orangia.controller.admin.UtilisateursController;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.controller.auth.WorkspaceSelectionController;
import com.orangia.controller.auth.SupervisionController;
import com.orangia.controller.comptable.ClientController;
import com.orangia.controller.comptable.DashboardController;
import com.orangia.controller.comptable.DemandeDepenseComptableController;
import com.orangia.controller.comptable.DepenseController;
import com.orangia.controller.comptable.ExpeditionsComptableController;
import com.orangia.controller.comptable.DocumentController;
import com.orangia.controller.comptable.NotificationController;
import com.orangia.controller.comptable.PaiementController;
import com.orangia.controller.comptable.RapportController;
import com.orangia.controller.comptable.RecoltesStockComptableController;
import com.orangia.controller.responsable.ClientResponsableController;
import com.orangia.controller.responsable.CorrectionResponsableController;
import com.orangia.controller.responsable.DemandesDepensesController;
import com.orangia.controller.responsable.ExpeditionsController;
import com.orangia.controller.responsable.HistoriqueResponsableController;
import com.orangia.controller.responsable.PresencesController;
import com.orangia.controller.responsable.RecoltesController;
import com.orangia.controller.responsable.ResponsableDashboardController;
import com.orangia.controller.rh.AffectationsController;
import com.orangia.controller.rh.OuvriersController;
import com.orangia.controller.rh.PaiementsSalairesController;
import com.orangia.controller.rh.RHDashboardController;
import com.orangia.controller.rh.RapportsRHController;
import com.orangia.controller.rh.SalairesController;
import com.orangia.controller.rh.TarifsController;
import com.orangia.controller.rh.ValidationPresencesController;
import com.orangia.dao.impl.AffectationOuvrierDAOImpl;
import com.orangia.dao.impl.DemandeCorrectionDAOImpl;
import com.orangia.dao.impl.ExpeditionDAOImpl;
import com.orangia.dao.impl.FermeDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.impl.FichePresenceDAOImpl;
import com.orangia.dao.impl.OuvrierDAOImpl;
import com.orangia.dao.impl.PaiementSalaireDAOImpl;
import com.orangia.dao.impl.ParcelleDAOImpl;
import com.orangia.dao.impl.PresenceDAOImpl;
import com.orangia.dao.impl.NotificationDAOImpl;
import com.orangia.dao.impl.RecolteDAOImpl;
import com.orangia.dao.impl.SalaireDAOImpl;
import com.orangia.dao.impl.StockDAOImpl;
import com.orangia.dao.impl.TarifOuvrierDAOImpl;
import com.orangia.database.DatabaseConnection;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AffectationService;
import com.orangia.service.AuditService;
import com.orangia.service.AuthService;
import com.orangia.service.ClientService;
import com.orangia.service.CorrectionService;
import com.orangia.service.DashboardService;
import com.orangia.service.DemandeDepenseService;
import com.orangia.service.DepenseService;
import com.orangia.service.DocumentService;
import com.orangia.service.ExpeditionService;
import com.orangia.service.FichePresenceService;
import com.orangia.service.FermeService;
import com.orangia.service.OuvrierService;
import com.orangia.service.PaiementService;
import com.orangia.service.ParametreSystemeService;
import com.orangia.service.ParcelleService;
import com.orangia.service.PaiementExpeditionService;
import com.orangia.service.NotificationService;
import com.orangia.service.RapportService;
import com.orangia.service.PresenceService;
import com.orangia.service.RapportRHService;
import com.orangia.service.RecolteService;
import com.orangia.service.RecoltesStockServices;
import com.orangia.service.SalaireService;
import com.orangia.service.SauvegardeService;
import com.orangia.service.StockService;
import com.orangia.service.TarifService;
import com.orangia.service.UtilisateurService;
import com.orangia.util.NavigationManager;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Callable;

/**
 * Shell commun (sidebar + topbar + zone de contenu) pour tous les espaces.
 * Le menu et les vues chargÃ©es dÃ©pendent du rÃ´le de la session.
 */
public class MainLayoutController implements AutoCloseable {
    public record AdminWorkspaceServices(FermeService fermes, ParcelleService parcelles) {}
    private record SupervisionServices(FermeService fermes, OuvrierService ouvriers) {}
    private record OuvrierWorkspaceServices(OuvrierService ouvriers, AffectationService affectations, FermeService fermes) {}
    private record SalairesWorkspaceServices(SalaireService salaires, OuvrierService ouvriers, FermeService fermes) {}
    private record PaiementsSalairesWorkspaceServices(PaiementService paiements, FermeService fermes, OuvrierService ouvriers) {}
    private record ResponsableDashboardServices(RecolteService recoltes, ExpeditionService expeditions,
                                                StockService stock, FichePresenceService fiches,
                                                DemandeDepenseService demandes) {}
    private record HistoriqueServices(RecolteService recoltes, ExpeditionService expeditions) {}
    private record ComptableExpeditionServices(ExpeditionService expeditions, FermeService fermes,
                                              PaiementExpeditionService paiements) {}

    @FXML private Label menuTitleLabel;
    @FXML private VBox menuBox;
    @FXML private Label moduleTitleLabel;
    @FXML private Label moduleSubtitleLabel;
    @FXML private Label utilisateurLabel;
    @FXML private Label roleLabel;
    @FXML private Label messageLabel;
    @FXML private StackPane contentArea;
    @FXML private Button profilButton;
    @FXML private Button notificationButton;
    @FXML private Button deconnexionButton;
    @FXML private VBox sidebar;

    private final SessionManager sessionManager;
    private final AuthorizationService authorizationService;
    private final AuthService authService;
    private final DashboardService dashboardService;
    private final UtilisateurService utilisateurService;
    private final ParametreSystemeService parametreSystemeService;
    private final AuditService auditService;
    private final Executor databaseExecutor;
    private final Callable<AdminWorkspaceServices> adminServicesFactory;
    private final SauvegardeService sauvegardeService;
    private Runnable onDeconnexion;
    private Runnable onSessionInvalide;

    private final List<Button> navButtons = new ArrayList<>();
    private DatabaseTaskRunner activePageTasks;
    private DatabaseTaskRunner pendingPageTasks;
    private Role role;
    private Object activePageController;
    private volatile boolean closed;
    private boolean deconnexionEnCours;

    public MainLayoutController(SessionManager sessionManager,
                                AuthorizationService authorizationService,
                                AuthService authService,
                                DashboardService dashboardService,
                                UtilisateurService utilisateurService,
                                ParametreSystemeService parametreSystemeService,
                                AuditService auditService,
                                Executor databaseExecutor,
                                Callable<AdminWorkspaceServices> adminServicesFactory,
                                SauvegardeService sauvegardeService) {
        this.sessionManager = Objects.requireNonNull(sessionManager, "SessionManager obligatoire");
        this.authorizationService = Objects.requireNonNull(authorizationService, "AuthorizationService obligatoire");
        this.authService = Objects.requireNonNull(authService, "AuthService obligatoire");
        this.dashboardService = Objects.requireNonNull(dashboardService, "DashboardService obligatoire");
        this.utilisateurService = Objects.requireNonNull(utilisateurService, "UtilisateurService obligatoire");
        this.parametreSystemeService = Objects.requireNonNull(parametreSystemeService, "ParametreSystemeService obligatoire");
        this.auditService = Objects.requireNonNull(auditService, "AuditService obligatoire");
        this.databaseExecutor = Objects.requireNonNull(databaseExecutor, "databaseExecutor obligatoire");
        this.adminServicesFactory = Objects.requireNonNull(adminServicesFactory, "adminServicesFactory obligatoire");
        this.sauvegardeService = Objects.requireNonNull(sauvegardeService, "SauvegardeService obligatoire");
    }

    @FXML
    public void initialize() {
        // Le shell est affichÃ© explicitement via afficherShell() aprÃ¨s injection des callbacks.
    }

    /**
     * Initialise le shell aprÃ¨s vÃ©rification stricte de la session.
     * Fail-closed : session absente/invalide/expirÃ©e -> retour accueil (pas d'ouverture de l'espace).
     */
    public void afficherShell() {
        if (closed) return;
        UserSession session;
        try {
            session = sessionManager.requireSession();
        } catch (AuthenticationException e) {
            afficherMessage(messageErreur(e), true);
            if (onSessionInvalide != null) onSessionInvalide.run();
            return;
        }
        role = session.role();
        appliquerThemeRole();
        afficherUtilisateur(session);
        construireMenu();
        afficherMessage(null, false);
        rafraichirBadgeNotifications(session.idUtilisateur());
        ouvrirDefaut();
    }

    public void setOnDeconnexion(Runnable onDeconnexion) {
        this.onDeconnexion = onDeconnexion;
    }

    public void setOnSessionInvalide(Runnable onSessionInvalide) {
        this.onSessionInvalide = onSessionInvalide;
    }

    private void construireMenu() {
        menuBox.getChildren().clear();
        navButtons.clear();
        if (role == null) return;
        menuTitleLabel.setText("MENU " + WorkspaceSelectionController.libelleEspace(role).toUpperCase());
        switch (role) {
            case ADMINISTRATEUR -> {
                addNav("Tableau de bord", "Vue globale de la plateforme.", "/com/orangia/view/admin/dashboard.fxml");
                addGroup("Utilisateurs & espaces", "Comptes utilisateurs et affectation des Responsables.", "/com/orangia/view/admin/utilisateurs.fxml", new String[][]{{"Gestion des utilisateurs", "Gestion des comptes et des rôles.", "/com/orangia/view/admin/utilisateurs.fxml"}});
                addGroup("Fermes & parcelles", "Gestion du parc agricole.", "/com/orangia/view/admin/fermes.fxml", new String[][]{{"Fermes", "Gestion des fermes.", "/com/orangia/view/admin/fermes.fxml"}, {"Parcelles", "Gestion des parcelles.", "/com/orangia/view/admin/parcelles.fxml"}});
                addNav("Supervision globale", "Vue globale des fermes et des ouvriers.", "/com/orangia/view/auth/SupervisionView.fxml");
                addGroup("Historique & rapports", "Journal d'audit et rapports globaux.", "/com/orangia/view/admin/audit.fxml", new String[][]{{"Journal d'audit", "Consultation du journal d'audit.", "/com/orangia/view/admin/audit.fxml"}, {"Rapports globaux", "Rapports filtrés de l'activité.", "/com/orangia/view/comptable/rapports.fxml"}});
                addNav("Paramètres système", "Horaires, jours de repos et bonus.", "/com/orangia/view/admin/parametres.fxml");
            }
            case COMPTABLE -> {
                addNav("Tableau de bord", "Vue générale comptable.", "/com/orangia/view/comptable/dashboard.fxml");
                addGroup("Gestion des récoltes et du stock", "Consultation des récoltes et du stock.", "/com/orangia/view/comptable/recoltes-stock.fxml", new String[][]{});
                addGroup("Gestion des clients et suivi commercial", "Clients, expéditions et paiements associés.", "/com/orangia/view/comptable/clients.fxml", new String[][]{{"Clients", "Gestion des clients.", "/com/orangia/view/comptable/clients.fxml"}, {"Expéditions", "Consultation, confirmation et facturation.", "/com/orangia/view/comptable/expeditions.fxml"}, {"Paiements des expéditions", "Opérations de paiement.", "/com/orangia/view/comptable/paiements.fxml"}});
                addGroup("Gestion des dépenses et des demandes de dépenses", "Dépenses réelles et demandes des fermes.", "/com/orangia/view/comptable/depenses.fxml", new String[][]{{"Dépenses", "Enregistrement et suivi des dépenses.", "/com/orangia/view/comptable/depenses.fxml"}, {"Demandes de dépenses", "Traitement des demandes.", "/com/orangia/view/comptable/demande-depense.fxml"}});
                addGroup("Historique et rapports", "Rapports comptables et documents.", "/com/orangia/view/comptable/rapports.fxml", new String[][]{{"Rapports", "Rapports financiers et commerciaux.", "/com/orangia/view/comptable/rapports.fxml"}, {"Documents", "Documents comptables.", "/com/orangia/view/comptable/documents.fxml"}});
            }
            case RESPONSABLE -> {
                addNav("Tableau de bord", "Vue d'ensemble de votre ferme.", "/com/orangia/view/responsable/dashboard.fxml");
                addNav("Récoltes", "Saisir et suivre les récoltes.", "/com/orangia/view/responsable/recoltes.fxml");
                addGroup("Expéditions", "Expéditions et suivi des clients de votre ferme.", "/com/orangia/view/responsable/expeditions.fxml", new String[][]{{"Clients", "Consultation des clients.", "/com/orangia/view/responsable/clients.fxml"}});
                addGroup("Présences & Demandes", "Pointage et demandes de dépenses.", "/com/orangia/view/responsable/presences.fxml", new String[][]{{"Demandes de dépenses", "Créer et suivre les demandes.", "/com/orangia/view/responsable/demandes-depenses.fxml"}});
                addNav("Historique", "Historique des opérations de votre ferme.", "/com/orangia/view/responsable/historique.fxml");
            }
            case RH -> {
                addNav("Tableau de bord RH", "Vue générale des ressources humaines.", "/com/orangia/view/rh/dashboard.fxml");
                addGroup("Gestion du personnel", "Ouvriers et transferts par ferme.", "/com/orangia/view/rh/ouvriers.fxml", new String[][]{{"Ouvriers", "Annuaire, filtre par ferme et transferts.", "/com/orangia/view/rh/ouvriers.fxml"}});
                addGroup("Pointage & salaires", "Validation des présences, salaires et paiements.", "/com/orangia/view/rh/presences.fxml", new String[][]{{"Pointage et validation des présences", "Consulter et traiter les feuilles transmises.", "/com/orangia/view/rh/presences.fxml"}, {"Salaires", "Calcul et suivi des salaires.", "/com/orangia/view/rh/salaires.fxml"}, {"Paiements des salaires", "Enregistrer et consulter les paiements.", "/com/orangia/view/rh/paiements-salaires.fxml"}});
                addNav("Générer des rapports", "Rapports de salaires.", "/com/orangia/view/rh/rapports-rh.fxml");
            }
        }
    }

    private void addGroup(String label, String subtitle, String primaryFxml, String[][] children) {
        VBox group = new VBox(2);
        menuBox.getChildren().add(group);
        Button parent = new Button(label);
        parent.setMaxWidth(Double.MAX_VALUE);
        parent.getStyleClass().add("sidebar-nav");
        parent.setOnAction(e -> afficherVue(primaryFxml, label, subtitle, parent));
        group.getChildren().add(parent);
        navButtons.add(parent);
        for (String[] child : children) {
            if (primaryFxml.equals(child[2])) continue;
            Button button = new Button("    " + child[0]);
            button.setMaxWidth(Double.MAX_VALUE);
            button.getStyleClass().addAll("sidebar-nav", "sidebar-nav-child");
            button.setOnAction(e -> afficherVue(child[2], child[0], child[1], button));
            group.getChildren().add(button);
            navButtons.add(button);
        }
    }

    private void addNav(String label, String subtitle, String fxml) {
        Button btn = new Button(label);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.getStyleClass().add("sidebar-nav");
        btn.setOnAction(e -> afficherVue(fxml, label, subtitle, btn));
        menuBox.getChildren().add(btn);
        navButtons.add(btn);
    }

    private void ouvrirDefaut() {
        if (!navButtons.isEmpty()) {
            navButtons.get(0).fire();
        } else if (role != null) {
            handleProfil();
        } else {
            if (onSessionInvalide != null) onSessionInvalide.run();
        }
    }

    @FXML
    private void handleProfil() {
        afficherVue("/com/orangia/view/common/profil.fxml", "Mon profil",
                "Informations de votre compte.", profilButton);
        selectionner(profilButton);
    }

    @FXML
    private void handleNotifications() {
        afficherVue("/com/orangia/view/comptable/notifications.fxml", "Notifications",
                "Notifications liées à votre compte.", notificationButton);
        selectionner(notificationButton);
    }

    @FXML
    private void handleDeconnexion() {
        if (closed || deconnexionEnCours) return;
        deconnexionEnCours = true;
        if (deconnexionButton != null) deconnexionButton.setDisable(true);
        afficherMessage("DÃ©connexion en coursâ€¦", false);
        Task<Void> tache = new Task<>() {
            @Override protected Void call() { authService.logout(); return null; }
        };
        tache.setOnSucceeded(e -> {
            if (closed) return;
            fermerPageActive();
            if (onDeconnexion != null) onDeconnexion.run();
        });
        tache.setOnFailed(e -> {
            if (closed) return;
            deconnexionEnCours = false;
            if (deconnexionButton != null) deconnexionButton.setDisable(false);
            afficherMessage(messageErreur(tache.getException()), true);
        });
        databaseExecutor.execute(tache);
    }

    private void afficherVue(String cheminFxml, String titre, String sousTitre, Button boutonActif) {
        if (closed || contentArea == null) return;
        try {
            // Fail-closed: toute navigation exige une session valide.
            sessionManager.requireSession();
        } catch (AuthenticationException e) {
            afficherMessage(messageErreur(e), true);
            if (onSessionInvalide != null) onSessionInvalide.run();
            return;
        }
        pendingPageTasks = new DatabaseTaskRunner(databaseExecutor);
        NavigationManager.LoadedView<?> vueChargee = null;
        try {
            vueChargee = NavigationManager.loadWithController(cheminFxml, this::creerControleur);
            postWire(vueChargee.controller());
            Node root = vueChargee.root();
            // Les dashboards RH/Comptable embarquent parfois leur propre sidebar : on la retire.
            if (root instanceof BorderPane bp && bp.getLeft() != null) {
                Node left = bp.getLeft();
                if (left.getStyleClass().contains("sidebar") || left.getStyleClass().contains("app-sidebar")) {
                    bp.setLeft(null);
                }
            }
            pendingPageTasks.attachView(root);
            contentArea.getChildren().setAll(root);
            fermerPageActive();
            activePageTasks = pendingPageTasks;
            pendingPageTasks = null;
            activePageController = vueChargee.controller();
            moduleTitleLabel.setText(titre);
            moduleSubtitleLabel.setText(sousTitre == null ? "" : sousTitre);
            selectionner(boutonActif);
            afficherMessage(null, false);
        } catch (AuthenticationException | AuthorizationException e) {
            fermerControleurNonActive(vueChargee);
            fermerPendingPageConnections();
            afficherMessage(messageErreur(e), true);
            if (e instanceof AuthenticationException && onSessionInvalide != null) {
                onSessionInvalide.run();
            }
        } catch (Exception e) {
            fermerControleurNonActive(vueChargee);
            fermerPendingPageConnections();
            afficherMessage("Impossible d'ouvrir l'ecran : " + titre + " : " + messageErreur(e), true);
            e.printStackTrace();
        }
    }

    private void fermerControleurNonActive(NavigationManager.LoadedView<?> vue) {
        if (vue == null || vue.controller() == activePageController) return;
        if (vue.controller() instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception e) {
                afficherMessage("Erreur lors de la fermeture de l'écran non activé : " + messageErreur(e), true);
            }
        }
    }

    private void fermerPageActive() {
        if (activePageController instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception e) {
                afficherMessage("Erreur lors de la fermeture de l'écran précédent : " + messageErreur(e), true);
            }
        }
        activePageController = null;
        if (activePageTasks != null) activePageTasks.close();
        activePageTasks = null;
    }

    private void fermerPendingPageConnections() {
        if (pendingPageTasks != null) pendingPageTasks.close();
        pendingPageTasks = null;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        fermerPendingPageConnections();
        fermerPageActive();
    }

    private void selectionner(Button actif) {
        for (Button b : navButtons) {
            b.getStyleClass().remove("sidebar-nav-active");
            if (!b.getStyleClass().contains("sidebar-nav")) b.getStyleClass().add("sidebar-nav");
        }
        if (profilButton != null) profilButton.getStyleClass().remove("sidebar-nav-active");
        if (notificationButton != null) notificationButton.getStyleClass().remove("sidebar-nav-active");
        if (actif != null && !actif.getStyleClass().contains("sidebar-nav-active")) {
            actif.getStyleClass().add("sidebar-nav-active");
        }
    }

    private Object creerControleur(Class<?> type) {
        try {
            if (type == AdminDashboardController.class) return new AdminDashboardController(dashboardService, authorizationService);
            if (type == UtilisateursController.class) return new UtilisateursController(utilisateurService);
            if (type == ParametresController.class) return new ParametresController(parametreSystemeService, authorizationService);
            if (type == SauvegardesController.class) return new SauvegardesController();
            if (type == AuditController.class) return new AuditController(auditService);
            if (type == ProfilController.class) {
                ProfilController c = new ProfilController(utilisateurService, authService);
                c.setOnDeconnexion(onDeconnexion);
                return c;
            }
            if (type == RHDashboardController.class) return new RHDashboardController(dashboardService, sessionManager, pendingPageTasks);
            if (type == DashboardController.class) return new DashboardController(dashboardService, pendingPageTasks);
            if (type == ClientController.class) return new ClientController(new ClientService());
            if (type == DemandeDepenseComptableController.class) return new DemandeDepenseComptableController(new DemandeDepenseService());
            if (type == DepenseController.class) return new DepenseController(new DepenseService());
            if (type == DocumentController.class) return new DocumentController(new DocumentService());
            if (type == PaiementController.class) return new PaiementController(new PaiementExpeditionService());
            if (type == ExpeditionsComptableController.class) {
                return new ExpeditionsComptableController();
            }
            if (type == NotificationController.class) {
                NotificationController nc = new NotificationController(
                        new NotificationService(new NotificationDAOImpl(), new UtilisateurDAOImpl()),
                        () -> {
                            try (Connection connection = DatabaseConnection.getConnection()) {
                                return new FermeDAOImpl(connection).findAll();
                            } catch (java.sql.SQLException e) {
                                return List.of();
                            }
                        });
                nc.setOnNotificationsChanged(() -> sessionManager.getCurrentSession()
                        .ifPresent(s -> rafraichirBadgeNotifications(s.idUtilisateur())));
                return nc;
            }
            if (type == RapportController.class) return new RapportController(new RapportService(
                    new RecolteDAOImpl(), new ExpeditionDAOImpl(), new com.orangia.dao.impl.DepenseDAOImpl(),
                    new com.orangia.dao.impl.DemandeDepenseDAOImpl(),
                    new com.orangia.dao.impl.PaiementExpeditionDAOImpl(), new StockDAOImpl(),
                    null, new com.orangia.dao.impl.ClientDAOImpl(),
                    (debut, fin) -> {
                        try (Connection connection = DatabaseConnection.getConnection()) {
                            return new SalaireDAOImpl(connection).findCoutAgregeParPeriode(debut, fin);
                        } catch (java.sql.SQLException e) {
                            throw new IllegalStateException("Impossible de lire les coûts salariaux agrégés RH.", e);
                        }
                    }, () -> {
                        try (Connection connection = DatabaseConnection.getConnection()) {
                            return new FermeDAOImpl(connection).findAll();
                        } catch (java.sql.SQLException e) {
                            throw new IllegalStateException("Impossible de lire les fermes pour le rapport.", e);
                        }
                    }));
            if (type == RecoltesStockComptableController.class) {
                DatabaseTaskRunner runner = pendingPageTasks;
                return new RecoltesStockComptableController(runner, () -> {
                    RecolteService recoltes = newRecolteService(ouvrirConnexionPage(runner));
                    StockService stock = newStockService(ouvrirConnexionPage(runner));
                    return new RecoltesStockServices(recoltes, stock);
                });
            }
            return type.getDeclaredConstructor().newInstance();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de crÃ©er le contrÃ´leur : " + type.getName(), e);
        }
    }

    private void postWire(Object controller) {
        if (controller instanceof TaskScopedController taskScopedController) {
            taskScopedController.setDatabaseTaskRunner(pendingPageTasks);
        }
        UserSession session = sessionManager.getCurrentSession().orElse(null);
        Utilisateur acteur = sessionToUtilisateur(session);
        DatabaseTaskRunner runner = pendingPageTasks;

        if (controller instanceof SupervisionController c) {
            lancerInitialisation(runner, () -> {
                AdminWorkspaceServices admin = adminServicesFactory.call();
                OuvrierService ouvriers = new OuvrierService(new OuvrierDAOImpl(),
                        new AffectationOuvrierDAOImpl(), new TarifOuvrierDAOImpl(), null);
                return new SupervisionServices(admin.fermes(), ouvriers);
            }, services -> {
                c.setFermeService(services.fermes());
                c.setOuvrierService(services.ouvriers());
                c.setAuthorizationService(authorizationService);
                c.rafraichir();
            });
        } else if (controller instanceof AdminDashboardController c) {
            c.rafraichir();
        } else if (controller instanceof FermeController c) {
            c.setOnAllerParcelles(() -> afficherVue("/com/orangia/view/admin/parcelles.fxml",
                    "Parcelles", "Gestion des parcelles.", null));
            lancerInitialisation(runner, adminServicesFactory, services -> c.initContext(
                    services.fermes(), utilisateurService, Role.ADMINISTRATEUR, null));
        } else if (controller instanceof ParcelleController c) {
            c.setOnAllerFermes(() -> afficherVue("/com/orangia/view/admin/fermes.fxml",
                    "Fermes", "Gestion des fermes.", null));
            lancerInitialisation(runner, adminServicesFactory, services -> c.initContext(
                    services.parcelles(), services.fermes(), Role.ADMINISTRATEUR, null));
        } else if (controller instanceof UtilisateursController c) {
            c.rafraichir();
        } else if (controller instanceof ParametresController c) {
            c.setOnOuvrirSauvegardes(() -> afficherVue("/com/orangia/view/admin/sauvegardes.fxml",
                    "Sauvegardes et restaurations", "Historique, sauvegarde et restauration sécurisée.", null));
            c.charger();
        } else if (controller instanceof SauvegardesController c) {
            c.init(sauvegardeService, acteur);
        } else if (controller instanceof AuditController c) {
            c.setUtilisateurService(utilisateurService);
            c.rechercher();
        } else if (controller instanceof ProfilController c) {
            c.rafraichir();
        }
        // Responsable
        else if (controller instanceof ResponsableDashboardController c) {
            lancerInitialisation(runner, () -> {
                RecolteService recoltes = newRecolteService(ouvrirConnexionPage(runner));
                StockService stock = newStockService(ouvrirConnexionPage(runner));
                ExpeditionService expeditions = new ExpeditionService(new ExpeditionDAOImpl(), stock);
                return new ResponsableDashboardServices(recoltes, expeditions, stock,
                        newFichePresenceService(), new DemandeDepenseService());
            }, deps -> c.init(deps.recoltes(), deps.expeditions(), deps.stock(), deps.fiches(), deps.demandes(), dashboardService, acteur));
        } else if (controller instanceof RecoltesController c) {
            lancerInitialisation(runner, () -> newRecolteService(ouvrirConnexionPage(runner)), service -> c.init(service, acteur));
        } else if (controller instanceof ExpeditionsController c) {
            lancerInitialisation(runner, () -> new ExpeditionService(new ExpeditionDAOImpl(),
                    newStockService(ouvrirConnexionPage(runner))), service -> c.init(service, acteur));
        } else if (controller instanceof PresencesController c) {
            c.init(newFichePresenceService(), newPresenceService(),
                    new OuvrierService(new OuvrierDAOImpl(), new AffectationOuvrierDAOImpl(), new TarifOuvrierDAOImpl(), null),
                    new DocumentService(), acteur);
        } else if (controller instanceof DemandesDepensesController c) {
            c.init(new DemandeDepenseService(), acteur);
        } else if (controller instanceof ClientResponsableController c) {
            c.init(new ClientService(), acteur);
        } else if (controller instanceof CorrectionResponsableController c) {
            c.init(newCorrectionService(), acteur);
        } else if (controller instanceof HistoriqueResponsableController c) {
            lancerInitialisation(runner, () -> {
                RecolteService recoltes = newRecolteService(ouvrirConnexionPage(runner));
                StockService stock = newStockService(ouvrirConnexionPage(runner));
                return new HistoriqueServices(recoltes, new ExpeditionService(new ExpeditionDAOImpl(), stock));
            }, deps -> c.init(deps.recoltes(), deps.expeditions(), acteur));
        }
        // RH
        else if (controller instanceof OuvriersController c) {
            lancerInitialisation(runner, () -> {
                Connection connection = ouvrirConnexionPage(runner);
                return new OuvrierWorkspaceServices(
                        new OuvrierService(new OuvrierDAOImpl(), new AffectationOuvrierDAOImpl(), new TarifOuvrierDAOImpl(), null),
                        new AffectationService(new AffectationOuvrierDAOImpl()),
                        new FermeService(connection, new FermeDAOImpl(connection), new UtilisateurDAOImpl()));
            }, services -> c.init(services.ouvriers(), services.affectations(), services.fermes(), acteur));
        } else if (controller instanceof ValidationPresencesController c) {
            lancerInitialisation(runner, () -> {
                Connection connection = ouvrirConnexionPage(runner);
                return new FermeService(connection, new FermeDAOImpl(connection), new UtilisateurDAOImpl());
            }, service -> c.init(newFichePresenceService(), newPresenceService(), service,
                    new DocumentService(),
                    new OuvrierService(new OuvrierDAOImpl(), new AffectationOuvrierDAOImpl(), new TarifOuvrierDAOImpl(), null),
                    parametreSystemeService,
                    acteur));
        } else if (controller instanceof AffectationsController c) {
            c.init(new AffectationService(new AffectationOuvrierDAOImpl()), acteur);
        } else if (controller instanceof SalairesController c) {
            lancerInitialisation(runner, () -> {
                Connection conn = ouvrirConnexionPage(runner);
                SalaireService salaires = new SalaireService(new SalaireDAOImpl(conn), new PresenceDAOImpl(),
                        new TarifOuvrierDAOImpl(), new AffectationOuvrierDAOImpl(), new OuvrierDAOImpl(),
                        parametreSystemeService::getParametresTravailSnapshot, null);
                Connection fermeConn = ouvrirConnexionPage(runner);
                OuvrierService ouvriers = new OuvrierService(new OuvrierDAOImpl(), new AffectationOuvrierDAOImpl(), new TarifOuvrierDAOImpl(), null);
                FermeService fermes = new FermeService(fermeConn, new FermeDAOImpl(fermeConn), new UtilisateurDAOImpl());
                return new SalairesWorkspaceServices(salaires, ouvriers, fermes);
            }, services -> c.init(services.salaires(), services.ouvriers(), services.fermes(),
                    new TarifService(new TarifOuvrierDAOImpl()), acteur));
        } else if (controller instanceof PaiementsSalairesController c) {
            lancerInitialisation(runner, () -> {
                Connection conn = ouvrirConnexionPage(runner);
                PaiementService paiements = new PaiementService(conn, new SalaireDAOImpl(conn), new PaiementSalaireDAOImpl(conn));
                Connection fermeConn = ouvrirConnexionPage(runner);
                FermeService fermes = new FermeService(fermeConn, new FermeDAOImpl(fermeConn), new UtilisateurDAOImpl());
                OuvrierService ouvriers = new OuvrierService(new OuvrierDAOImpl(), new AffectationOuvrierDAOImpl(), new TarifOuvrierDAOImpl(), null);
                return new PaiementsSalairesWorkspaceServices(paiements, fermes, ouvriers);
            }, services -> c.init(services.paiements(), services.fermes(), services.ouvriers(), acteur));
        } else if (controller instanceof TarifsController c) {
            c.init(new TarifService(new TarifOuvrierDAOImpl()), acteur);
        } else if (controller instanceof RapportsRHController c) {
            lancerInitialisation(runner, () -> {
                Connection conn = ouvrirConnexionPage(runner);
                return new RapportRHService(new SalaireDAOImpl(conn), new PaiementSalaireDAOImpl(conn));
            }, service -> c.init(service, acteur));
        }
        // Comptable
        else if (controller instanceof DashboardController c) {
            c.setUtilisateurConnecte(acteur);
        } else if (controller instanceof ClientController c) {
            c.setUtilisateurConnecte(acteur);
            c.chargerClients();
        } else if (controller instanceof DepenseController c) {
            c.setUtilisateurConnecte(acteur);
            c.chargerDepenses();
        } else if (controller instanceof DemandeDepenseComptableController c) {
            c.setUtilisateurConnecte(acteur);
            c.chargerDemandes();
        } else if (controller instanceof PaiementController c) {
            c.setUtilisateurConnecte(acteur);
            c.chargerPaiements();
        } else if (controller instanceof ExpeditionsComptableController c) {
            lancerInitialisation(runner, () -> {
                PaiementExpeditionService paiements = new PaiementExpeditionService();
                ExpeditionService expeditionService = new ExpeditionService(new ExpeditionDAOImpl(),
                        newStockService(ouvrirConnexionPage(runner)), paiements);
                Connection fermeConnection = ouvrirConnexionPage(runner);
                FermeService fermeService = new FermeService(fermeConnection,
                        new FermeDAOImpl(fermeConnection), new com.orangia.dao.impl.UtilisateurDAOImpl());
                return new ComptableExpeditionServices(expeditionService, fermeService, paiements);
            }, services -> c.init(services.expeditions(), services.paiements(),
                    new ClientService(), services.fermes(), acteur));
        } else if (controller instanceof RecoltesStockComptableController c) {
            c.setUtilisateurConnecte(acteur);
        } else if (controller instanceof DocumentController c) {
            c.setUtilisateurConnecte(acteur);
        } else if (controller instanceof RapportController c) {
            c.setUtilisateurConnecte(acteur);
        } else if (controller instanceof NotificationController c) {
            c.setUtilisateurConnecte(acteur);
        }
    }

    private void rafraichirBadgeNotifications(Long idUtilisateur) {
        if (closed || notificationButton == null || idUtilisateur == null) return;
        Task<Integer> tache = new Task<>() {
            @Override protected Integer call() {
                return new NotificationService(new NotificationDAOImpl()).compterNonLues(idUtilisateur);
            }
        };
        tache.setOnSucceeded(e -> {
            if (closed || notificationButton == null) return;
            Integer count = tache.getValue();
            notificationButton.setText(count != null && count > 0
                    ? "Notifications (" + count + ")"
                    : "Notifications");
        });
        databaseExecutor.execute(tache);
    }

    private <T> void lancerInitialisation(DatabaseTaskRunner runner, java.util.concurrent.Callable<T> factory,
                                          java.util.function.Consumer<T> onReady) {
        runner.submit(factory, onReady, erreur -> afficherMessage(
                "Initialisation de l'écran impossible : " + messageErreur(erreur), true));
    }

    private Connection ouvrirConnexionPage(DatabaseTaskRunner runner) throws Exception {
        Connection connection = DatabaseConnection.getConnection();
        runner.own(connection);
        return connection;
    }

    private RecolteService newRecolteService(Connection connection) {
        return new RecolteService(new RecolteDAOImpl(), new ParcelleDAOImpl(connection));
    }

    private StockService newStockService(Connection connection) {
        return new StockService(new StockDAOImpl(), new FermeDAOImpl(connection));
    }

    private static FichePresenceService newFichePresenceService() {
        return new FichePresenceService(new FichePresenceDAOImpl(), new com.orangia.database.TransactionManager(),
                new com.orangia.service.JournalActionService(new com.orangia.dao.impl.JournalActionDAOImpl()));
    }

    private static CorrectionService newCorrectionService() {
        return new CorrectionService(new DemandeCorrectionDAOImpl(), new PresenceDAOImpl(),
                new FichePresenceDAOImpl(), new com.orangia.database.TransactionManager(),
                new com.orangia.service.JournalActionService(new com.orangia.dao.impl.JournalActionDAOImpl()));
    }
    private PresenceService newPresenceService() {
        return new PresenceService(new PresenceDAOImpl(), new FichePresenceDAOImpl(), null,
                parametreSystemeService::getParametresTravailSnapshot, new AffectationOuvrierDAOImpl(),
                new com.orangia.database.TransactionManager(),
                new com.orangia.service.JournalActionService(new com.orangia.dao.impl.JournalActionDAOImpl()));
    }

    private static Utilisateur sessionToUtilisateur(UserSession session) {
        if (session == null) return null;
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(session.idUtilisateur());
        u.setIdentifiant(session.identifiant());
        u.setRole(session.role());
        u.setIdFerme(session.idFerme());
        u.setStatut(session.statut());
        u.setNom(session.nom());
        u.setPrenom(session.prenom());
        return u;
    }


    private void appliquerThemeRole() {
        if (sidebar == null || sidebar.getParent() == null) return;
        javafx.scene.Parent root = sidebar.getParent();
        root.getStyleClass().removeAll("workspace-admin", "workspace-rh", "workspace-comptable", "workspace-responsable");
        if (role == null) return;
        switch (role) {
            case ADMINISTRATEUR -> root.getStyleClass().add("workspace-admin");
            case RH -> root.getStyleClass().add("workspace-rh");
            case COMPTABLE -> root.getStyleClass().add("workspace-comptable");
            case RESPONSABLE -> root.getStyleClass().add("workspace-responsable");
            default -> { }
        }
    }
    private void afficherUtilisateur(UserSession session) {
        if (session == null) return;
        if (utilisateurLabel != null) utilisateurLabel.setText(nomComplet(session));
        if (roleLabel != null) roleLabel.setText(WorkspaceSelectionController.libelleEspace(session.role()));
    }

    private static String nomComplet(UserSession session) {
        String prenom = session.prenom() == null ? "" : session.prenom().trim();
        String nom = session.nom() == null ? "" : session.nom().trim();
        String complet = (prenom + " " + nom).trim();
        return complet.isEmpty() ? session.identifiant() : complet;
    }

    private static String messageErreur(Throwable erreur) {
        if (erreur == null) return "Une erreur inattendue est survenue.";
        Throwable cause = erreur;
        while (cause.getCause() != null && (cause.getMessage() == null || cause.getMessage().isBlank())) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return (message == null || message.isBlank()) ? "Une erreur inattendue est survenue." : message;
    }

    private void afficherMessage(String message, boolean erreur) {
        if (messageLabel == null) return;
        boolean visible = message != null && !message.isBlank();
        messageLabel.setText(visible ? message : "");
        messageLabel.setVisible(visible);
        messageLabel.setManaged(visible);
        messageLabel.getStyleClass().removeAll("message-error", "message-success");
        if (erreur) messageLabel.getStyleClass().add("message-error");
        else if (visible) messageLabel.getStyleClass().add("message-success");
    }
}
