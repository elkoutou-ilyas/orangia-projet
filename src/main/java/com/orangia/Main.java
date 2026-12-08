package com.orangia;

import com.orangia.controller.admin.AdminDashboardController;
import com.orangia.controller.admin.ProfilController;
import com.orangia.controller.auth.AdminLoginController;
import com.orangia.controller.admin.FermeController;
import com.orangia.controller.admin.ParcelleController;
import com.orangia.controller.auth.DashboardAdminController;
import com.orangia.controller.auth.LoginController;
import com.orangia.controller.auth.WorkspaceSelectionController;
import com.orangia.controller.common.MainLayoutController;
import com.orangia.dao.impl.JournalActionDAOImpl;
import com.orangia.dao.impl.ParametreSystemeDAOImpl;
import com.orangia.dao.impl.TentativeConnexionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.ParametreSystemeDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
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
import com.orangia.service.UtilisateurService;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

public class Main extends Application {

    private static final String BASE = "/com/orangia/view/responsable/";

    @Override
    public void start(Stage stage) throws IOException {

        URL fxml = getClass().getResource(
                "/com/orangia/view/rh/dashboard.fxml"
        );

        if (fxml == null) {
            throw new IOException("FXML file not found: dashboard.fxml");
        }

        Parent root = FXMLLoader.load(fxml);

        Scene scene = new Scene(root);

        stage.setTitle("ORANGIA - Gestion des fermes");
        stage.setScene(scene);
    public void start(Stage stage) throws Exception {
        String[][] pages = {
                {"dashboard", "🏠  Tableau de bord"},
                {"recoltes", "🍊  Récoltes"},
                {"presences", "✅  Présences"},
                {"demandes-depenses", "💰  Dépenses"},
                {"expeditions", "🚚  Expéditions"},
                {"clients", "👥  Clients"},
                {"corrections", "✏  Corrections"},
                {"historique", "🕘  Historique"}
        };

        BorderPane root = new BorderPane();
        Label logo = new Label("Orangia");
        logo.getStyleClass().add("logo");
        VBox menu = new VBox(8, logo);
        menu.getStyleClass().add("menu");
        ToggleGroup groupe = new ToggleGroup();

        for (String[] page : pages) {
            Parent vue = FXMLLoader.load(getClass().getResource(BASE + page[0] + ".fxml"));
            ToggleButton bouton = new ToggleButton(page[1]);
            bouton.setToggleGroup(groupe);
            bouton.setMaxWidth(Double.MAX_VALUE);
            bouton.setOnAction(e -> {
                bouton.setSelected(true);
                root.setCenter(vue);
            });
            menu.getChildren().add(bouton);
            if (groupe.getSelectedToggle() == null) {
                bouton.fire();
            }
        }

        root.setLeft(menu);
        Scene scene = new Scene(root, 1200, 750);
        scene.getStylesheets().add(getClass().getResource(BASE + "style.css").toExternalForm());
        stage.setTitle("Orangia - Responsable de ferme");
        stage.setScene(scene);
    private Stage stage;

    private final SessionManager sessionManager = new SessionManager();
    private final AuthorizationService authorizationService = new AuthorizationService(sessionManager);
    private final PasswordHasher passwordHasher = new PasswordHasher();
    private final AdminCodeHasher adminCodeHasher = new AdminCodeHasher();
    private final TransactionManager transactionManager = new TransactionManager();

    private final UtilisateurDAO utilisateurDAO = new UtilisateurDAOImpl();
    private final TentativeConnexionDAO tentativeConnexionDAO = new TentativeConnexionDAOImpl();
    private final JournalActionDAO journalActionDAO = new JournalActionDAOImpl();
    private final ParametreSystemeDAO parametreSystemeDAO = new ParametreSystemeDAOImpl();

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
            parametreSystemeDAO,
            authorizationService,
            journalActionService,
            transactionManager
    );
    private final AuditService auditService = new AuditService(journalActionDAO, authorizationService);

    private FermeService fermeService;
    private ParcelleService parcelleService;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        stage.setMinWidth(900);
        stage.setMinHeight(600);

        afficherFermes();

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
        WorkspaceSelectionController controller = chargerVue(
                "/com/orangia/view/common/workspace-selection.fxml",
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
        if (role == Role.ADMINISTRATEUR) {
            AdminLoginController controller = chargerVue(
                    "/com/orangia/view/common/admin-login.fxml",
                    "ORANGIA - Connexion Administrateur");
            controller.setAuthService(authService);
            controller.setUtilisateurService(utilisateurService);
            controller.setOnRetour(this::retourAccueil);
            controller.setOnLoginSuccess(this::afficherEspaceApresConnexion);
            return;
        }

        LoginController controller = chargerVue(
                "/com/orangia/view/common/login.fxml",
                "ORANGIA - Connexion " + WorkspaceSelectionController.libelleEspace(role));
        controller.setAuthService(authService);
        controller.setEspace(role);
        controller.setOnRetour(this::retourAccueil);
        controller.setOnLoginSuccess(this::afficherEspaceApresConnexion);
    }

    private void retourAccueil() {
        try {
            sessionManager.invalidate();
            afficherAccueil();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de revenir à l'accueil.", e);
        }
    }

    private void afficherEspaceApresConnexion(UserSession session) {
        try {
            if (session == null || session.role() == null) {
                sessionManager.invalidate();
                afficherAccueil();
                return;
            }
            switch (session.role()) {
                case ADMINISTRATEUR -> afficherDashboardAdmin();
                case RESPONSABLE, RH, COMPTABLE -> afficherDashboardNonAdmin(session.role());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Impossible d'ouvrir l'espace utilisateur.", e);
        }
    }

    private void afficherDashboardAdmin() throws IOException {
        chargerVue(
                "/com/orangia/view/common/main-layout.fxml",
                "ORANGIA - Tableau de bord Administrateur");
    }

    private void afficherDashboardNonAdmin(Role role) throws IOException {
        chargerVue(
                "/com/orangia/view/admin/profil.fxml",
                "ORANGIA - Espace " + WorkspaceSelectionController.libelleEspace(role));
    }

    private <T> T chargerVue(String cheminFxml, String titre) throws IOException {
        URL fxml = Objects.requireNonNull(
                getClass().getResource(cheminFxml),
                "Vue introuvable : " + cheminFxml
        );
        FXMLLoader loader = new FXMLLoader(fxml);
        loader.setControllerFactory(this::creerControleur);
        Parent root = loader.load();

        T controller = loader.getController();
        if (controller instanceof FermeController fc) {
            UserSession s = sessionManager.getCurrentSession().orElse(null);
            Role role = (s != null && s.role() != null) ? s.role() : Role.ADMINISTRATEUR;
            Long idFerme = (s != null) ? s.idFerme() : null;
            if (fermeService != null && utilisateurService != null) {
                fc.initContext(fermeService, utilisateurService, role, idFerme);
            }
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
                    throw new IllegalStateException("Impossible de revenir à l'accueil.", e);
                }
            });
        } else if (controller instanceof ParcelleController pc) {
            // pc.initContext(parcelleService, fermeService, Role.ADMINISTRATEUR, null);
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
                    throw new IllegalStateException("Impossible de revenir à l'accueil.", e);
                }
            });
        }

        Scene scene = stage.getScene();
        if (scene == null) {
            stage.setScene(new Scene(root));
        } else {
            scene.setRoot(root);
        }
        stage.setTitle(titre);
        return controller;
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
                MainLayoutController controller = new MainLayoutController(
                        sessionManager,
                        authorizationService,
                        authService,
                        dashboardService,
                        utilisateurService,
                        parametreSystemeService,
                        auditService
                );
                controller.setOnDeconnexion(this::retourAccueil);
                return controller;
            }
            if (type == AdminDashboardController.class) {
                return new AdminDashboardController(dashboardService, authorizationService);
            }
            if (type == ProfilController.class) {
                ProfilController controller = new ProfilController(utilisateurService, authService);
                controller.setOnDeconnexion(this::retourAccueil);
                return controller;
            }
            if (type == FermeController.class) {
                return new FermeController(fermeService, utilisateurService);
            }
            if (type == ParcelleController.class) {
                return new ParcelleController(parcelleService, fermeService);
            }
            return type.getDeclaredConstructor().newInstance();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de créer le contrôleur : " + type.getName(), e);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}