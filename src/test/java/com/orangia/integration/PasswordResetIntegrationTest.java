package com.orangia.integration;

import com.orangia.TestDatabase;
import com.orangia.exception.AuthenticationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for password/admin-code reset flows.
 * Verifies DB persistence (hashes only) and authentication impact.
 */
class PasswordResetIntegrationTest {

    private Sprint4Fixture fixture;

    @BeforeEach
    void setUp() {
        TestDatabase.assumeSchemaReady();
        TestDatabase.reset();
        fixture = new Sprint4Fixture();
    }

    private void loginAdmin() throws Exception {
        fixture.authService.loginAdmin(
                TestDatabase.ADMIN_IDENTIFIANT,
                TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                TestDatabase.ADMIN_CODE.toCharArray());
    }

    @Test
    @DisplayName("After password reset, old password fails and new password works")
    void should_accept_new_password_and_reject_old_one() throws Exception {
        loginAdmin();
        ProfilUtilisateur rh = fixture.utilisateurService.creerCompte(
                "rh.reset", "AncienPass1!".toCharArray(), null,
                Role.RH, null, "RH", "Reset", null, "rh.reset@orangia.test");

        String ancienHash = TestDatabase.findUser("rh.reset").getMotDePasseHash();
        fixture.utilisateurService.reinitialiserMotDePasse(rh.idUtilisateur(), "NouveauPass1!".toCharArray(), "Reset test");
        String nouveauHash = TestDatabase.findUser("rh.reset").getMotDePasseHash();

        fixture.authService.logout();

        assertThrows(AuthenticationException.class,
                () -> fixture.authService.login("rh.reset", "AncienPass1!".toCharArray(), Role.RH));

        UserSession session = fixture.authService.login("rh.reset", "NouveauPass1!".toCharArray(), Role.RH);

        assertAll(
                () -> assertNotNull(ancienHash),
                () -> assertNotNull(nouveauHash),
                () -> assertNotEquals(ancienHash, nouveauHash),
                () -> assertFalse(nouveauHash.contains("NouveauPass1!")),
                () -> assertTrue(nouveauHash.startsWith("pbkdf2_sha256$v1$")),
                () -> assertEquals("rh.reset", session.identifiant())
        );
    }

    @Test
    @DisplayName("After admin code reset, old code fails and new code works")
    void should_accept_new_admin_code_and_reject_old_one() throws Exception {
        loginAdmin();
        Long adminId = fixture.sessionManager.requireSession().idUtilisateur();

        String ancienHash = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT).getCodeAccesHash();
        fixture.utilisateurService.reinitialiserCodeAdmin(adminId, "NEWCODE99".toCharArray(), "Rotation code");
        String nouveauHash = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT).getCodeAccesHash();

        fixture.authService.logout();

        assertThrows(AuthenticationException.class,
                () -> fixture.authService.loginAdmin(
                        TestDatabase.ADMIN_IDENTIFIANT,
                        TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                        TestDatabase.ADMIN_CODE.toCharArray()));

        UserSession session = fixture.authService.loginAdmin(
                TestDatabase.ADMIN_IDENTIFIANT,
                TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                "NEWCODE99".toCharArray());

        assertAll(
                () -> assertNotNull(ancienHash),
                () -> assertNotNull(nouveauHash),
                () -> assertNotEquals(ancienHash, nouveauHash),
                () -> assertFalse(nouveauHash.contains("NEWCODE99")),
                () -> assertTrue(nouveauHash.startsWith("orangia_admin_code$v1$")),
                () -> assertEquals(Role.ADMINISTRATEUR, session.role())
        );
    }

    @Test
    @DisplayName("Reset never stores plaintext secrets in DB")
    void should_not_store_plaintext_secrets_after_reset() throws Exception {
        loginAdmin();
        ProfilUtilisateur rh = fixture.utilisateurService.creerCompte(
                "rh.plain", "AncienPass1!".toCharArray(), null,
                Role.RH, null, "RH", "Plain", null, "rh.plain@orangia.test");

        fixture.utilisateurService.reinitialiserMotDePasse(rh.idUtilisateur(), "SecretReset1!".toCharArray(), "Controle stockage");
        Utilisateur relu = TestDatabase.findUser("rh.plain");

        assertNotNull(relu);
        assertAll(
                () -> assertNotEquals("SecretReset1!", relu.getMotDePasseHash()),
                () -> assertFalse(relu.getMotDePasseHash().contains("SecretReset1!")),
                () -> assertNull(relu.getCodeAccesHash())
        );
    }
}