package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import com.orangia.util.DatabaseTaskRunner;
import com.orangia.util.TaskScopedController;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
abstract class BaseResponsable implements TaskScopedController {
    protected Utilisateur acteur;
    protected DatabaseTaskRunner taskRunner;

    @Override public void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner) { this.taskRunner = taskRunner; }

    protected <T> void executerEnArrierePlan(Callable<T> operation, Consumer<T> succes) {
        if (taskRunner == null) throw new IllegalStateException("Le gestionnaire de tâches de l'écran n'est pas configuré.");
        taskRunner.submit(operation, succes, erreur ->
                new Alert(Alert.AlertType.ERROR, erreur == null || erreur.getMessage() == null
                        ? "L'opération a échoué." : erreur.getMessage()).showAndWait());
    }

    protected void executer(Runnable action) {
        try { action.run(); }
        catch (RuntimeException e) { new Alert(Alert.AlertType.ERROR, e.getMessage()).showAndWait(); }
    }
    protected static Long id(TextField f) { return Long.valueOf(f.getText().trim()); }
}
