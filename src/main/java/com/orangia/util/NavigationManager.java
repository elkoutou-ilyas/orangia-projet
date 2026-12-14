package com.orangia.util;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.util.Callback;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

/**
 * Utilitaire centralisé de chargement des vues FXML et de leurs contrôleurs.
 */
public final class NavigationManager {

    private NavigationManager() {
    }

    public record LoadedView<T>(Parent root, T controller) {
    }

    public static <T> LoadedView<T> loadWithController(
            String cheminFxml,
            Callback<Class<?>, Object> controllerFactory) throws IOException {
        Objects.requireNonNull(cheminFxml, "Chemin FXML obligatoire.");
        URL url = NavigationManager.class.getResource(cheminFxml);
        if (url == null) {
            throw new IOException("Vue FXML introuvable : " + cheminFxml);
        }
        FXMLLoader loader = new FXMLLoader(url);
        if (controllerFactory != null) {
            loader.setControllerFactory(controllerFactory);
        }
        Parent root = loader.load();
        T controller = loader.getController();
        return new LoadedView<>(root, controller);
    }
}
