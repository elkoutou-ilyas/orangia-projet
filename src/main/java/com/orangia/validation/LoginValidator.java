package com.orangia.validation;

import com.orangia.exception.BusinessException;

import java.util.regex.Pattern;

/**
 * Validations syntaxiques liées à l'authentification et aux identifiants secrets.
 *
 * <p>Politique provisoire centralisée pour le code alphanumérique Administrateur
 * (à faire confirmer par le Chef de projet) : uniquement alphanumérique ASCII
 * ({@code [A-Za-z0-9]}), longueur entre {@value #ADMIN_CODE_MIN_LENGTH} et
 * {@value #ADMIN_CODE_MAX_LENGTH} caractères.</p>
 */
public final class LoginValidator {

    public static final int IDENTIFIANT_MAX_LENGTH = 100;
    public static final int PASSWORD_MIN_LENGTH = 6;
    public static final int PASSWORD_MAX_LENGTH = 128;

    /** Valeurs provisoires centralisées à valider par le Chef de projet. */
    public static final int ADMIN_CODE_MIN_LENGTH = 6;
    public static final int ADMIN_CODE_MAX_LENGTH = 32;

    private static final Pattern ADMIN_CODE_PATTERN =
            Pattern.compile("^[A-Za-z0-9]+$");

    private static final Pattern IDENTIFIANT_PATTERN =
            Pattern.compile("^[A-Za-z0-9._\\-@]+$");

    public static final String MSG_CHAMPS_OBLIGATOIRES =
            "Veuillez remplir tous les champs obligatoires.";

    private LoginValidator() {
    }

    /**
     * Valide les champs d'une connexion classique (Responsable, RH, Comptable).
     */
    public static void validateClassicLogin(String identifiant, char[] password) {
        if (InputValidator.isBlank(identifiant) || password == null || password.length == 0) {
            throw new BusinessException(MSG_CHAMPS_OBLIGATOIRES);
        }
        String trimmed = identifiant.trim();
        if (trimmed.length() > IDENTIFIANT_MAX_LENGTH || !IDENTIFIANT_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessException("Format d'identifiant invalide.");
        }
    }

    /**
     * Valide les champs d'une connexion Administrateur (identifiant + mot de passe + code).
     */
    public static void validateAdminLogin(String identifiant, char[] password, char[] adminCode) {
        validateClassicLogin(identifiant, password);
        if (adminCode == null || adminCode.length == 0) {
            throw new BusinessException(MSG_CHAMPS_OBLIGATOIRES);
        }
        validateAdminCodeFormat(adminCode);
    }

    /**
     * Valide le format d'un identifiant lors de la création ou mise à jour d'un compte.
     */
    public static String validateIdentifiant(String identifiant) {
        if (InputValidator.isBlank(identifiant)) {
            throw new BusinessException("L'identifiant est obligatoire.");
        }
        String trimmed = identifiant.trim();
        if (trimmed.length() > IDENTIFIANT_MAX_LENGTH) {
            throw new BusinessException(
                    "L'identifiant ne doit pas dépasser " + IDENTIFIANT_MAX_LENGTH + " caractères.");
        }
        if (!IDENTIFIANT_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessException(
                    "L'identifiant ne doit contenir que des lettres, chiffres ou . _ - @.");
        }
        return trimmed;
    }

    /**
     * Valide la robustesse minimale d'un nouveau mot de passe (création/réinitialisation).
     */
    public static void validateNewPassword(char[] password) {
        if (password == null || password.length == 0) {
            throw new BusinessException("Le mot de passe est obligatoire.");
        }
        if (password.length < PASSWORD_MIN_LENGTH || password.length > PASSWORD_MAX_LENGTH) {
            throw new BusinessException(
                    "Le mot de passe doit contenir entre " + PASSWORD_MIN_LENGTH
                            + " et " + PASSWORD_MAX_LENGTH + " caractères.");
        }
    }

    /**
     * Valide le format alphanumérique et la longueur du code Administrateur.
     */
    public static void validateAdminCodeFormat(char[] adminCode) {
        if (adminCode == null || adminCode.length == 0) {
            throw new BusinessException("Le code alphanumérique Administrateur est obligatoire.");
        }
        if (adminCode.length < ADMIN_CODE_MIN_LENGTH || adminCode.length > ADMIN_CODE_MAX_LENGTH) {
            throw new BusinessException(
                    "Le code Administrateur doit contenir entre " + ADMIN_CODE_MIN_LENGTH
                            + " et " + ADMIN_CODE_MAX_LENGTH + " caractères alphanumériques.");
        }
        String asStr = new String(adminCode);
        if (!ADMIN_CODE_PATTERN.matcher(asStr).matches()) {
            throw new BusinessException(
                    "Le code Administrateur doit être strictement alphanumérique (lettres et chiffres).");
        }
    }
}
