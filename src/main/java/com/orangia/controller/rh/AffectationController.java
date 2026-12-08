package com.orangia.controller.rh;

import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Role;
import com.orangia.exception.AuthorizationException;
import com.orangia.security.SessionManager;
import com.orangia.service.AffectationService;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public class AffectationController {
    private final SessionManager sessionManager;
    private final AffectationService affectationService;

    public AffectationController(AffectationService affectationService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.affectationService = Objects.requireNonNull(affectationService);
    }

    public AffectationOuvrier affecter(AffectationOuvrier affectation) {
        requireRH();
        return affectationService.affecterOuvrier(affectation, Role.RH);
    }

    public AffectationOuvrier transferer(Long idOuvrier, Long idNouvelleFerme,
                                         LocalDate dateTransfert, String motif) {
        SessionManager.UserSession session = requireRH();
        return affectationService.transfererOuvrier(idOuvrier, idNouvelleFerme, dateTransfert,
                motif, session.idUtilisateur(), Role.RH);
    }

    public List<AffectationOuvrier> consulterHistorique(Long idOuvrier) {
        requireRH();
        return affectationService.consulterHistoriqueOuvrier(idOuvrier, Role.RH);
    }

    public List<AffectationOuvrier> listerParFerme(Long idFerme) {
        requireRH();
        return affectationService.consulterAffectationsParFerme(idFerme, Role.RH, null);
    }

    /** Vérifie qu'une session RH est active. */
    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}