package com.orangia.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HasherTest {

    private final PasswordHasher passwordHasher = new PasswordHasher();
    private final AdminCodeHasher adminCodeHasher = new AdminCodeHasher();

    @Test
    void passwordHasherShouldUseDifferentSaltsForSameSecret() {
        String h1 = passwordHasher.hash("MonMotDePasse123".toCharArray());
        String h2 = passwordHasher.hash("MonMotDePasse123".toCharArray());

        assertNotEquals(h1, h2);
        assertTrue(h1.startsWith("pbkdf2_sha256$v1$"));
        assertTrue(passwordHasher.verify("MonMotDePasse123".toCharArray(), h1));
        assertTrue(passwordHasher.verify("MonMotDePasse123".toCharArray(), h2));
    }

    @Test
    void passwordHasherShouldRejectWrongAndMalformedHashes() {
        String hash = passwordHasher.hash("SecretValid1".toCharArray());

        assertFalse(passwordHasher.verify("MauvaisSecret".toCharArray(), hash));
        assertFalse(passwordHasher.verify(null, hash));
        assertFalse(passwordHasher.verify("SecretValid1".toCharArray(), null));
        assertFalse(passwordHasher.verify("SecretValid1".toCharArray(), "malformed"));
        assertFalse(passwordHasher.verify("SecretValid1".toCharArray(), "pbkdf2_sha256$v99$1000$aa$bb"));
        assertFalse(passwordHasher.verify("SecretValid1".toCharArray(), hash + "X"));
    }

    @Test
    void adminCodeHasherShouldBeSeparatedFromPasswordHasher() {
        char[] secret = "ADM12345".toCharArray();
        String passHash = passwordHasher.hash(secret);
        String codeHash = adminCodeHasher.hash(secret);

        assertTrue(codeHash.startsWith("orangia_admin_code$v1$"));
        assertTrue(adminCodeHasher.verify(secret, codeHash));
        assertFalse(adminCodeHasher.verify(secret, passHash),
                "Un hash de mot de passe ne doit jamais être accepté comme code Admin");
        assertFalse(passwordHasher.verify(secret, codeHash),
                "Un hash de code Admin ne doit jamais être accepté comme mot de passe");
    }

    @Test
    void emptySecretShouldThrowWithoutLeakingSecret() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> passwordHasher.hash(new char[0]));
        assertFalse(ex.getMessage().contains("pbkdf2"));
    }
}
