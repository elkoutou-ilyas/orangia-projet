package com.orangia.controller.rh;

import com.orangia.model.Salaire;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.security.SessionManager;
import com.orangia.service.SalaireService;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public class SalaireController {
    private final SessionManager sessionManager;
    private final SalaireService salaireService;

    public SalaireController(SalaireService salaireService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.salaireService = Objects.requireNonNull(salaireService);
    }

    public Salaire genererSalaire(Long idOuvrier, LocalDate dateDebut, LocalDate dateFin) {
        requireRH();
        return salaireService.calculerSalairePeriode(idOuvrier, dateDebut, dateFin);
    }

    public List<Salaire> consulterHistorique(Long idOuvrier) {
        requireRH();
        return salaireService.listerParOuvrier(idOuvrier);
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}