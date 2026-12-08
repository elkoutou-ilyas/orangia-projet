package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

abstract class BaseRH {
    protected Utilisateur acteur;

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
