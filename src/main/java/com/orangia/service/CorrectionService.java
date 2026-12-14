package com.orangia.service;

import com.orangia.dao.interfaces.DemandeCorrectionDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeCorrection;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.model.Presence;

import java.util.List;
import java.util.Objects;

public class CorrectionService {

    public static final String STATUT_EN_ATTENTE = "EN_ATTENTE";
    public static final String STATUT_ACCEPTEE = "ACCEPTEE";
    public static final String STATUT_REFUSEE = "REFUSEE";

    private final DemandeCorrectionDAO demandeCorrectionDAO;
    private final PresenceDAO presenceDAO;
    private final FichePresenceDAO fichePresenceDAO;
    private final TransactionManager transactionManager;
    private final JournalActionService journalActionService;

    public CorrectionService(DemandeCorrectionDAO demandeCorrectionDAO, PresenceDAO presenceDAO) {
        this(demandeCorrectionDAO, presenceDAO, null);
    }

    public CorrectionService(DemandeCorrectionDAO demandeCorrectionDAO, PresenceDAO presenceDAO,
                             FichePresenceDAO fichePresenceDAO) {
        this(demandeCorrectionDAO, presenceDAO, fichePresenceDAO, null, null);
    }

    public CorrectionService(DemandeCorrectionDAO demandeCorrectionDAO, PresenceDAO presenceDAO,
                             FichePresenceDAO fichePresenceDAO, TransactionManager transactionManager,
                             JournalActionService journalActionService) {
        this.demandeCorrectionDAO = Objects.requireNonNull(demandeCorrectionDAO);
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
        this.fichePresenceDAO = fichePresenceDAO;
        this.transactionManager = transactionManager;
        this.journalActionService = journalActionService;
    }

