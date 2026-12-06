package com.orangia.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Hachage et vérification dédiés au code alphanumérique de l'Administrateur.
 *
 * <p>Séparé de {@link PasswordHasher} et utilisant un domaine/préfixe distinct
 * ({@code orangia_admin_code$v1$...}) afin qu'un hash de mot de passe ne puisse
 * jamais être accepté comme hash de code Administrateur et réciproquement.</p>
 */
public class AdminCodeHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String FORMAT_PREFIX = "orangia_admin_code";
    private static final String FORMAT_VERSION = "v1";
    private static final int DEFAULT_ITERATIONS = 150_000;
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int KEY_LENGTH_BITS = 256;

    private final SecureRandom secureRandom;
    private final int iterations;

    public AdminCodeHasher() {
        this(new SecureRandom(), DEFAULT_ITERATIONS);
    }

    public AdminCodeHasher(SecureRandom secureRandom, int iterations) {
        if (secureRandom == null) {
            throw new IllegalArgumentException("SecureRandom ne peut pas être null.");
        }
        if (iterations < 10_000) {
            throw new IllegalArgumentException("Nombre d'itérations insuffisant.");
        }
        this.secureRandom = secureRandom;
        this.iterations = iterations;
    }

    public String hash(char[] rawAdminCode) {
        if (rawAdminCode == null || rawAdminCode.length == 0) {
            throw new IllegalArgumentException("Le code Administrateur à hacher ne peut pas être vide.");
        }

        byte[] salt = new byte[SALT_LENGTH_BYTES];
        secureRandom.nextBytes(salt);

        char[] copy = Arrays.copyOf(rawAdminCode, rawAdminCode.length);
        byte[] derived = deriveKey(copy, salt, iterations, KEY_LENGTH_BITS);
        try {
            Base64.Encoder encoder = Base64.getEncoder().withoutPadding();
            return FORMAT_PREFIX + "$" + FORMAT_VERSION + "$" + iterations + "$"
                    + encoder.encodeToString(salt) + "$" + encoder.encodeToString(derived);
        } finally {
            Arrays.fill(copy, '\0');
            Arrays.fill(derived, (byte) 0);
        }
    }

    public boolean verify(char[] rawAdminCode, String storedHash) {
        if (rawAdminCode == null || rawAdminCode.length == 0
                || storedHash == null || storedHash.isBlank()) {
            return false;
        }

        String[] parts = storedHash.split("\\$");
        if (parts.length != 5) {
            return false;
        }
        if (!FORMAT_PREFIX.equals(parts[0]) || !FORMAT_VERSION.equals(parts[1])) {
            return false;
        }

        int parsedIterations;
        byte[] salt;
        byte[] expectedHash;
        try {
            parsedIterations = Integer.parseInt(parts[2]);
            if (parsedIterations <= 0) {
                return false;
            }
            Base64.Decoder decoder = Base64.getDecoder();
            salt = decoder.decode(parts[3]);
            expectedHash = decoder.decode(parts[4]);
            if (salt.length == 0 || expectedHash.length == 0) {
                return false;
            }
        } catch (IllegalArgumentException e) {
            return false;
        }

        char[] copy = Arrays.copyOf(rawAdminCode, rawAdminCode.length);
        byte[] candidateHash = null;
        try {
            candidateHash = deriveKey(copy, salt, parsedIterations, expectedHash.length * 8);
            return MessageDigest.isEqual(expectedHash, candidateHash);
        } catch (RuntimeException e) {
            return false;
        } finally {
            Arrays.fill(copy, '\0');
            if (candidateHash != null) {
                Arrays.fill(candidateHash, (byte) 0);
            }
            Arrays.fill(expectedHash, (byte) 0);
        }
    }

    private static byte[] deriveKey(char[] secret, byte[] salt, int iterations, int keyLengthBits) {
        PBEKeySpec spec = new PBEKeySpec(secret, salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Erreur lors du calcul cryptographique PBKDF2.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
