package com.orangia.service;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.TestFakes.FakeJournalActionDAO;
import com.orangia.service.TestFakes.FakeTentativeConnexionDAO;
import com.orangia.service.TestFakes.FakeUtilisateurDAO;
import com.orangia.service.TestFakes.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {

    private FakeUtilisateurDAO utilisateurDAO;
    private FakeTentativeConnexionDAO tentativeDAO;
    private FakeJournalActionDAO journalDAO;
    private PasswordHasher passwordHasher;
    private AdminCodeHasher adminCodeHasher;
    private SessionManager sessionManager;
    private MutableClock clock;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        utilisateurDAO = new FakeUtilisateurDAO();
        tentativeDAO = new FakeTentativeConnexionDAO();
        journalDAO = new FakeJournalActionDAO();
        passwordHasher = new PasswordHasher(new SecureRandom(), 10_000);
        adminCodeHasher = new AdminCodeHasher(new SecureRandom(), 10_000);
        sessionManager = new SessionManager();
        AuthorizationService authorizationService = new AuthorizationService(sessionManager);
        JournalActionService journalService = new JournalActionService(journalDAO);
        clock = new MutableClock(Instant.parse("2026-11-30T10:00:00Z"));

        authService = new AuthService(
                utilisateurDAO, tentativeDAO, passwordHasher, adminCodeHasher,
                sessionManager, authorizationService, journalService,
                TestFakes.noOpTransactionManager(), clock
        );

        saveUser("admin1", "PassAdmin1!", "ADM12345", Role.ADMINISTRATEUR, null, "ACTIF");
        saveUser("resp1", "PassResp1!", null, Role.RESPONSABLE, 1L, "ACTIF");
        saveUser("rh1", "PassRh123!", null, Role.RH, null, "ACTIF");
        saveUser("comp1", "PassComp1!", null, Role.COMPTABLE, null, "ACTIF");
        saveUser("inactif1", "PassInac1!", null, Role.RH, null, "DESACTIVE");
    }

    private void saveUser(String id, String pwd, String adminCode, Role role, Long idFerme, String statut) {
        Utilisateur u = new Utilisateur();
        u.setIdentifiant(id);
        u.setMotDePasseHash(passwordHasher.hash(pwd.toCharArray()));
        u.setCodeAccesHash(adminCode != null ? adminCodeHasher.hash(adminCode.toCharArray()) : null);
        u.setRole(role);
        u.setIdFerme(idFerme);
        u.setNom("Nom");
        u.setPrenom("Prenom");
        u.setStatut(statut);
        utilisateurDAO.save(u);
    }

    @Test
    void classicLoginShouldSucceedForResponsableRhComptableAndLogout() {
        UserSession s1 = authService.login("resp1", "PassResp1!".toCharArray(), Role.RESPONSABLE);
        assertEquals(Role.RESPONSABLE, s1.role());
        assertEquals(1L, s1.idFerme());
        authService.logout();
        assertFalse(sessionManager.isAuthenticated());

        UserSession s2 = authService.login("rh1", "PassRh123!".toCharArray(), Role.RH);
        assertEquals(Role.RH, s2.role());
        authService.logout();

        UserSession s3 = authService.login("comp1", "PassComp1!".toCharArray(), Role.COMPTABLE);
        assertEquals(Role.COMPTABLE, s3.role());
        authService.logout();
    }

    @Test
    void adminLoginShouldRequireThreeFactorsAndValidCodeHash() {
        assertThrows(BusinessException.class,
                () -> authService.login("admin1", "PassAdmin1!".toCharArray(), Role.ADMINISTRATEUR));

        AuthenticationException badCode = assertThrows(AuthenticationException.class,
                () -> authService.loginAdmin("admin1", "PassAdmin1!".toCharArray(), "WRONG999".toCharArray()));
        assertEquals(AuthService.MSG_IDENTIFIANTS_INCORRECTS, badCode.getMessage());

        UserSession adminSession = authService.loginAdmin(
                "admin1", "PassAdmin1!".toCharArray(), "ADM12345".toCharArray());
        assertEquals(Role.ADMINISTRATEUR, adminSession.role());
        assertTrue(sessionManager.isAuthenticated());
    }

    @Test
    void adminWithoutCodeHashMustBeRejectedEvenWithValidPassword() {
        saveUser("adminSansCode", "PassAdmin2!", null, Role.ADMINISTRATEUR, null, "ACTIF");

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> authService.loginAdmin(
                        "adminSansCode", "PassAdmin2!".toCharArray(), "ADM99999".toCharArray()));
        assertEquals(AuthService.MSG_IDENTIFIANTS_INCORRECTS, ex.getMessage());
        assertFalse(sessionManager.isAuthenticated());
    }

    @Test
    void wrongSpaceDisabledAccountAndUnknownUserShouldBeRejectedWithAudit() {
        AuthenticationException wrongSpace = assertThrows(AuthenticationException.class,
                () -> authService.login("resp1", "PassResp1!".toCharArray(), Role.RH));
        assertEquals(AuthService.MSG_MAUVAIS_ESPACE, wrongSpace.getMessage());

        // Un Responsable ne peut jamais accéder à l'espace Administrateur.
        assertThrows(BusinessException.class,
                () -> authService.login("resp1", "PassResp1!".toCharArray(), Role.ADMINISTRATEUR));
        AuthenticationException respVersAdmin = assertThrows(AuthenticationException.class,
                () -> authService.loginAdmin(
                        "resp1", "PassResp1!".toCharArray(), "ADM12345".toCharArray()));
        assertEquals(AuthService.MSG_MAUVAIS_ESPACE, respVersAdmin.getMessage());

        // Login Admin sans code : refusé avant toute vérification d'identité.
        assertThrows(BusinessException.class,
                () -> authService.loginAdmin("admin1", "PassAdmin1!".toCharArray(), new char[0]));

        AuthenticationException disabled = assertThrows(AuthenticationException.class,
                () -> authService.login("inactif1", "PassInac1!".toCharArray(), Role.RH));
        assertEquals(AuthService.MSG_COMPTE_DESACTIVE, disabled.getMessage());

        AuthenticationException unknown = assertThrows(AuthenticationException.class,
                () -> authService.login("inconnu", "Pass1234!".toCharArray(), Role.RH));
        assertEquals(AuthService.MSG_IDENTIFIANTS_INCORRECTS, unknown.getMessage());

        assertTrue(journalDAO.entries.stream()
                .anyMatch(j -> "inconnu".equals(j.getIdentifiantTente())
                        && "ECHEC".equals(j.getResultat())));
    }

    @Test
    void rateLimitingShouldApplyProgressiveDelayLockoutAndAllowAdminUnlock() {
        for (int i = 0; i < AuthService.MAX_FAILED_ATTEMPTS; i++) {
            assertThrows(AuthenticationException.class,
                    () -> authService.login("rh1", "WrongPass".toCharArray(), Role.RH));
            clock.advanceSeconds(10);
        }

        // À la 5e tentative échouée, blocage actif pendant MAX_LOCKOUT_SECONDS (300s)
        AuthenticationException locked = assertThrows(AuthenticationException.class,
                () -> authService.login("rh1", "PassRh123!".toCharArray(), Role.RH));
        assertEquals(AuthService.MSG_TROP_DE_TENTATIVES, locked.getMessage());

        // Déblocage par l'Administrateur
        authService.loginAdmin("admin1", "PassAdmin1!".toCharArray(), "ADM12345".toCharArray());
        authService.debloquerIdentifiant("rh1", "Utilisateur vérifié");
        authService.logout();

        UserSession unlockedSession = authService.login("rh1", "PassRh123!".toCharArray(), Role.RH);
        assertEquals("rh1", unlockedSession.identifiant());
    }
}
