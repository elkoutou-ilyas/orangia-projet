package com.orangia.validation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Validations génériques réutilisables, indépendantes de JavaFX.
 */
public final class InputValidator {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private static final Pattern TELEPHONE_PATTERN =
            Pattern.compile("^[0-9+\\-\\s().]{6,20}$");

    private static final DateTimeFormatter HEURE_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private InputValidator() {
    }

    public static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static String requireNonBlank(String value, String fieldLabel) {
        if (isBlank(value)) {
            throw new IllegalArgumentException("Le champ « " + fieldLabel + " » est obligatoire.");
        }
        return value.trim();
    }

    public static String requireMaxLength(String value, int maxLength, String fieldLabel) {
        String trimmed = requireNonBlank(value, fieldLabel);
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(
                    "Le champ « " + fieldLabel + " » ne doit pas dépasser " + maxLength + " caractères.");
        }
        return trimmed;
    }

    public static String requireLengthBetween(String value, int min, int max, String fieldLabel) {
        String trimmed = requireNonBlank(value, fieldLabel);
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new IllegalArgumentException(
                    "Le champ « " + fieldLabel + " » doit contenir entre " + min + " et " + max + " caractères.");
        }
        return trimmed;
    }

    public static boolean isValidEmail(String email) {
        if (isBlank(email)) {
            return true;
        }
        String trimmed = email.trim();
        return trimmed.length() <= 150 && EMAIL_PATTERN.matcher(trimmed).matches();
    }

    public static boolean isValidTelephone(String telephone) {
        if (isBlank(telephone)) {
            return true;
        }
        return TELEPHONE_PATTERN.matcher(telephone.trim()).matches();
    }

    public static BigDecimal requireNonNegativeAmount(BigDecimal amount, String fieldLabel) {
        if (amount == null) {
            throw new IllegalArgumentException("Le champ « " + fieldLabel + " » est obligatoire.");
        }
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(
                    "Le champ « " + fieldLabel + " » doit être supérieur ou égal à 0.");
        }
        return amount;
    }

    public static BigDecimal requirePositiveAmount(BigDecimal amount, String fieldLabel) {
        if (amount == null) {
            throw new IllegalArgumentException("Le champ « " + fieldLabel + " » est obligatoire.");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Le champ « " + fieldLabel + " » doit être strictement positif.");
        }
        return amount;
    }

    public static LocalDate requireNotFuture(LocalDate date, String fieldLabel) {
        if (date == null) {
            throw new IllegalArgumentException("Le champ « " + fieldLabel + " » est obligatoire.");
        }
        if (date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Le champ « " + fieldLabel + " » ne peut pas être dans le futur.");
        }
        return date;
    }

    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static int requireNonNegativeInt(int value, String fieldLabel) {
        if (value < 0) {
            throw new IllegalArgumentException(
                    "Le champ « " + fieldLabel + " » doit être supérieur ou égal à 0.");
        }
        return value;
    }

    public static LocalTime parseTime(String timeStr, String fieldLabel) {
        String trimmed = requireNonBlank(timeStr, fieldLabel);
        try {
            return LocalTime.parse(trimmed, HEURE_FORMAT);
        } catch (DateTimeParseException e) {
            try {
                return LocalTime.parse(trimmed);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException(
                        "Format d'heure invalide pour « " + fieldLabel + " » (attendu HH:mm).");
            }
        }
    }
}
