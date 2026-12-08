package com.orangia;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;

public class Main extends Application {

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
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}