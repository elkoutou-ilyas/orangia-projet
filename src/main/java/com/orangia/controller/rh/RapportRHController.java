package com.orangia.controller.rh;

import com.orangia.model.PaiementSalaire;
import com.orangia.model.Role;
import com.orangia.model.Salaire;
import com.orangia.exception.AuthorizationException;
import com.orangia.security.SessionManager;
import com.orangia.service.RapportRHService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class RapportRHController {
    private final SessionManager sessionManager;
    private final RapportRHService rapportRHService;

    public RapportRHController(RapportRHService rapportRHService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.rapportRHService = Objects.requireNonNull(rapportRHService);
    }

    public List<Salaire> genererRapportSalaires(LocalDate debut, LocalDate fin) {
        requireRH();
        return rapportRHService.genererRapportSalairesPeriode(debut, fin, Role.RH);
    }

    public List<PaiementSalaire> genererRapportPaiements(LocalDate debut, LocalDate fin) {
        requireRH();
        return rapportRHService.genererRapportPaiementsPeriode(debut, fin, Role.RH);
    }

    public Map<Long, BigDecimal> genererCoutsParFerme(LocalDate debut, LocalDate fin) {
        requireRH();
        return rapportRHService.genererCoutsSalariauxAgregesParFerme(debut, fin, Role.RH);
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}