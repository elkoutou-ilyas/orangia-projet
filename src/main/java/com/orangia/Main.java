
package com.orangia;

import com.orangia.controller.auth.DashboardAdminController;
import com.orangia.controller.auth.LoginController;
import com.orangia.controller.auth.ProfilController;
import com.orangia.controller.auth.WelcomeController;
import com.orangia.dao.impl.JournalActionDAOImpl;
import com.orangia.dao.impl.TentativeConnexionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.model.Role;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuthService;
import com.orangia.service.DashboardService;
import com.orangia.service.JournalActionService;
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
import java.net.URL;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

public class Main extends Application {

    private static final String BASE = "/com/orangia/view/responsable/";

    @Override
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

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        afficherAccueil();
        stage.centerOnScreen();
    @Override
    public void start(Stage stage) throws Exception {

        URL fxml = Main.class.getResource(
                "/com/orangia/view/comptable/clients.fxml");

        if (fxml == null) {
            throw new IllegalStateException(
                    "Impossible de trouver clients.fxml");
        }

        FXMLLoader loader = new FXMLLoader(fxml);
        Parent root = loader.load();

        Scene scene = new Scene(root, 1100, 700);

        stage.setTitle("Orangia - Gestion des clients");
        stage.setScene(scene);
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.show();
    }

    private void afficherAccueil() throws IOException {
        WelcomeController controller = chargerVue(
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
        String vue = admin
                ? "/com/orangia/view/auth/AdminLoginView.fxml"
                : "/com/orangia/view/auth/LoginView.fxml";
        String titre = admin
                ? "ORANGIA - Connexion Administrateur"
                : "ORANGIA - Connexion " + WelcomeController.libelleEspace(role);

        LoginController controller = chargerVue(vue, titre);
        controller.setAuthService(authService);
        controller.setEspace(role);
        controller.setOnRetour(() -> {
            try {
                sessionManager.invalidate();
                afficherAccueil();
            } catch (IOException e) {
                throw new IllegalStateException("Impossible de revenir à l'accueil.", e);
            }
        });
        controller.setOnLoginSuccess(this::afficherEspaceApresConnexion);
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
                "/com/orangia/view/auth/DashboardAdminView.fxml",
                "ORANGIA - Tableau de bord Administrateur");
    }

    private void afficherDashboardNonAdmin(Role role) throws IOException {
        // Aucun Dashboard Responsable/RH/Comptable n'existe dans les fichiers du projet.
        // On ouvre la vue Profil existante pour confirmer l'authentification sans créer de nouveau fichier.
        chargerVue(
                "/com/orangia/view/auth/ProfilView.fxml",
                "ORANGIA - Espace " + WelcomeController.libelleEspace(role));
    }

    private <T> T chargerVue(String cheminFxml, String titre) throws IOException {
        URL fxml = Objects.requireNonNull(
                getClass().getResource(cheminFxml),
                "Vue introuvable : " + cheminFxml
        );
        FXMLLoader loader = new FXMLLoader(fxml);
        loader.setControllerFactory(this::creerControleur);
        Parent root = loader.load();
        Scene scene = stage.getScene();
        if (scene == null) {
            stage.setScene(new Scene(root));
        } else {
            scene.setRoot(root);
        }
        stage.setTitle(titre);
        return loader.getController();
    }

    private Object creerControleur(Class<?> type) {
        try {
            if (type == WelcomeController.class) {
                return new WelcomeController();
            }
            if (type == LoginController.class) {
                return new LoginController(authService, utilisateurService);
            }
            if (type == DashboardAdminController.class) {
                return new DashboardAdminController(dashboardService, authorizationService);
            }
            if (type == ProfilController.class) {
                ProfilController controller = new ProfilController(utilisateurService, authService);
                controller.setOnDeconnexion(() -> {
                    try {
                        sessionManager.invalidate();
                        afficherAccueil();
                    } catch (IOException e) {
                        throw new IllegalStateException("Impossible de revenir à l'accueil.", e);
                    }
                });
                return controller;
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