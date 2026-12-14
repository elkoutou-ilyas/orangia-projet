package com.orangia.controller.rh;

import com.orangia.model.FichePresence;
import com.orangia.model.Presence;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.security.SessionManager;
import com.orangia.service.FichePresenceService;
import com.orangia.service.PresenceService;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public class PresenceController {
    private final SessionManager sessionManager;
    private final FichePresenceService fichePresenceService;
    private final PresenceService presenceService;

    public PresenceController(FichePresenceService fichePresenceService,
                              PresenceService presenceService,
                              SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.fichePresenceService = Objects.requireNonNull(fichePresenceService);
        this.presenceService = Objects.requireNonNull(presenceService);
    }

    public FichePresence creerOuRecupererFiche(Long idFerme, LocalDate date) {
        SessionManager.UserSession session = requireRH();
        return fichePresenceService.creerOuRecupererFiche(idFerme, date, session.idUtilisateur());
    }

    public void transmettreFiche(Long idFiche) {
        SessionManager.UserSession session = requireRH();
        fichePresenceService.transmettreFiche(idFiche, session.idUtilisateur());
    }

    public void validerFiche(Long idFiche) {
        SessionManager.UserSession session = requireRH();
        fichePresenceService.validerFiche(idFiche, session.idUtilisateur());
    }

    public void rejeterFiche(Long idFiche, String observation) {
        requireRH();
        fichePresenceService.rejeterFiche(idFiche, observation);
    }

    public Presence enregistrerPresence(Presence presence) {
        requireRH();
        return presenceService.enregistrerPresence(presence);
    }

    public void modifierPresence(Presence presence) {
        requireRH();
        presenceService.modifierPresence(presence);
    }

    public List<FichePresence> listerFiches() {
        requireRH();
        return fichePresenceService.listerToutes();
    }

    public List<FichePresence> listerFichesParFerme(Long idFerme) {
        requireRH();
        return fichePresenceService.listerParFerme(idFerme);
    }

    public List<Presence> listerParFiche(Long idFiche) {
        requireRH();
        return presenceService.listerParFiche(idFiche);
    }

    public List<Presence> listerParOuvrier(Long idOuvrier) {
        requireRH();
        return presenceService.listerParOuvrier(idOuvrier);
    }

    public List<Presence> listerParPeriode(LocalDate debut, LocalDate fin) {
        requireRH();
        return presenceService.listerParPeriode(debut, fin);
    }

    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }
}
