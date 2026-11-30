package com.orangia.validation;

import com.orangia.exception.BusinessException;
import com.orangia.model.Ouvrier;

import java.time.LocalDate;
import java.util.Objects;

public class OuvrierValidator {

    public void validateForCreate(Ouvrier ouvrier) {
        Objects.requireNonNull(ouvrier, "L'ouvrier ne peut pas être nul.");
        validateCommonFields(ouvrier);

        if (ouvrier.getDateEmbauche() != null && ouvrier.getDateEmbauche().isAfter(LocalDate.now())) {
            throw new BusinessException("La date d'embauche ne peut pas être dans le futur.");
        }
    }

    public void validateForUpdate(Ouvrier ouvrier) {
        Objects.requireNonNull(ouvrier, "L'ouvrier ne peut pas être nul.");
        if (ouvrier.getIdOuvrier() == null || ouvrier.getIdOuvrier() <= 0) {
            throw new BusinessException("L'identifiant de l'ouvrier est invalide.");
        }
        validateCommonFields(ouvrier);
    }

    public void validateStatut(String statut) {
        if (isBlank(statut)) {
            throw new BusinessException("Le statut de l'ouvrier est obligatoire.");
        }
        String normalized = statut.trim().toUpperCase();
        if (!normalized.equals("ACTIF") && !normalized.equals("INACTIF") && !normalized.equals("SUSPENDU")) {
            throw new BusinessException("Statut d'ouvrier non valide : " + statut);
        }
    }

    private void validateCommonFields(Ouvrier ouvrier) {
        if (isBlank(ouvrier.getCodeOuvrier())) {
            throw new BusinessException("Le code de l'ouvrier est obligatoire.");
        }
        if (isBlank(ouvrier.getNom())) {
            throw new BusinessException("Le nom de l'ouvrier est obligatoire.");
        }
        if (isBlank(ouvrier.getPrenom())) {
            throw new BusinessException("Le prénom de l'ouvrier est obligatoire.");
        }
        if (!isBlank(ouvrier.getTelephone())) {
            String tel = ouvrier.getTelephone().trim();
            if (!tel.matches("^[+]?[0-9\\s-]{8,15}$")) {
                throw new BusinessException("Le numéro de téléphone n'est pas valide.");
            }
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
