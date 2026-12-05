package com.orangia.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.junit.jupiter.api.Assertions.*;

class AdminCodeHasherTest {

    private final AdminCodeHasher hasher = new AdminCodeHasher(new SecureRandom(), 10_000);
    private final PasswordHasher passwordHasher = new PasswordHasher(new SecureRandom(), 10_000);

    @Test
    @DisplayName("Deux hachages du même code Admin utilisent des sels différents")
    void should_produce_different_hashes_when_same_code_is_hashed_twice() {
        String premier = hasher.hash("ADMCODE1".toCharArray());
        String second = hasher.hash("ADMCODE1".toCharArray());

        assertAll(
                () -> assertNotEquals(premier, second),
                () -> assertTrue(premier.startsWith("orangia_admin_code$v1$")),
                () -> assertTrue(hasher.verify("ADMCODE1".toCharArray(), premier)),
                () -> assertTrue(hasher.verify("ADMCODE1".toCharArray(), second)),
                () -> assertFalse(premier.contains("ADMCODE1"))
        );
    }

    @Test
    @DisplayName("Un hash de mot de passe n'est jamais accepté comme code Admin")
    void should_reject_when_hash_comes_from_password_hasher() {
        char[] secret = "ADMCODE1".toCharArray();
        String passwordHash = passwordHasher.hash(secret);
        String adminHash = hasher.hash(secret);

        assertAll(
                () -> assertFalse(hasher.verify(secret, passwordHash)),
                () -> assertFalse(passwordHasher.verify(secret, adminHash))
        );
    }

    @Test
    @DisplayName("Un code incorrect ou un hash malformé est refusé")
    void should_reject_when_code_or_hash_is_invalid() {
        String hash = hasher.hash("ADMCODE1".toCharArray());

        assertAll(
                () -> assertFalse(hasher.verify("AUTRECODE2".toCharArray(), hash)),
                () -> assertFalse(hasher.verify(null, hash)),
                () -> assertFalse(hasher.verify(new char[0], hash)),
                () -> assertFalse(hasher.verify("ADMCODE1".toCharArray(), null)),
                () -> assertFalse(hasher.verify("ADMCODE1".toCharArray(), "malformed")),
                () -> assertFalse(hasher.verify("ADMCODE1".toCharArray(),
                        "orangia_admin_code$v2$10000$YWJj$ZGVm"))
        );
    }

    @Test
    @DisplayName("Un code vide ou des paramètres invalides sont refusés")
    void should_throw_when_code_empty_or_iterations_insufficient() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> hasher.hash(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> hasher.hash(new char[0])),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AdminCodeHasher(new SecureRandom(), 9_999)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AdminCodeHasher(null, 10_000))
        );
    }
}
