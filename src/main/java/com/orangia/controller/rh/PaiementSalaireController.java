package com.orangia.controller.rh;

import com.orangia.model.PaiementSalaire;
import com.orangia.model.Role;
import com.orangia.exception.AuthorizationException;
import com.orangia.security.SessionManager;
import com.orangia.service.PaiementService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public class PaiementSalaireController {
    private final SessionManager sessionManager;
    private final PaiementService paiementService;

    public PaiementSalaireController(PaiementService paiementService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.paiementService = Objects.requireNonNull(paiementService);
    }

    public PaiementSalaire enregistrerPaiement(PaiementSalaire paiement) {
        SessionManager.UserSession session = requireRH();
        paiement.setEnregistrePar(session.idUtilisateur());
        return paiementService.enregistrerPaiementSalaire(paiement, Role.RH);
    }

    public BigDecimal calculerResteAPayer(Long idSalaire) {
        requireRH();
        return paiementService.calculerResteAPayer(idSalaire, Role.RH);
    }

    public List<PaiementSalaire> consulterHistoriquePaiements(Long idSalaire) {
        requireRH();
        return paiementService.consulterPaiementsParSalaire(idSalaire, Role.RH);
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}