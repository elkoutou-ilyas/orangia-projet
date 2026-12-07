package com.orangia.service;

import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.FichePresence;
import com.orangia.model.Presence;
import com.orangia.validation.PresenceValidator;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class PresenceService {

    private final PresenceDAO presenceDAO;
    private final FichePresenceDAO fichePresenceDAO;
    private final PresenceValidator validator;

    public PresenceService(
            PresenceDAO presenceDAO,
            FichePresenceDAO fichePresenceDAO,
            PresenceValidator validator
    ) {
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
        this.fichePresenceDAO = Objects.requireNonNull(fichePresenceDAO);
        this.validator = validator != null ? validator : new PresenceValidator();
    }

    public Presence enregistrerPresence(Presence presence) {
        validator.validatePresence(presence);

        FichePresence fiche = fichePresenceDAO.findById(presence.getIdFiche())
                .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + presence.getIdFiche()));

        verifierFicheModifiable(fiche);

        Optional<Presence> existante = presenceDAO.findByOuvrierAndDate(
                presence.getIdOuvrier(),
                presence.getDatePresence()
        );
        if (existante.isPresent()) {
            presence.setIdPresence(existante.get().getIdPresence());
            presenceDAO.update(presence);
            return presence;
        }

        return presenceDAO.save(presence);
    }

    public void modifierPresence(Presence presence) {
        validator.validatePresence(presence);
        if (presence.getIdPresence() == null) {
            throw new BusinessException("L'identifiant de présence est obligatoire pour la modification.");
        }
        Presence existante = presenceDAO.findById(presence.getIdPresence())
                .orElseThrow(() -> new BusinessException("Présence introuvable : " + presence.getIdPresence()));
        Long idFiche = presence.getIdFiche() != null ? presence.getIdFiche() : existante.getIdFiche();
        if (idFiche != null) {
            FichePresence fiche = fichePresenceDAO.findById(idFiche)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
            verifierFicheModifiable(fiche);
        }
        presenceDAO.update(presence);
    }

    private void verifierFicheModifiable(FichePresence fiche) {
        String statutFiche = fiche.getStatut() != null ? fiche.getStatut().trim().toUpperCase() : "";
        if ("TRANSMISE".equals(statutFiche) || "EN_TRAITEMENT".equals(statutFiche) || "VALIDEE".equals(statutFiche)) {
            throw new BusinessException(
                    "Impossible de modifier une fiche déjà transmise ou validée. Passez par une demande de correction.");
        }
    }

    public List<Presence> listerParFiche(Long idFiche) {
        return presenceDAO.findByFicheId(idFiche);
    }

    public List<Presence> listerParOuvrier(Long idOuvrier) {
        return presenceDAO.findByOuvrierId(idOuvrier);
    }

    public List<Presence> listerParPeriode(LocalDate dateDebut, LocalDate dateFin) {
        validator.validatePeriod(dateDebut, dateFin);
        return presenceDAO.findByPeriod(dateDebut, dateFin);
    }
}
