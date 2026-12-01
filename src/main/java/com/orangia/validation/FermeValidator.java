package com.orangia.validation;

import com.orangia.model.Ferme;

import java.math.BigDecimal;
import java.util.Objects;

public final class FermeValidator {

    private FermeValidator() {
    }

    public static void validateForCreate(Ferme ferme) {
        Objects.requireNonNull(ferme, "La ferme ne peut pas être nulle.");
        validateCommon(ferme);
    }

    public static void validateForUpdate(Ferme ferme) {
        Objects.requireNonNull(ferme, "La ferme ne peut pas être nulle.");
        if (ferme.getIdFerme() == null) {
            throw new IllegalArgumentException("L'identifiant de la ferme est obligatoire pour la mise à jour.");
        }
        validateCommon(ferme);
    }

    private static void validateCommon(Ferme ferme) {
        if (ferme.getCodeFerme() == null || ferme.getCodeFerme().isBlank()) {
            throw new IllegalArgumentException("Le code de la ferme est obligatoire.");
        }
        if (ferme.getNomFerme() == null || ferme.getNomFerme().isBlank()) {
            throw new IllegalArgumentException("Le nom de la ferme est obligatoire.");
        }
        if (ferme.getLocalisation() == null || ferme.getLocalisation().isBlank()) {
            throw new IllegalArgumentException("La localisation de la ferme est obligatoire.");
        }
        if (ferme.getSuperficie() == null || ferme.getSuperficie().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La superficie de la ferme doit être strictement supérieure à 0.");
        }
        if (ferme.getStatut() == null || (!"ACTIVE".equals(ferme.getStatut()) && !"INACTIVE".equals(ferme.getStatut()))) {
            throw new IllegalArgumentException("Le statut de la ferme doit être ACTIVE ou INACTIVE.");
        }
    }
}