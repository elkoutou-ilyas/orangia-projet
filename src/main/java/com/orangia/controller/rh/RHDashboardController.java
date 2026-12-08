package com.orangia.controller.rh;

import com.orangia.model.*;
import com.orangia.service.*;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public class RHDashboardController extends BaseRH {
    @FXML private ListView<String> liste;
    private DashboardService service;

    public void init(DashboardService s, Utilisateur u) { service = s; acteur = u; actualiser(); }

    @FXML private void actualiser() {
        executer(() -> liste.getItems().setAll(service.obtenirDashboardRH(acteur).entrySet().stream()
                .map(e -> e.getKey().replace('_', ' ') + " : " + e.getValue()).toList()));
    }
}
