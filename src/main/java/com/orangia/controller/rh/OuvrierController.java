package com.orangia.controller.rh;

import com.orangia.model.Ouvrier;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.security.SessionManager;
import com.orangia.service.OuvrierService;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class OuvrierController {
    private final SessionManager sessionManager;
    private final OuvrierService ouvrierService;

    public OuvrierController(OuvrierService ouvrierService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.ouvrierService = Objects.requireNonNull(ouvrierService);
    }

    public Ouvrier ajouterOuvrier(Ouvrier ouvrier) {
        requireRH();
        return ouvrierService.creerOuvrier(ouvrier);
    }

    public void modifierOuvrier(Ouvrier ouvrier) {
        requireRH();
        ouvrierService.modifierOuvrier(ouvrier);
    }

    public void desactiverOuvrier(Long idOuvrier) {
        requireRH();
        ouvrierService.changerStatut(idOuvrier, "INACTIF");
    }

    public void reactiverOuvrier(Long idOuvrier) {
        requireRH();
        ouvrierService.changerStatut(idOuvrier, "ACTIF");
    }

    public Optional<Ouvrier> consulterOuvrier(Long idOuvrier) {
        requireRH();
        return ouvrierService.trouverParId(idOuvrier);
    }

    public List<Ouvrier> listerTous() {
        requireRH();
        return ouvrierService.listerTous();
    }

    public List<Ouvrier> listerParFerme(Long idFerme) {
        requireRH();
        return ouvrierService.listerParFerme(idFerme);
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}