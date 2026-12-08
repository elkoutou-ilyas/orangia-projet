package com.orangia.controller.rh;

import com.orangia.model.TarifOuvrier;
import com.orangia.model.Role;
import com.orangia.exception.AuthorizationException;
import com.orangia.security.SessionManager;
import com.orangia.service.TarifService;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class TarifController {
    private final SessionManager sessionManager;
    private final TarifService tarifService;

    public TarifController(TarifService tarifService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.tarifService = Objects.requireNonNull(tarifService);
    }

    public TarifOuvrier creerTarif(TarifOuvrier tarif) {
        requireRH();
        return tarifService.creerTarif(tarif, Role.RH);
    }

    public Optional<TarifOuvrier> consulterTarifApplicable(Long idOuvrier, LocalDate date) {
        requireRH();
        return tarifService.consulterTarifApplicable(idOuvrier, date, Role.RH);
    }

    public List<TarifOuvrier> consulterHistorique(Long idOuvrier) {
        requireRH();
        return tarifService.consulterHistoriqueTarifs(idOuvrier, Role.RH);
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}