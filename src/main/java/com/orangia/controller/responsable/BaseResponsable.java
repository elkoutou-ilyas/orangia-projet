package com.orangia.controller.responsable;
import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
abstract class BaseResponsable {
    protected Utilisateur acteur;
    protected void executer(Runnable action) {
        try { action.run(); }
        catch (RuntimeException e) { new Alert(Alert.AlertType.ERROR, e.getMessage()).showAndWait(); }
    }
    protected static Long id(TextField f) { return Long.valueOf(f.getText().trim()); }
}
