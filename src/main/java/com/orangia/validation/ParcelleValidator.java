package com.orangia.validation;

import com.orangia.model.Parcelle;

import java.math.BigDecimal;
import java.util.Objects;

public final class ParcelleValidator {

    private ParcelleValidator() {
    }

    public static void validateForCreate(Parcelle parcelle) {
        Objects.requireNonNull(parcelle, "La parcelle ne peut pas être nulle.");
        validateCommon(parcelle);
    }

    public static void validateForUpdate(Parcelle parcelle) {
        Objects.requireNonNull(parcelle, "La parcelle ne peut pas être nulle.");
        if (parcelle.getIdParcelle() == null) {
            throw new IllegalArgumentException("L'identifiant de la parcelle est obligatoire pour la mise à jour.");
        }
        validateCommon(parcelle);
    }

    private static void validateCommon(Parcelle parcelle) {
        if (parcelle.getIdFerme() == null) {
            throw new IllegalArgumentException("La ferme associée à la parcelle est obligatoire.");
        }
        if (parcelle.getCodeParcelle() == null || parcelle.getCodeParcelle().isBlank()) {
            throw new IllegalArgumentException("Le code de la parcelle est obligatoire.");
        }
        if (parcelle.getNomParcelle() == null || parcelle.getNomParcelle().isBlank()) {
            throw new IllegalArgumentException("Le nom de la parcelle est obligatoire.");
        }
        if (parcelle.getSuperficie() == null || parcelle.getSuperficie().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La superficie de la parcelle doit être strictement supérieure à 0.");
        }
        if (parcelle.getNombreArbres() != null && parcelle.getNombreArbres() < 0) {
            throw new IllegalArgumentException("Le nombre d'arbres ne peut pas être négatif.");
        }
        if (parcelle.getStatut() == null || (!"ACTIVE".equals(parcelle.getStatut()) && !"INACTIVE".equals(parcelle.getStatut()))) {
            throw new IllegalArgumentException("Le statut de la parcelle doit être ACTIVE ou INACTIVE.");
        }
    }
}