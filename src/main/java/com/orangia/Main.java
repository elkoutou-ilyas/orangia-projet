package com.orangia;

import com.orangia.controller.admin.FermeController;
import com.orangia.controller.admin.ParcelleController;
import com.orangia.controller.admin.ProfilController;
import com.orangia.controller.auth.DashboardAdminController;
import com.orangia.controller.auth.LoginController;
import com.orangia.controller.auth.WelcomeController;
import com.orangia.dao.impl.FermeDAOImpl;
import com.orangia.dao.impl.JournalActionDAOImpl;
import com.orangia.dao.impl.ParcelleDAOImpl;
import com.orangia.dao.impl.TentativeConnexionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.DatabaseConnection;
import com.orangia.database.TransactionManager;
import com.orangia.model.Role;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuthService;
import com.orangia.service.DashboardService;
import com.orangia.service.FermeService;
import com.orangia.service.JournalActionService;
import com.orangia.service.ParcelleService;
import com.orangia.service.UtilisateurService;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.net.URL;
import java.util.Objects;

public class Main extends Application {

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

    private FermeService fermeService;
    private ParcelleService parcelleService;
    /** Connexion partagee par les DAO fermes/parcelles (ecran admin, thread JavaFX). */
    private Connection connexionAdmin;

    /**
     * Instancie paresseusement les services Fermes/Parcelles : la base n'est
     * contactee qu'a l'ouverture de ces ecrans, pas au demarrage de l'application.
     */
    private void initialiserServicesAdmin() {
        if (fermeService != null && parcelleService != null) {
            return;
        }
        try {
            connexionAdmin = DatabaseConnection.getConnection();
            FermeDAO fermeDAO = new FermeDAOImpl(connexionAdmin);
            ParcelleDAO parcelleDAO = new ParcelleDAOImpl(connexionAdmin);
            fermeService = new FermeService(connexionAdmin, fermeDAO, utilisateurDAO);
            parcelleService = new ParcelleService(fermeDAO, parcelleDAO);
        } catch (SQLException e) {
            fermeService = null;
            parcelleService = null;
            throw new IllegalStateException("Connexion a la base impossible (fermes/parcelles).", e);
        }
    }

    @Override
    public void stop() {
        if (connexionAdmin != null) {
            try {
                connexionAdmin.close();
            } catch (SQLException ignored) {
                // fermeture de l'application : rien a faire de plus
            }
        }
    }

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        afficherAccueil();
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
                throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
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
                    throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                }
            });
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
                        throw new IllegalStateException("Impossible de revenir a l'accueil.", e);
                    }
                });
                return controller;
            }
            if (type == FermeController.class) {
                initialiserServicesAdmin();
                return new FermeController(fermeService, utilisateurService);
            }
            if (type == ParcelleController.class) {
                initialiserServicesAdmin();
                return new ParcelleController(parcelleService, fermeService);
            }
            return type.getDeclaredConstructor().newInstance();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de creer le controleur : " + type.getName(), e);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}