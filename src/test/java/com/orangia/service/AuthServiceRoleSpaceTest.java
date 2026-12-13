package com.orangia.service;

import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Tests unitaires (mockés) de la matrice de connexion par espace/rôle. Aucune base touchée. */
class AuthServiceRoleSpaceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-04-04T10:00:00Z"), ZoneOffset.UTC);
    private static final char[] PWD = "Pwd1!x".toCharArray();
    private static final char[] BAD = "Bad1!x".toCharArray();
    private static final char[] CODE_OK = "CODE123".toCharArray(); // format valide (>=6 alphanum)
    private static final char[] CODE_BAD = "BAD999".toCharArray();  // format valide mais valeur incorrecte

    private UtilisateurDAO utilisateurDAO;
    private SessionManager sessionManager;
    private AuthService authService;
    private PasswordHasher passwordHasher;
    private AdminCodeHasher adminCodeHasher;

    @BeforeEach
    void setUp() throws Exception {
        utilisateurDAO = mock(UtilisateurDAO.class);
        TentativeConnexionDAO tentativeConnexionDAO = mock(TentativeConnexionDAO.class);
        passwordHasher = mock(PasswordHasher.class);
        adminCodeHasher = mock(AdminCodeHasher.class);
        sessionManager = new SessionManager();
        AuthorizationService authorizationService = new AuthorizationService(sessionManager);
        JournalActionService journalActionService = mock(JournalActionService.class);
        TransactionManager transactionManager = mock(TransactionManager.class);

        when(tentativeConnexionDAO.findRecentByIdentifiant(anyString(), any(OffsetDateTime.class)))
                .thenReturn(java.util.List.of());
        when(transactionManager.executeInTransaction(any())).thenAnswer(inv -> {
            TransactionManager.SqlFunction<?> fn = inv.getArgument(0);
            return fn.apply(mock(Connection.class));
        });
        doAnswer(inv -> {
            TransactionManager.SqlConsumer fn = inv.getArgument(0);
            fn.accept(mock(Connection.class));
            return null;
        }).when(transactionManager).executeInTransactionVoid(any());

        authService = new AuthService(utilisateurDAO, tentativeConnexionDAO, passwordHasher, adminCodeHasher,
                sessionManager, authorizationService, journalActionService, transactionManager, CLOCK);
    }

    private static Utilisateur utilisateur(Long id, Role role, Long idFerme, String statut, String identifiant) {
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(id); u.setRole(role); u.setIdFerme(idFerme); u.setStatut(statut);
        u.setIdentifiant(identifiant); u.setNom("Nom"); u.setPrenom("Prenom");
        u.setMotDePasseHash("HASH"); u.setCodeAccesHash(role == Role.ADMINISTRATEUR ? "CODEHASH" : null);
        return u;
    }

    @Test @DisplayName("Admin: bons identifiants + bon code => session créée")
    void adminLoginSuccess() throws Exception {
        when(utilisateurDAO.findByIdentifiant("admin")).thenReturn(Optional.of(utilisateur(1L, Role.ADMINISTRATEUR, null, "ACTIF", "admin")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        when(adminCodeHasher.verify(any(char[].class), eq("CODEHASH"))).thenReturn(true);
        UserSession s = authService.loginAdmin("admin", PWD.clone(), CODE_OK.clone());
        assertEquals(Role.ADMINISTRATEUR, s.role());
        assertEquals(1L, s.idUtilisateur());
        assertTrue(sessionManager.getCurrentSession().isPresent());
    }

    @Test @DisplayName("Admin: mauvais mot de passe => refus sans session")
    void adminWrongPassword() throws Exception {
        when(utilisateurDAO.findByIdentifiant("admin")).thenReturn(Optional.of(utilisateur(1L, Role.ADMINISTRATEUR, null, "ACTIF", "admin")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(false);
        when(adminCodeHasher.verify(any(char[].class), eq("CODEHASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.loginAdmin("admin", BAD.clone(), CODE_OK.clone()));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Admin: mauvais code (format valide, valeur fausse) => refus sans session")
    void adminWrongCode() throws Exception {
        when(utilisateurDAO.findByIdentifiant("admin")).thenReturn(Optional.of(utilisateur(1L, Role.ADMINISTRATEUR, null, "ACTIF", "admin")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        when(adminCodeHasher.verify(any(char[].class), eq("CODEHASH"))).thenReturn(false);
        assertThrows(AuthenticationException.class, () -> authService.loginAdmin("admin", PWD.clone(), CODE_BAD.clone()));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Admin ne peut pas se connecter via l'espace RH")
    void adminCannotUseRhSpace() throws Exception {
        when(utilisateurDAO.findByIdentifiant("admin")).thenReturn(Optional.of(utilisateur(1L, Role.ADMINISTRATEUR, null, "ACTIF", "admin")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.login("admin", PWD.clone(), Role.RH));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Responsable: connexion valide sur son espace avec ferme")
    void responsableSuccess() throws Exception {
        when(utilisateurDAO.findByIdentifiant("resp")).thenReturn(Optional.of(utilisateur(2L, Role.RESPONSABLE, 10L, "ACTIF", "resp")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        UserSession s = authService.login("resp", PWD.clone(), Role.RESPONSABLE);
        assertEquals(Role.RESPONSABLE, s.role());
        assertEquals(10L, s.idFerme());
        assertTrue(sessionManager.getCurrentSession().isPresent());
    }

    @Test @DisplayName("Responsable: refus sur espace Admin (espace admin exige loginAdmin)")
    void responsableRefusedOnAdminSpace() throws Exception {
        // login() rejette l'espace ADMINISTRATEUR (BusinessException) avant même la vérification du compte
        assertThrows(BusinessException.class, () -> authService.login("resp", PWD.clone(), Role.ADMINISTRATEUR));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("RH: connexion valide sur son espace")
    void rhSuccess() throws Exception {
        when(utilisateurDAO.findByIdentifiant("rh")).thenReturn(Optional.of(utilisateur(3L, Role.RH, null, "ACTIF", "rh")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        UserSession s = authService.login("rh", PWD.clone(), Role.RH);
        assertEquals(Role.RH, s.role());
        assertNull(s.idFerme());
    }

    @Test @DisplayName("RH: refus sur espace Comptable")
    void rhRefusedOnComptable() throws Exception {
        when(utilisateurDAO.findByIdentifiant("rh")).thenReturn(Optional.of(utilisateur(3L, Role.RH, null, "ACTIF", "rh")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.login("rh", PWD.clone(), Role.COMPTABLE));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Comptable: connexion valide sur son espace")
    void comptableSuccess() throws Exception {
        when(utilisateurDAO.findByIdentifiant("compta")).thenReturn(Optional.of(utilisateur(4L, Role.COMPTABLE, null, "ACTIF", "compta")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        UserSession s = authService.login("compta", PWD.clone(), Role.COMPTABLE);
        assertEquals(Role.COMPTABLE, s.role());
    }

    @Test @DisplayName("Comptable: refus sur espace Responsable")
    void comptableRefusedOnResponsable() throws Exception {
        when(utilisateurDAO.findByIdentifiant("compta")).thenReturn(Optional.of(utilisateur(4L, Role.COMPTABLE, null, "ACTIF", "compta")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.login("compta", PWD.clone(), Role.RESPONSABLE));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Compte DESACTIVE refusé")
    void inactiveRefused() throws Exception {
        when(utilisateurDAO.findByIdentifiant("rh")).thenReturn(Optional.of(utilisateur(3L, Role.RH, null, "DESACTIVE", "rh")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.login("rh", PWD.clone(), Role.RH));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Compte SUSPENDU refusé")
    void suspendedRefused() throws Exception {
        when(utilisateurDAO.findByIdentifiant("rh")).thenReturn(Optional.of(utilisateur(3L, Role.RH, null, "SUSPENDU", "rh")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.login("rh", PWD.clone(), Role.RH));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Responsable sans ferme refusé")
    void responsableWithoutFarmRefused() throws Exception {
        when(utilisateurDAO.findByIdentifiant("resp")).thenReturn(Optional.of(utilisateur(2L, Role.RESPONSABLE, null, "ACTIF", "resp")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        assertThrows(AuthenticationException.class, () -> authService.login("resp", PWD.clone(), Role.RESPONSABLE));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Identifiant inexistant refusé")
    void unknownUserRefused() throws Exception {
        when(utilisateurDAO.findByIdentifiant("ghost")).thenReturn(Optional.empty());
        assertThrows(AuthenticationException.class, () -> authService.login("ghost", PWD.clone(), Role.RH));
        assertTrue(sessionManager.getCurrentSession().isEmpty());
    }

    @Test @DisplayName("Déconnexion invalide la session")
    void logoutInvalidatesSession() throws Exception {
        when(utilisateurDAO.findByIdentifiant("rh")).thenReturn(Optional.of(utilisateur(3L, Role.RH, null, "ACTIF", "rh")));
        when(passwordHasher.verify(any(char[].class), eq("HASH"))).thenReturn(true);
        authService.login("rh", PWD.clone(), Role.RH);
        assertTrue(sessionManager.getCurrentSession().isPresent());
        authService.logout();
        assertTrue(sessionManager.getCurrentSession().isEmpty());
        assertThrows(AuthenticationException.class, sessionManager::requireSession);
    }
}
