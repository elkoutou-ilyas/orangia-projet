package com.orangia.validation;

import com.orangia.exception.BusinessException;
import com.orangia.model.Salaire;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public class SalaireValidator {

    public void validateCalculationInput(Long idOuvrier, LocalDate dateDebut, LocalDate dateFin) {
        if (idOuvrier == null || idOuvrier <= 0) {
            throw new BusinessException("L'identifiant de l'ouvrier est invalide.");
        }
        if (dateDebut == null || dateFin == null) {
            throw new BusinessException("La période de calcul du salaire (date début et date fin) est obligatoire.");
        }
        if (dateFin.isBefore(dateDebut)) {
            throw new BusinessException("La date de fin de période ne peut pas précéder la date de début.");
        }
    }

    public void validateSalaire(Salaire salaire) {
        Objects.requireNonNull(salaire, "L'objet salaire ne peut pas être nul.");
        if (salaire.getIdOuvrier() == null || salaire.getIdOuvrier() <= 0) {
            throw new BusinessException("L'ouvrier du salaire est obligatoire.");
        }
        if (salaire.getMontantBase() != null && salaire.getMontantBase().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Le montant de base ne peut pas être négatif.");
        }
        if (salaire.getMontantPrime() != null && salaire.getMontantPrime().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Le montant de prime ne peut pas être négatif.");
        }
        if (salaire.getMontantTotal() != null && salaire.getMontantTotal().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Le montant total du salaire ne peut pas être négatif.");
        }
    }
}