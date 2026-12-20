package com.orangia.validation;

import com.orangia.exception.BusinessException;
import com.orangia.model.Presence;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

public class PresenceValidator {

    private static final BigDecimal MAX_HEURES_JOUR = BigDecimal.valueOf(24);

    public void validatePresence(Presence presence) {
        Objects.requireNonNull(presence, "La présence ne peut pas être nulle.");

        if (presence.getIdFiche() == null || presence.getIdFiche() <= 0) {
            throw new BusinessException("La fiche de présence associée est obligatoire.");
        }
        if (presence.getIdOuvrier() == null || presence.getIdOuvrier() <= 0) {
            throw new BusinessException("L'ouvrier est obligatoire pour enregistrer une présence.");
        }
        if (presence.getDatePresence() == null) {
            throw new BusinessException("La date de présence est obligatoire.");
        }
        if (presence.getDatePresence().isAfter(LocalDate.now())) {
            throw new BusinessException("La date de présence ne peut pas être dans le futur.");
        }
        if (presence.getStatutPresence() == null || presence.getStatutPresence().trim().isEmpty()) {
            throw new BusinessException("Le statut de présence est obligatoire.");
        }
        if (presence.getHeuresTravaillees() != null) {
            if (presence.getHeuresTravaillees().compareTo(BigDecimal.ZERO) < 0
                    || presence.getHeuresTravaillees().compareTo(MAX_HEURES_JOUR) > 0) {
                throw new BusinessException("Les heures travaillées doivent être comprises entre 0 et 24 heures.");
            }
        }

        validateTimeRange(presence.getHeureArrivee(), presence.getHeureDepart(), "arrivée / départ");
        validateTimeRange(presence.getHeureDebutAppliquee(), presence.getHeureFinAppliquee(), "début / fin appliquée");
    }

    public void validatePeriod(LocalDate dateDebut, LocalDate dateFin) {
        if (dateDebut == null || dateFin == null) {
            throw new BusinessException("Les dates de début et de fin sont obligatoires.");
        }
        if (dateFin.isBefore(dateDebut)) {
            throw new BusinessException("La date de fin doit être postérieure ou égale à la date de début.");
        }
    }

    private void validateTimeRange(LocalTime start, LocalTime end, String label) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new BusinessException("L'heure de fin est antérieure à l'heure de début (" + label + ").");
        }
    }
}