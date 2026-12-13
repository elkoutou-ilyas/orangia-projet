package com.orangia.service;

import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.FichePresence;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.exception.AuthorizationException;
import com.orangia.database.TransactionManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class FichePresenceService {

    private final FichePresenceDAO fichePresenceDAO;
    private final TransactionManager transactionManager;
    private final JournalActionService journalActionService;

    public FichePresenceService(FichePresenceDAO fichePresenceDAO) {
        this(fichePresenceDAO, null, null);
    }

    public FichePresenceService(FichePresenceDAO fichePresenceDAO, TransactionManager transactionManager,
                                JournalActionService journalActionService) {
        this.fichePresenceDAO = Objects.requireNonNull(fichePresenceDAO);
        this.transactionManager = transactionManager;
        this.journalActionService = journalActionService;
    }

    public FichePresence creerOuRecupererFiche(Long idFerme, LocalDate dateFiche, Long creePar) {
        if (idFerme == null || dateFiche == null) {
            throw new BusinessException("La ferme et la date de la fiche sont obligatoires.");
        }
        Optional<FichePresence> existante = fichePresenceDAO.findFicheActiveByFermeAndDate(idFerme, dateFiche);
        if (existante.isPresent()) {
            return existante.get();
        }

        FichePresence fiche = new FichePresence();
        fiche.setIdFerme(idFerme);
        fiche.setDateFiche(dateFiche);
        fiche.setStatut("BROUILLON");
        fiche.setTransmisPar(creePar);
        return fichePresenceDAO.save(fiche);
    }

    public FichePresence creerOuRecupererFiche(Long idFerme, LocalDate dateFiche, Utilisateur acteur) {
        exigerFermeResponsable(acteur, idFerme);
        return creerOuRecupererFiche(idFerme, dateFiche, acteur.getIdUtilisateur());
    }

    public void transmettreFiche(Long idFiche, Long transmisPar) {
        FichePresence fiche = getFicheOrThrow(idFiche);
        if (!"BROUILLON".equalsIgnoreCase(fiche.getStatut())) {
            throw new BusinessException("Seule une fiche en brouillon peut être transmise.");
        }
        fiche.setTransmisPar(transmisPar);
        fiche.setStatut("TRANSMISE");
        fichePresenceDAO.update(fiche);
    }

    public void transmettreFiche(Long idFiche, Utilisateur acteur) {
        exigerWorkflowTransactionnel();
        transactionManager.executeInTransactionVoid(connection -> {
            FichePresence fiche = fichePresenceDAO.findByIdForUpdate(idFiche, connection)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
            exigerFermeResponsable(acteur, fiche.getIdFerme());
            if (!"BROUILLON".equalsIgnoreCase(fiche.getStatut()))
                throw new BusinessException("Seule une fiche en brouillon peut être transmise.");
            fiche.setTransmisPar(acteur.getIdUtilisateur());
            fiche.setStatut("TRANSMISE");
            fichePresenceDAO.update(fiche, connection);
            journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                    "FICHE_PRESENCE_TRANSMISE", "RESPONSABLE", "FICHE_PRESENCE", idFiche,
                    "La fiche de présence a été transmise au service RH.",
                    java.util.Map.of("statut", "BROUILLON"), java.util.Map.of("statut", "TRANSMISE"),
                    JournalActionService.RESULTAT_SUCCES, null, connection);
        });
    }

    public void validerFiche(Long idFiche, Long validePar) {
        FichePresence fiche = getFicheOrThrow(idFiche);
        if ("VALIDEE".equalsIgnoreCase(fiche.getStatut())) {
            throw new BusinessException("Cette fiche de présence est déjà validée.");
        }
        fiche.setValidePar(validePar);
        fiche.setStatut("VALIDEE");
        fichePresenceDAO.update(fiche);
    }

    public void validerFiche(Long idFiche, Utilisateur acteur) {
        exigerRole(acteur, Role.RH);
        exigerWorkflowTransactionnel();
        transactionManager.executeInTransactionVoid(connection -> {
            FichePresence fiche = fichePresenceDAO.findByIdForUpdate(idFiche, connection)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
            if (!"TRANSMISE".equalsIgnoreCase(fiche.getStatut()))
                throw new BusinessException("Seule une fiche transmise peut être validée.");
            fiche.setValidePar(acteur.getIdUtilisateur()); fiche.setStatut("VALIDEE");
            fichePresenceDAO.update(fiche, connection);
            journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                    "FICHE_PRESENCE_VALIDEE", "RH", "FICHE_PRESENCE", idFiche,
                    "La fiche de présence a été validée par RH.", java.util.Map.of("statut", "TRANSMISE"),
                    java.util.Map.of("statut", "VALIDEE"), JournalActionService.RESULTAT_SUCCES, null, connection);
        });
    }

    public void rejeterFiche(Long idFiche, String observation) {
        FichePresence fiche = getFicheOrThrow(idFiche);
        fiche.setObservation(observation);
        fiche.setStatut("RETOURNEE");
        fichePresenceDAO.update(fiche);
    }

    public void rejeterFiche(Long idFiche, String observation, Utilisateur acteur) {
        exigerRole(acteur, Role.RH);
        if (observation == null || observation.isBlank())
            throw new BusinessException("Le commentaire RH est obligatoire pour retourner une fiche.");
        exigerWorkflowTransactionnel();
        transactionManager.executeInTransactionVoid(connection -> {
            FichePresence fiche = fichePresenceDAO.findByIdForUpdate(idFiche, connection)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
            if (!"TRANSMISE".equalsIgnoreCase(fiche.getStatut()))
                throw new BusinessException("Seule une fiche transmise peut être retournée.");
            fiche.setObservation(observation.trim()); fiche.setStatut("RETOURNEE");
            fichePresenceDAO.update(fiche, connection);
            journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                    "FICHE_PRESENCE_RETOURNEE", "RH", "FICHE_PRESENCE", idFiche,
                    "RH a retourné la fiche au Responsable.", java.util.Map.of("statut", "TRANSMISE"),
                    java.util.Map.of("statut", "RETOURNEE"), JournalActionService.RESULTAT_SUCCES,
                    observation.trim(), connection);
        });
    }

    public List<FichePresence> listerParFerme(Long idFerme) {
        return fichePresenceDAO.findByFermeId(idFerme);
    }

    public List<FichePresence> listerParFerme(Long idFerme, Utilisateur acteur) {
        exigerFermeResponsable(acteur, idFerme);
        return listerParFerme(idFerme);
    }

    public List<FichePresence> listerToutes() {
        return fichePresenceDAO.findAll();
    }

    public List<FichePresence> listerToutes(Utilisateur acteur) {
        exigerRole(acteur, Role.RH, Role.ADMINISTRATEUR);
        return listerToutes();
    }

    private static void exigerFermeResponsable(Utilisateur acteur, Long idFerme) {
        exigerRole(acteur, Role.RESPONSABLE);
        if (idFerme == null || !idFerme.equals(acteur.getIdFerme()))
            throw new AuthorizationException("Accès refusé : cette ferme n'est pas assignée au Responsable.");
    }

    private static void exigerRole(Utilisateur acteur, Role... roles) {
        if (acteur == null || java.util.Arrays.stream(roles).noneMatch(role -> role == acteur.getRole()))
            throw new AuthorizationException("Accès refusé pour la gestion des fiches de présence.");
    }

    private void exigerWorkflowTransactionnel() {
        if (transactionManager == null || journalActionService == null)
            throw new IllegalStateException("Le workflow transactionnel des fiches n'est pas configuré.");
    }

    private FichePresence getFicheOrThrow(Long idFiche) {
        if (idFiche == null) {
            throw new BusinessException("L'identifiant de la fiche est obligatoire.");
        }
        return fichePresenceDAO.findById(idFiche)
                .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
    }
}
