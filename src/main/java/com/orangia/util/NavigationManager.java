package com.orangia.util;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.function.Function;

/**
 * Utilitaire centralisé de chargement des vues FXML et de navigation.
 *
 * <p>Cette classe est le point d'entrée unique utilisé par les contrôleurs pour
 * charger une vue. Elle ne contient aucune règle métier : elle se limite à
 * résoudre la ressource FXML, construire le contrôleur et appliquer la vue au
 * {@link Stage} courant.</p>
 *
 * <p>Propriétaire : Membre 2 (Sprint 5).</p>
 */
public final class NavigationManager {

    private NavigationManager() {
    }

    /**
     * Vue chargée : racine JavaFX et contrôleur associé.
     */
    public record LoadedView<T>(Parent root, T controller) {
    }

    /**
     * Charge une vue FXML avec le constructeur sans argument de son contrôleur.
     */
    public static Parent load(String fxmlPath) throws IOException {
        return loadWithController(fxmlPath).root();
    }

    /**
     * Charge une vue FXML avec le constructeur sans argument de son contrôleur
     * et retourne également le contrôleur.
     */
    public static LoadedView<Object> loadWithController(String fxmlPath) throws IOException {
        return loadWithController(fxmlPath, null);
    }

    /**
     * Charge une vue FXML en déléguant la création du contrôleur à une fabrique.
     *
     * @param fxmlPath          chemin absolu de la ressource, par exemple
     *                          {@code /com/orangia/view/admin/dashboard.fxml}
     * @param controllerFactory fabrique optionnelle utilisée pour injecter les
     *                          services dans les contrôleurs avant l'appel à
     *                          {@code initialize()}
     */
    @SuppressWarnings("unchecked")
    public static <T> LoadedView<T> loadWithController(
            String fxmlPath,
            Function<Class<?>, Object> controllerFactory
    ) throws IOException {
        Objects.requireNonNull(fxmlPath, "Le chemin de la vue FXML est obligatoire.");

        URL ressource = NavigationManager.class.getResource(fxmlPath);
        if (ressource == null) {
            throw new IOException("Vue FXML introuvable : " + fxmlPath);
        }

        FXMLLoader loader = new FXMLLoader(ressource);
        if (controllerFactory != null) {
            loader.setControllerFactory(controllerFactory::apply);
        }

        Parent root = loader.load();
        return new LoadedView<>(root, (T) loader.getController());
    }

    /**
     * Charge une vue et l'affiche dans le stage courant.
     */
    public static void afficher(Stage stage, String fxmlPath, String titre) throws IOException {
        LoadedView<?> vue = loadWithController(fxmlPath);
        afficher(stage, vue.root(), titre);
    }

    /**
     * Applique une racine JavaFX au stage courant et met à jour le titre.
     */
    public static void afficher(Stage stage, Parent root, String titre) {
        Objects.requireNonNull(stage, "Le stage est obligatoire.");
        Objects.requireNonNull(root, "La racine de la vue est obligatoire.");

        Scene scene = stage.getScene();
        if (scene == null) {
            stage.setScene(new Scene(root));
        } else {
            scene.setRoot(root);
        }
        stage.setTitle(titre == null ? "" : titre);
    }
}
