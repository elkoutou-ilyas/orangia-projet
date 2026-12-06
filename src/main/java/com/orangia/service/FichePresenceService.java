package com.orangia.service;

import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.FichePresence;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class FichePresenceService {

    private final FichePresenceDAO fichePresenceDAO;

    public FichePresenceService(FichePresenceDAO fichePresenceDAO) {
        this.fichePresenceDAO = Objects.requireNonNull(fichePresenceDAO);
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

    public void transmettreFiche(Long idFiche, Long transmisPar) {
        FichePresence fiche = getFicheOrThrow(idFiche);
        if (!"BROUILLON".equalsIgnoreCase(fiche.getStatut())) {
            throw new BusinessException("Seule une fiche en brouillon peut être transmise.");
        }
        fiche.setTransmisPar(transmisPar);
        fiche.setStatut("TRANSMISE");
        fichePresenceDAO.update(fiche);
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

    public void rejeterFiche(Long idFiche, String observation) {
        FichePresence fiche = getFicheOrThrow(idFiche);
        fiche.setObservation(observation);
        fiche.setStatut("RETOURNEE");
        fichePresenceDAO.update(fiche);
    }

    public List<FichePresence> listerParFerme(Long idFerme) {
        return fichePresenceDAO.findByFermeId(idFerme);
    }

    public List<FichePresence> listerToutes() {
        return fichePresenceDAO.findAll();
    }

    private FichePresence getFicheOrThrow(Long idFiche) {
        if (idFiche == null) {
            throw new BusinessException("L'identifiant de la fiche est obligatoire.");
        }
        return fichePresenceDAO.findById(idFiche)
                .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
    }
}
