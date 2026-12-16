package com.orangia;

import com.orangia.controller.admin.AdminDashboardController;
import com.orangia.controller.admin.AuditController;
import com.orangia.controller.admin.FermeController;
import com.orangia.controller.admin.ParametresController;
import com.orangia.controller.admin.ParcelleController;
import com.orangia.controller.admin.ProfilController;
import com.orangia.controller.admin.SauvegardesController;
import com.orangia.controller.admin.UtilisateursController;
import com.orangia.controller.auth.AdminLoginController;
import com.orangia.controller.auth.LoginController;
import com.orangia.controller.auth.WorkspaceSelectionController;
import com.orangia.controller.common.MainLayoutController;
import com.orangia.dao.impl.FermeDAOImpl;
import com.orangia.dao.impl.JournalActionDAOImpl;
import com.orangia.dao.impl.ParametreSystemeDAOImpl;
import com.orangia.dao.impl.ParcelleDAOImpl;
import com.orangia.dao.impl.SauvegardeDAOImpl;
import com.orangia.dao.impl.TentativeConnexionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.DatabaseConfig;
import com.orangia.database.DatabaseConnection;
import com.orangia.database.DemoDatabaseRuntime;
import com.orangia.database.TransactionManager;
import com.orangia.model.Role;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuditService;
import com.orangia.service.AuthService;
import com.orangia.service.DashboardService;
import com.orangia.service.FermeService;
import com.orangia.service.JournalActionService;
import com.orangia.service.ParametreSystemeService;
import com.orangia.service.ParcelleService;
import com.orangia.service.SauvegardeService;
import com.orangia.service.UtilisateurService;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.PostgresProcessExecutor;
import com.orangia.util.TaskScopedController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class Main extends Application {
    private static RuntimeException databaseStartupFailure;
    private Stage stage;

    private final SessionManager sessionManager = new SessionManager();
    private final AuthorizationService authorizationService = new AuthorizationService(sessionManager);
    private final PasswordHasher passwordHasher = new PasswordHasher();
    private final AdminCodeHasher adminCodeHasher = new AdminCodeHasher();
    private final TransactionManager transactionManager = new TransactionManager();

    private final UtilisateurDAO utilisateurDAO = new UtilisateurDAOImpl();
    private final TentativeConnexionDAO tentativeConnexionDAO = new TentativeConnexionDAOImpl();
    private final JournalActionDAO journalActionDAO = new JournalActionDAOImpl();

    private final JournalActionService journalActionService = new JournalActionService(journalActionDAO);
    private final AuthService authService = new AuthService(
            utilisateurDAO,
            tentativeConnexionDAO,
            passwordHasher,
            adminCodeHasher,
            sessionManager,
            authorizationService,
            journalActionService,
            transactionManager
    );
    private final UtilisateurService utilisateurService = new UtilisateurService(
            utilisateurDAO,
            passwordHasher,
            adminCodeHasher,
            authorizationService,
            journalActionService,
            transactionManager
    );
    private final DashboardService dashboardService = new DashboardService();
    private final ParametreSystemeService parametreSystemeService = new ParametreSystemeService(
            new ParametreSystemeDAOImpl(), authorizationService, journalActionService, transactionManager);
    private final SauvegardeService sauvegardeService = new SauvegardeService(
            new SauvegardeDAOImpl(), parametreSystemeService, journalActionService,
            new PostgresProcessExecutor(),
            new SauvegardeService.DatabaseOptions(DatabaseConfig.getUrl(), DatabaseConfig.getUser(), DatabaseConfig.getPassword()),
            () -> {
                try (Connection connection = DatabaseConnection.getConnection()) {
                    return connection.getMetaData().getDatabaseMajorVersion();
                } catch (SQLException e) {
                    throw new IllegalStateException("Version du serveur PostgreSQL indisponible.", e);
                }
            });
    private final AuditService auditService = new AuditService(journalActionDAO, authorizationService);
    private final ExecutorService databaseExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "orangia-database-worker");
        thread.setDaemon(true);
        return thread;
    });

    private volatile FermeService fermeService;
    private volatile ParcelleService parcelleService;
    private MainLayoutController activeLayoutController;
    private DatabaseTaskRunner activeViewTasks;
    private DatabaseTaskRunner pendingViewTasks;
    /** Connexion partagée par les DAO fermes/parcelles, sérialisés sur databaseExecutor. */
    private volatile Connection connexionAdmin;

    /**
     * Instancie paresseusement les services Fermes/Parcelles : la base n'est
     * contactee qu'a l'ouverture de ces ecrans, pas au demarrage de l'application.
     */
    private MainLayoutController.AdminWorkspaceServices creerServicesAdmin() throws SQLException {
        if (fermeService != null && parcelleService != null && connexionAdmin != null) {
            try {
                if (!connexionAdmin.isClosed()) {
                    return new MainLayoutController.AdminWorkspaceServices(fermeService, parcelleService);
                }
            } catch (SQLException ignored) {
                // Une connexion dont l'état ne peut pas être vérifié est remplacée.
            }
            Connection ancienneConnexion = connexionAdmin;
            fermeService = null;
            parcelleService = null;
            connexionAdmin = null;
            fermerConnexionAdmin(ancienneConnexion);
        }
        Connection connection = null;
        try {
            connection = DatabaseConnection.getConnection();
            FermeDAO fermeDAO = new FermeDAOImpl(connection);
            ParcelleDAO parcelleDAO = new ParcelleDAOImpl(connection);
            FermeService serviceFerme = new FermeService(connection, fermeDAO, utilisateurDAO);
            ParcelleService serviceParcelle = new ParcelleService(fermeDAO, parcelleDAO);
            // The connection belongs to the application, not to a screen. Publish
            // it here so it remains owned even if a screen closes before its
            // JavaFX success callback is delivered.
            connexionAdmin = connection;
            fermeService = serviceFerme;
            parcelleService = serviceParcelle;
            return new MainLayoutController.AdminWorkspaceServices(serviceFerme, serviceParcelle);
        } catch (SQLException e) {
            fermerConnexionAdmin(connection);
            throw new IllegalStateException("Connexion a la base impossible (fermes/parcelles).", e);
        } catch (RuntimeException e) {
            fermerConnexionAdmin(connection);
            throw e;
        }
    }

    private void fermerConnexionAdmin(Connection connection) {
        if (connection == null) return;
        try {
            connection.close();
        } catch (SQLException ignored) {
            // Échec d'initialisation : libération au mieux, l'erreur principale reste prioritaire.
        }
    }

    @Override
    public void stop() {
        sauvegardeService.close();
        if (activeLayoutController != null) {
            activeLayoutController.close();
            activeLayoutController = null;
        }
        if (activeViewTasks != null) {
            activeViewTasks.close();
            activeViewTasks = null;
        }
        databaseExecutor.shutdown();
        boolean interrupted = false;
        while (!databaseExecutor.isTerminated()) {
            try {
                databaseExecutor.awaitTermination(1, TimeUnit.DAYS);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (connexionAdmin != null) {
            fermerConnexionAdmin(connexionAdmin);
            connexionAdmin = null;
        }
        DemoDatabaseRuntime.stop();
        if (interrupted) Thread.currentThread().interrupt();
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        if (databaseStartupFailure != null) {
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(
                    javafx.scene.control.Alert.AlertType.ERROR);
            alert.setTitle("Base de démonstration indisponible");
            alert.setHeaderText("Orangia n'a pas pu initialiser sa base PostgreSQL locale.");
            alert.setContentText(databaseStartupFailure.getMessage());
            alert.showAndWait();
            javafx.application.Platform.exit();
            return;
        }
        stage.setMinWidth(1100);
        stage.setMinHeight(700);
        configurerIcone(stage);
        afficherAccueil();
        sauvegardeService.demarrerSauvegardeAutomatique();
        stage.centerOnScreen();
        stage.show();
    }

    public void afficherFermes() throws IOException {
        chargerVue(
                "/com/orangia/view/admin/fermes.fxml",
                "ORANGIA - Gestion des Fermes"
        );
    }

    public void afficherParcelles() throws IOException {
        chargerVue(
                "/com/orangia/view/admin/parcelles.fxml",
                "ORANGIA - Gestion des Parcelles"
        );
    }

    private void afficherAccueil() throws IOException {
        if (activeLayoutController != null) {
            activeLayoutController.close();
            activeLayoutController = null;
        }
        WorkspaceSelectionController controller = chargerVue(
                "/com/orangia/view/auth/WelcomeView.fxml",
                "ORANGIA - Choix de l'espace");
        controller.setOnEspaceSelectionne(role -> {
            try {
                afficherConnexion(role);
            } catch (IOException e) {
                throw new IllegalStateException("Impossible d'ouvrir l'interface de connexion.", e);
            }
        });
    }

    private void afficherConnexion(Role role) throws IOException {
        boolean admin = role == Role.ADMINISTRATEUR;
        String titre = admin
                ? "ORANGIA - Connexion Administrateur"
                : "ORANGIA - Connexion " + WorkspaceSelectionController.libelleEspace(role);

        if (admin) {
            AdminLoginController controller = chargerVue("/com/orangia/view/common/admin-login.fxml", titre);
            controller.setAuthService(authService);
            controller.setUtilisateurService(utilisateurService);
            controller.setOnRetour(() -> {
                try {
                    sessionManager.invalidate();
                    afficherAccueil();
                } catch (IOException e) {
                    throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                }
            });
            controller.setOnLoginSuccess(this::afficherEspaceApresConnexion);
        } else {
            LoginController controller = chargerVue("/com/orangia/view/common/login.fxml", titre);
            controller.setAuthService(authService);
            controller.setEspace(role);
            controller.setOnRetour(() -> {
                try {
                    sessionManager.invalidate();
                    afficherAccueil();
                } catch (IOException e) {
                    throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                }
            });
            controller.setOnLoginSuccess(this::afficherEspaceApresConnexion);
        }
    }

    private void afficherEspaceApresConnexion(UserSession session) {
        try {
            if (session == null || session.role() == null) {
                sessionManager.invalidate();
                afficherAccueil();
                return;
            }
            afficherEspace(session.role());
        } catch (IOException e) {
            throw new IllegalStateException("Impossible d'ouvrir l'espace utilisateur.", e);
        }
    }

    private void afficherEspace(Role role) throws IOException {
        UserSession session = sessionManager.getCurrentSession().orElse(null);
        if (session == null || session.role() == null || session.role() != role) {
            sessionManager.invalidate();
            afficherAccueil();
            return;
        }
        MainLayoutController controller = chargerVue(
                "/com/orangia/view/common/main-layout.fxml",
                "ORANGIA - Espace " + WorkspaceSelectionController.libelleEspace(role));
        if (activeLayoutController != null) {
            activeLayoutController.close();
        }
        activeLayoutController = controller;
        controller.setOnDeconnexion(() -> {
            try {
                sessionManager.invalidate();
                afficherAccueil();
            } catch (IOException e) {
                throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
            }
        });
        controller.setOnSessionInvalide(() -> {
            try {
                sessionManager.invalidate();
                afficherAccueil();
            } catch (IOException e) {
                throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
            }
        });
        controller.afficherShell();
    }

    private <T> T chargerVue(String cheminFxml, String titre) throws IOException {
        URL fxml = Objects.requireNonNull(
                getClass().getResource(cheminFxml),
                "Vue introuvable : " + cheminFxml
        );
        DatabaseTaskRunner pageTasks = new DatabaseTaskRunner(databaseExecutor);
        pendingViewTasks = pageTasks;
        FXMLLoader loader = new FXMLLoader(fxml);
        loader.setControllerFactory(this::creerControleur);
        Parent root;
        try {
            root = loader.load();
        } catch (IOException | RuntimeException e) {
            pageTasks.close();
            pendingViewTasks = null;
            throw e;
        }

        T controller = loader.getController();
        pageTasks.attachView(root);
        if (controller instanceof TaskScopedController scopedController) {
            scopedController.setDatabaseTaskRunner(pageTasks);
        }
        if (controller instanceof FermeController fc) {
            UserSession s = sessionManager.getCurrentSession().orElse(null);
            Role role = (s != null) ? s.role() : null;
            Long idFerme = (s != null) ? s.idFerme() : null;
            fc.setOnAllerParcelles(() -> {
                try {
                    afficherParcelles();
                } catch (IOException e) {
                    throw new IllegalStateException("Impossible d'ouvrir les parcelles.", e);
                }
            });
            fc.setOnQuitter(() -> {
                try {
                    sessionManager.invalidate();
                    afficherAccueil();
                } catch (IOException e) {
                    throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                }
            });
            if (role != null) {
                pageTasks.submit(this::creerServicesAdmin, services -> {
                    fc.initContext(fermeService, utilisateurService, role, idFerme);
                }, erreur -> afficherErreurChargementAdmin(erreur));
            }
        } else if (controller instanceof ParcelleController pc) {
            pc.setOnAllerFermes(() -> {
                try {
                    afficherFermes();
                } catch (IOException e) {
                    throw new IllegalStateException("Impossible d'ouvrir les fermes.", e);
                }
            });
            pc.setOnQuitter(() -> {
                try {
                    sessionManager.invalidate();
                    afficherAccueil();
                } catch (IOException e) {
                    throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                }
            });
            UserSession s = sessionManager.getCurrentSession().orElse(null);
            Role role = (s != null) ? s.role() : null;
            Long idFerme = (s != null) ? s.idFerme() : null;
            if (role != null) {
                pageTasks.submit(this::creerServicesAdmin, services -> {
                    pc.initContext(parcelleService, fermeService, role, idFerme);
                }, erreur -> afficherErreurChargementAdmin(erreur));
            }
        }

        Scene scene = stage.getScene();
        if (scene == null) {
            scene = new Scene(root);
            appliquerStylesGlobaux(scene);
            stage.setScene(scene);
        } else {
            scene.setRoot(root);
        }
        if (activeViewTasks != null) activeViewTasks.close();
        activeViewTasks = pageTasks;
        pendingViewTasks = null;
        stage.setTitle(titre);
        return controller;
    }

    private void afficherErreurChargementAdmin(Throwable erreur) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR);
        alert.setTitle("Initialisation de l'administration");
        alert.setHeaderText("Connexion à la base de données impossible.");
        alert.setContentText(erreur == null || erreur.getMessage() == null ? "Erreur inconnue." : erreur.getMessage());
        alert.showAndWait();
    }

    /**
     * Attache les feuilles de style globales (tokens, composants, tableau de bord)
     * a la scene principale afin d'assurer une coherence visuelle sur tous les ecrans.
     */
    private void configurerIcone(Stage stage) {
        // Charger plusieurs tailles pour que Windows choisisse la plus nette (barre de titre + barre des taches).
        String[] icones = {
                "/com/orangia/images/icons/icon-16.png",
                "/com/orangia/images/icons/icon-32.png",
                "/com/orangia/images/icons/icon-48.png",
                "/com/orangia/images/icons/icon-64.png",
                "/com/orangia/images/icons/icon-128.png",
                "/com/orangia/images/icons/icon-256.png",
                "/com/orangia/images/icons/icon-512.png"
        };
        boolean auMoinsUne = false;
        for (String chemin : icones) {
            try (var flux = getClass().getResourceAsStream(chemin)) {
                if (flux != null) {
                    stage.getIcons().add(new Image(flux));
                    auMoinsUne = true;
                }
            } catch (Exception ignored) {
                // Une taille manquante ne doit pas bloquer le chargement des autres.
            }
        }
        if (!auMoinsUne) {
            try (var flux = getClass().getResourceAsStream("/com/orangia/images/icons/icon.png")) {
                if (flux != null) {
                    stage.getIcons().add(new Image(flux));
                }
            } catch (Exception ignored) {
                // L'icone est optionnelle : l'application reste fonctionnelle sans.
            }
        }
    }

    private void appliquerStylesGlobaux(Scene scene) {
        String[] feuilles = {
                "/com/orangia/css/global.css",
                "/com/orangia/css/components.css",
                "/com/orangia/css/dashboard.css"
        };
        for (String chemin : feuilles) {
            URL url = getClass().getResource(chemin);
            if (url != null) {
                String css = url.toExternalForm();
                if (!scene.getStylesheets().contains(css)) {
                    scene.getStylesheets().add(css);
                }
            }
        }
    }

    private Object creerControleur(Class<?> type) {
        try {
            if (type == WorkspaceSelectionController.class) {
                return new WorkspaceSelectionController();
            }
            if (type == LoginController.class) {
                return new LoginController(authService);
            }
            if (type == AdminLoginController.class) {
                return new AdminLoginController(authService, utilisateurService);
            }
            if (type == MainLayoutController.class) {
                return new MainLayoutController(
                        sessionManager,
                        authorizationService,
                        authService,
                        dashboardService,
                        utilisateurService,
                        parametreSystemeService,
                        auditService,
                        databaseExecutor,
                        this::creerServicesAdmin,
                        sauvegardeService
                );
            }
            if (type == AdminDashboardController.class) {
                return new AdminDashboardController(dashboardService, authorizationService);
            }
            if (type == UtilisateursController.class) {
                return new UtilisateursController(utilisateurService);
            }
            if (type == ParametresController.class) {
                return new ParametresController(parametreSystemeService, authorizationService);
            }
            if (type == SauvegardesController.class) {
                return new SauvegardesController();
            }
            if (type == AuditController.class) {
                return new AuditController(auditService);
            }
            if (type == ProfilController.class) {
                ProfilController controller = new ProfilController(utilisateurService, authService);
                controller.setOnDeconnexion(() -> {
                    try {
                        sessionManager.invalidate();
                        afficherAccueil();
                    } catch (IOException e) {
                        throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                    }
                });
                return controller;
            }
            if (type == FermeController.class) {
                return new FermeController();
            }
            if (type == ParcelleController.class) {
                return new ParcelleController();
            }
            return type.getDeclaredConstructor().newInstance();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de creer le controleur : " + type.getName(), e);
        }
    }

    public static void main(String[] args) {
        try {
            DemoDatabaseRuntime.startIfBundled();
        } catch (RuntimeException e) {
            databaseStartupFailure = e;
            System.err.println("Démarrage de la base de démonstration impossible: " + e.getMessage());
        }
        launch(args);
    }
}