    public DemandeCorrection soumettreDemande(DemandeCorrection demande, Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE) {
            throw new AuthorizationException("Seul un Responsable de ferme peut soumettre une demande de correction.");
        }
        Objects.requireNonNull(demande, "La demande de correction ne peut pas être nulle.");
        demande.setDemandePar(acteur.getIdUtilisateur());
        return soumettreDemandeInterne(demande, acteur);
    }

    public DemandeCorrection soumettreDemande(DemandeCorrection demande) {
        return soumettreDemandeInterne(demande, null);
    }

    private DemandeCorrection soumettreDemandeInterne(DemandeCorrection demande, Utilisateur acteur) {
        Objects.requireNonNull(demande, "La demande de correction ne peut pas être nulle.");
        if (demande.getIdPresence() == null) {
            throw new BusinessException("La présence concernée est obligatoire.");
        }
        var presence = presenceDAO.findById(demande.getIdPresence())
                .orElseThrow(() -> new BusinessException("Présence introuvable : " + demande.getIdPresence()));
        if (fichePresenceDAO != null && acteur == null) {
            throw new AuthorizationException("L'acteur est obligatoire pour vérifier la ferme de la présence.");
        }
        Long idFerme = null;
        if (fichePresenceDAO != null) {
            var fiche = fichePresenceDAO.findById(presence.getIdFiche())
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable."));
            if (!Objects.equals(fiche.getIdFerme(), acteur.getIdFerme()))
                throw new AuthorizationException("La présence ne relève pas de la ferme assignée au Responsable.");
            idFerme = fiche.getIdFerme();
        }

        if (demande.getMotif() == null || demande.getMotif().trim().isEmpty()) {
            throw new BusinessException("Le motif de la demande de correction est obligatoire.");
        }
        if (demande.getDescription() == null || demande.getDescription().trim().isEmpty())
            throw new BusinessException("La correction demandée doit être décrite.");
        if (demande.getStatutPresenceDemande() == null || demande.getStatutPresenceDemande().isBlank())
            throw new BusinessException("Le statut de présence demandé est obligatoire.");
        if (!java.util.Set.of("PRESENT", "ABSENT", "RETARD", "PARTIEL", "CONGE")
                .contains(demande.getStatutPresenceDemande().trim().toUpperCase(java.util.Locale.ROOT)))
            throw new BusinessException("Le statut de présence demandé n'est pas valide.");
        if (demande.getHeureArriveeDemandee() != null && demande.getHeureDepartDemandee() != null
                && demande.getHeureDepartDemandee().isBefore(demande.getHeureArriveeDemandee()))
            throw new BusinessException("L'heure de départ demandée précède l'heure d'arrivée.");
        demande.setStatutPresenceDemande(demande.getStatutPresenceDemande().trim().toUpperCase(java.util.Locale.ROOT));
        demande.setStatutPresenceInitial(presence.getStatutPresence());
        demande.setHeureArriveeInitiale(presence.getHeureArrivee());
        demande.setHeureDepartInitiale(presence.getHeureDepart());

        // The requester cannot choose a terminal status or bypass the pending-request rule.
        demande.setStatut(STATUT_EN_ATTENTE);
        if (acteur != null && transactionManager != null && journalActionService != null) {
            Long fermeAuditee = idFerme;
            return transactionManager.executeInTransaction(connection -> {
                if (demandeCorrectionDAO.hasPendingForPresence(demande.getIdPresence(), connection))
                    throw new BusinessException("Une demande de correction est déjà en attente pour cette présence.");
                DemandeCorrection saved = demandeCorrectionDAO.save(demande, connection);
                journalActionService.logAction(acteur.getIdUtilisateur(), fermeAuditee,
                        "DEMANDE_CORRECTION_PRESENCE_CREEE", "RESPONSABLE", "DEMANDE_CORRECTION",
                        saved.getIdDemandeCorrection(), "Une demande de correction de présence a été soumise.",
                        null, java.util.Map.of("presenceId", saved.getIdPresence(),
                                "statutInitial", Objects.toString(saved.getStatutPresenceInitial(), ""),
                                "statutDemande", saved.getStatutPresenceDemande()),
                        JournalActionService.RESULTAT_SUCCES, saved.getMotif(), connection);
                return saved;
            });
        }
        if (demandeCorrectionDAO.hasPendingForPresence(demande.getIdPresence()))
            throw new BusinessException("Une demande de correction est déjà en attente pour cette présence.");
        return demandeCorrectionDAO.save(demande);
    }

    public void approuverDemande(Long idDemande, Utilisateur acteur, String commentaireRh) {
        exigerRh(acteur);
        exigerWorkflowTransactionnel();
        transactionManager.executeInTransactionVoid(connection -> {
            DemandeCorrection demande = demandeCorrectionDAO.findByIdForUpdate(idDemande, connection)
                    .orElseThrow(() -> new BusinessException("Demande de correction introuvable : " + idDemande));
            if (!STATUT_EN_ATTENTE.equalsIgnoreCase(demande.getStatut()))
                throw new BusinessException("Cette demande a déjà été traitée.");
            Presence presence = presenceDAO.findByIdForUpdate(demande.getIdPresence(), connection)
                    .orElseThrow(() -> new BusinessException("Présence introuvable : " + demande.getIdPresence()));
            if (!Objects.equals(demande.getStatutPresenceInitial(), presence.getStatutPresence())
                    || !Objects.equals(demande.getHeureArriveeInitiale(), presence.getHeureArrivee())
                    || !Objects.equals(demande.getHeureDepartInitiale(), presence.getHeureDepart()))
                throw new BusinessException("La présence a changé depuis la demande; cette correction doit être réexaminée.");
            String ancienStatut = presence.getStatutPresence();
            java.time.LocalTime ancienneArrivee = presence.getHeureArrivee();
            java.time.LocalTime ancienDepart = presence.getHeureDepart();
            Presence presenceModifiee = copier(presence);
            DemandeCorrection demandeModifiee = copier(demande);
            presenceModifiee.setStatutPresence(demande.getStatutPresenceDemande());
            if (demande.getHeureArriveeDemandee() != null) presenceModifiee.setHeureArrivee(demande.getHeureArriveeDemandee());
            if (demande.getHeureDepartDemandee() != null) presenceModifiee.setHeureDepart(demande.getHeureDepartDemandee());
            new com.orangia.validation.PresenceValidator().validatePresence(presenceModifiee);
            demandeModifiee.setTraiteePar(acteur.getIdUtilisateur());
            demandeModifiee.setCommentaireRh(commentaireRh);
            demandeModifiee.setStatut(STATUT_ACCEPTEE);
            presenceDAO.update(presenceModifiee, connection);
            demandeCorrectionDAO.update(demandeModifiee, connection);
            journalActionService.logAction(acteur.getIdUtilisateur(), presenceModifiee.getIdFiche() == null ? null
                            : fichePresenceDAO.findById(presenceModifiee.getIdFiche()).map(f -> f.getIdFerme()).orElse(null),
                    "CORRECTION_PRESENCE_APPLIQUEE", "RH", "PRESENCE", presenceModifiee.getIdPresence(),
                    "Une correction de présence demandée par le Responsable a été approuvée.",
                    java.util.Map.of("statut", ancienStatut == null ? "" : ancienStatut,
                            "heureArrivee", ancienneArrivee == null ? "" : ancienneArrivee.toString(),
                            "heureDepart", ancienDepart == null ? "" : ancienDepart.toString()),
                    java.util.Map.of("statut", presenceModifiee.getStatutPresence(),
                            "heureArrivee", presenceModifiee.getHeureArrivee() == null ? "" : presenceModifiee.getHeureArrivee().toString(),
                            "heureDepart", presenceModifiee.getHeureDepart() == null ? "" : presenceModifiee.getHeureDepart().toString()),
                    JournalActionService.RESULTAT_SUCCES, commentaireRh, connection);
        });
    }

    public void rejeterDemande(Long idDemande, Utilisateur acteur, String commentaireRh) {
        exigerRh(acteur);
        exigerWorkflowTransactionnel();
        transactionManager.executeInTransactionVoid(connection -> {
            DemandeCorrection demande = demandeCorrectionDAO.findByIdForUpdate(idDemande, connection)
                    .orElseThrow(() -> new BusinessException("Demande de correction introuvable : " + idDemande));
            if (!STATUT_EN_ATTENTE.equalsIgnoreCase(demande.getStatut()))
                throw new BusinessException("Cette demande a déjà été traitée.");
            DemandeCorrection demandeModifiee = copier(demande);
            demandeModifiee.setTraiteePar(acteur.getIdUtilisateur());
            demandeModifiee.setCommentaireRh(commentaireRh);
            demandeModifiee.setStatut(STATUT_REFUSEE);
            demandeCorrectionDAO.update(demandeModifiee, connection);
            journalActionService.logAction(acteur.getIdUtilisateur(), null,
                    "CORRECTION_PRESENCE_REFUSEE", "RH", "DEMANDE_CORRECTION", idDemande,
                    "La demande de correction de présence a été refusée.", null, null,
                    JournalActionService.RESULTAT_SUCCES, commentaireRh, connection);
        });
    }

    public List<DemandeCorrection> listerToutes(Utilisateur acteur) {
        exigerRh(acteur);
        return demandeCorrectionDAO.findAll();
    }

    public List<DetailCorrection> listerDetailsRH(Utilisateur acteur) {
        exigerRh(acteur);
        return demandeCorrectionDAO.findAll().stream().map(demande -> {
            var presence = presenceDAO.findById(demande.getIdPresence()).orElse(null);
            Long ferme = presence == null || fichePresenceDAO == null ? null
                    : fichePresenceDAO.findById(presence.getIdFiche()).map(f -> f.getIdFerme()).orElse(null);
            return new DetailCorrection(demande, presence, ferme);
        }).toList();
    }

    public record DetailCorrection(DemandeCorrection demande, com.orangia.model.Presence presence, Long idFerme) { }

    public List<Presence> listerPresencesResponsable(Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE || acteur.getIdFerme() == null)
            throw new AuthorizationException("Accès aux présences refusé.");
        return presenceDAO.findByFermeId(acteur.getIdFerme()).stream().filter(p -> p.getIdFiche() != null)
                .filter(p -> fichePresenceDAO != null && fichePresenceDAO.findById(p.getIdFiche())
                        .map(f -> acteur.getIdFerme().equals(f.getIdFerme())).orElse(false))
                .toList();
    }

    public List<DemandeCorrection> listerMesDemandes(Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE)
            throw new AuthorizationException("Accès aux demandes de correction refusé.");
        return demandeCorrectionDAO.findAll().stream()
                .filter(d -> Objects.equals(d.getDemandePar(), acteur.getIdUtilisateur())).toList();
    }

    private void exigerRh(Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RH) {
            throw new AuthorizationException("Seul RH peut traiter les demandes de correction.");
        }
    }

    private void exigerWorkflowTransactionnel() {
        if (transactionManager == null || journalActionService == null || fichePresenceDAO == null)
            throw new IllegalStateException("Le workflow transactionnel RH n'est pas configuré.");
    }

    private static Presence copier(Presence source) {
        Presence copie = new Presence();
        copie.setIdPresence(source.getIdPresence()); copie.setIdFiche(source.getIdFiche());
        copie.setIdOuvrier(source.getIdOuvrier()); copie.setDatePresence(source.getDatePresence());
        copie.setStatutPresence(source.getStatutPresence()); copie.setHeureArrivee(source.getHeureArrivee());
        copie.setHeureDepart(source.getHeureDepart()); copie.setHeureDebutAppliquee(source.getHeureDebutAppliquee());
        copie.setHeureFinAppliquee(source.getHeureFinAppliquee());
        copie.setAbsenceJustifiee(source.isAbsenceJustifiee()); copie.setJustificationAcceptee(source.isJustificationAcceptee());
        copie.setObservation(source.getObservation());
        return copie;
    }

    private static DemandeCorrection copier(DemandeCorrection source) {
        DemandeCorrection copie = new DemandeCorrection(source.getIdDemandeCorrection(), source.getIdPresence(),
                source.getDemandePar(), source.getMotif(), source.getDescription(), source.getDocumentId(),
                source.getStatut(), source.getTraiteePar(), source.getCommentaireRh());
        copie.setStatutPresenceDemande(source.getStatutPresenceDemande());
        copie.setHeureArriveeDemandee(source.getHeureArriveeDemandee());
        copie.setHeureDepartDemandee(source.getHeureDepartDemandee());
        copie.setStatutPresenceInitial(source.getStatutPresenceInitial());
        copie.setHeureArriveeInitiale(source.getHeureArriveeInitiale());
        copie.setHeureDepartInitiale(source.getHeureDepartInitiale());
        return copie;
    }

    private DemandeCorrection getDemandeOrThrow(Long idDemande) {
        if (idDemande == null) {
            throw new BusinessException("L'identifiant de la demande est obligatoire.");
        }
        return demandeCorrectionDAO.findById(idDemande)
                .orElseThrow(() -> new BusinessException("Demande de correction introuvable : " + idDemande));
    }
}
