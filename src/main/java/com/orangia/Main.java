package com.orangia;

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
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}