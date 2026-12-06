package com.orangia.validation;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Validations de formulaires transverses (Membre 6).
 */
public final class FormValidator {

    private FormValidator() {
    }

    public static String requireNonEmpty(String value, String fieldLabel) {
        return InputValidator.requireNonBlank(value, fieldLabel);
    }

    public static BigDecimal requirePositiveAmount(BigDecimal amount, String fieldLabel) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le champ « " + fieldLabel + " » doit être strictement positif.");
        }
        return amount;
    }

    public static BigDecimal requireNonNegativeAmount(BigDecimal amount, String fieldLabel) {
        return InputValidator.requireNonNegativeAmount(amount, fieldLabel);
    }

    public static void validateDateRange(LocalDate debut, LocalDate fin, String labelDebut, String labelFin) {
        if (debut == null || fin == null) {
            throw new IllegalArgumentException("Les dates « " + labelDebut + " » et « " + labelFin + " » sont obligatoires.");
        }
        if (fin.isBefore(debut)) {
            throw new IllegalArgumentException("La date « " + labelFin + " » ne peut pas être antérieure à « " + labelDebut + " ».");
        }
    }

    public static void validateEmailIfPresent(String email) {
        if (!InputValidator.isValidEmail(email)) {
            throw new IllegalArgumentException("Format d'adresse e-mail invalide.");
        }
    }

    public static void validateTelephoneIfPresent(String telephone) {
        if (!InputValidator.isValidTelephone(telephone)) {
            throw new IllegalArgumentException("Format de numéro de téléphone invalide.");
        }
    }
}