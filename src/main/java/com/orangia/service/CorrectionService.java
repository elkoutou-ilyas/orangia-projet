package com.orangia.service;

import com.orangia.dao.interfaces.DemandeCorrectionDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeCorrection;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.util.List;
import java.util.Objects;

public class CorrectionService {

    public static final String STATUT_EN_ATTENTE = "EN_ATTENTE";
    public static final String STATUT_ACCEPTEE = "ACCEPTEE";
    public static final String STATUT_REFUSEE = "REFUSEE";

    private final DemandeCorrectionDAO demandeCorrectionDAO;
    private final PresenceDAO presenceDAO;

    public CorrectionService(DemandeCorrectionDAO demandeCorrectionDAO, PresenceDAO presenceDAO) {
        this.demandeCorrectionDAO = Objects.requireNonNull(demandeCorrectionDAO);
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
    }

    public DemandeCorrection soumettreDemande(DemandeCorrection demande, Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE) {
            throw new AuthorizationException("Seul un Responsable de ferme peut soumettre une demande de correction.");
        }
        Objects.requireNonNull(demande, "La demande de correction ne peut pas être nulle.");
        demande.setDemandePar(acteur.getIdUtilisateur());
        return soumettreDemande(demande);
    }

    public DemandeCorrection soumettreDemande(DemandeCorrection demande) {
        Objects.requireNonNull(demande, "La demande de correction ne peut pas être nulle.");
        if (demande.getIdPresence() == null) {
            throw new BusinessException("La présence concernée est obligatoire.");
        }
        presenceDAO.findById(demande.getIdPresence())
                .orElseThrow(() -> new BusinessException("Présence introuvable : " + demande.getIdPresence()));

        if (demande.getMotif() == null || demande.getMotif().trim().isEmpty()) {
            throw new BusinessException("Le motif de la demande de correction est obligatoire.");
        }

        if (demande.getStatut() == null || demande.getStatut().isBlank()) {
            demande.setStatut(STATUT_EN_ATTENTE);
        }
        return demandeCorrectionDAO.save(demande);
    }

    public void approuverDemande(Long idDemande, Utilisateur acteur, String commentaireRh) {
        exigerRh(acteur);
        DemandeCorrection demande = getDemandeOrThrow(idDemande);
        if (!STATUT_EN_ATTENTE.equalsIgnoreCase(demande.getStatut())) {
            throw new BusinessException("Cette demande a déjà été traitée.");
        }

        presenceDAO.findById(demande.getIdPresence())
                .orElseThrow(() -> new BusinessException("Présence introuvable : " + demande.getIdPresence()));

        demande.setTraiteePar(acteur.getIdUtilisateur());
        if (commentaireRh != null) {
            demande.setCommentaireRh(commentaireRh);
        }
        demande.setStatut(STATUT_ACCEPTEE);
        demandeCorrectionDAO.update(demande);
    }

    public void rejeterDemande(Long idDemande, Utilisateur acteur, String commentaireRh) {
        exigerRh(acteur);
        DemandeCorrection demande = getDemandeOrThrow(idDemande);
        if (!STATUT_EN_ATTENTE.equalsIgnoreCase(demande.getStatut())) {
            throw new BusinessException("Cette demande a déjà été traitée.");
        }

        demande.setTraiteePar(acteur.getIdUtilisateur());
        demande.setCommentaireRh(commentaireRh);
        demande.setStatut(STATUT_REFUSEE);
        demandeCorrectionDAO.update(demande);
    }

    public List<DemandeCorrection> listerToutes(Utilisateur acteur) {
        exigerRh(acteur);
        return demandeCorrectionDAO.findAll();
    }

    private void exigerRh(Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RH) {
            throw new AuthorizationException("Seul RH peut traiter les demandes de correction.");
        }
    }

    private DemandeCorrection getDemandeOrThrow(Long idDemande) {
        if (idDemande == null) {
            throw new BusinessException("L'identifiant de la demande est obligatoire.");
        }
        return demandeCorrectionDAO.findById(idDemande)
                .orElseThrow(() -> new BusinessException("Demande de correction introuvable : " + idDemande));
    }
}