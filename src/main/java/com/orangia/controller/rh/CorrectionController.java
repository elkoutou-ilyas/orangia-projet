package com.orangia.controller.rh;

import com.orangia.model.DemandeCorrection;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager;
import com.orangia.service.CorrectionService;

import java.util.List;
import java.util.Objects;

public class CorrectionController {
    private final SessionManager sessionManager;
    private final CorrectionService correctionService;

    public CorrectionController(CorrectionService correctionService, SessionManager sessionManager) {
        this.sessionManager = Objects.requireNonNull(sessionManager);
        this.correctionService = Objects.requireNonNull(correctionService);
    }

    public List<DemandeCorrection> listerDemandes() {
        return correctionService.listerToutes(currentUtilisateurRH());
    }

    public void approuver(Long idDemande, String commentaireRH) {
        correctionService.approuverDemande(idDemande, currentUtilisateurRH(), commentaireRH);
    }

    public void rejeter(Long idDemande, String commentaireRH) {
        correctionService.rejeterDemande(idDemande, currentUtilisateurRH(), commentaireRH);
    }

    /** Vérifie qu'une session RH est active. */
    private SessionManager.UserSession requireRH() {
        SessionManager.UserSession session = sessionManager.requireSession();
        if (session.role() != Role.RH) {
            throw new AuthorizationException("Accès réservé à l'Agent RH.");
        }
        return session;
    }

    /** Construit l'utilisateur courant pour les services qui en ont besoin. */
    private Utilisateur currentUtilisateurRH() {
        SessionManager.UserSession session = requireRH();
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(session.idUtilisateur());
        utilisateur.setRole(session.role());
        utilisateur.setIdFerme(session.idFerme());
        utilisateur.setIdentifiant(session.identifiant());
        utilisateur.setNom(session.nom());
        utilisateur.setPrenom(session.prenom());
        utilisateur.setStatut(session.statut());
        return utilisateur;
    }
}