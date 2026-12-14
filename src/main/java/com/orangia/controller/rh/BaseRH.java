package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

abstract class BaseRH implements TaskScopedController {
    protected Utilisateur acteur;
    protected DatabaseTaskRunner taskRunner;

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    protected <T> void executerEnArrierePlan(Callable<T> operation, Consumer<T> succes) {
        if (taskRunner == null) throw new IllegalStateException("Le gestionnaire de tâches de l'écran n'est pas configuré.");
        taskRunner.submit(operation, succes, erreur -> com.orangia.util.AlertUtil.showError(
                "Erreur", erreur == null || erreur.getMessage() == null ? "L'opération a échoué." : erreur.getMessage()));
    }

    protected void executer(Runnable action) {
        try { action.run(); }
        catch (NumberFormatException e) { erreur("Valeur numérique invalide."); }
        catch (RuntimeException e) { erreur(e.getMessage()); }
    }
    private void erreur(String m) { com.orangia.util.AlertUtil.showError("Erreur", m); }

    protected static <T> void col(TableView<T> t, String titre, java.util.function.Function<T, Object> f) {
        TableColumn<T, String> c = new TableColumn<>(titre);
        c.setCellValueFactory(x -> new javafx.beans.property.SimpleStringProperty(
                Objects.toString(f.apply(x.getValue()), "")));
        t.getColumns().add(c);
    }
    protected static <T> T selection(TableView<T> t) {
        T v = t.getSelectionModel().getSelectedItem();
        if (v == null) throw new IllegalStateException("Sélectionnez une ligne.");
        return v;
    }
    protected static String texte(TextField f) { return f.getText().trim(); }
    protected static Long id(TextField f) { return Long.valueOf(texte(f)); }
}
