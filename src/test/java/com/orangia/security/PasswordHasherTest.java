package com.orangia.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher(new SecureRandom(), 10_000);

    @Test
    @DisplayName("Deux hachages du même mot de passe utilisent des sels différents")
    void should_produce_different_hashes_when_same_password_is_hashed_twice() {
        String premier = hasher.hash("MotDePasseTest1!".toCharArray());
        String second = hasher.hash("MotDePasseTest1!".toCharArray());

        assertAll(
                () -> assertNotEquals(premier, second),
                () -> assertTrue(premier.startsWith("pbkdf2_sha256$v1$")),
                () -> assertTrue(hasher.verify("MotDePasseTest1!".toCharArray(), premier)),
                () -> assertTrue(hasher.verify("MotDePasseTest1!".toCharArray(), second))
        );
    }

    @Test
    @DisplayName("Le hash stocké ne contient jamais le mot de passe en clair")
    void should_not_contain_plaintext_when_hashing() {
        String clair = "SecretVisible123!";
        String hash = hasher.hash(clair.toCharArray());

        assertAll(
                () -> assertFalse(hash.contains(clair)),
                () -> assertTrue(hash.contains("$")),
                () -> assertNotEquals(clair, hash)
        );
    }

    @Test
    @DisplayName("Un mot de passe incorrect ou un hash malformé est refusé")
    void should_reject_when_password_or_stored_hash_is_invalid() {
        String hash = hasher.hash("BonMotDePasse1!".toCharArray());

        assertAll(
                () -> assertFalse(hasher.verify("MauvaisMotDePasse1!".toCharArray(), hash)),
                () -> assertFalse(hasher.verify(null, hash)),
                () -> assertFalse(hasher.verify(new char[0], hash)),
                () -> assertFalse(hasher.verify("BonMotDePasse1!".toCharArray(), null)),
                () -> assertFalse(hasher.verify("BonMotDePasse1!".toCharArray(), " ") ),
                () -> assertFalse(hasher.verify("BonMotDePasse1!".toCharArray(), "pbkdf2_sha256$v1$10000$aa")),
                () -> assertFalse(hasher.verify("BonMotDePasse1!".toCharArray(),
                        "pbkdf2_sha256$v9$10000$YWJj$ZGVm"))
        );
    }

    @Test
    @DisplayName("Un secret vide ou des paramètres invalides sont refusés")
    void should_throw_when_secret_empty_or_iterations_insufficient() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> hasher.hash(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> hasher.hash(new char[0])),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new PasswordHasher(new SecureRandom(), 9_999)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new PasswordHasher(null, 10_000))
        );
    }
}
