package com.orangia.security;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthenticationException;
import com.orangia.model.Role;
import com.orangia.model.TentativeConnexion;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.AuthService;
import com.orangia.service.JournalActionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Vérifie la limitation de tentatives de {@link AuthService} sans base de données.
 * Le seuil est {@link AuthService#PROGRESSIVE_DELAY_THRESHOLD} échecs, le blocage
 * maximal {@link AuthService#MAX_LOCKOUT_SECONDS} secondes.
 */
class LoginRateLimitTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-05T10:00:00Z");
    private static final String IDENTIFIANT = "rh.limite";
    private static final String MOT_DE_PASSE = "RhPass123!";

    private UtilisateurDAO utilisateurDAO;
    private TentativeConnexionDAO tentativeDAO;
    private JournalActionDAO journalDAO;
    private Connection connection;
    private AuthService authService;
    private Utilisateur utilisateur;

    @BeforeEach
    void setUp() throws SQLException {
        utilisateurDAO = mock(UtilisateurDAO.class);
        tentativeDAO = mock(TentativeConnexionDAO.class);
        journalDAO = mock(JournalActionDAO.class);
        connection = mock(Connection.class);

        PasswordHasher passwordHasher = new PasswordHasher(new SecureRandom(), 10_000);
        AdminCodeHasher adminCodeHasher = new AdminCodeHasher(new SecureRandom(), 10_000);
        SessionManager sessionManager = new SessionManager();
        JournalActionService journalService = new JournalActionService(journalDAO);
        TransactionManager transactionManager = new TransactionManager(() -> connection);

        utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(77L);
        utilisateur.setIdentifiant(IDENTIFIANT);
        utilisateur.setRole(Role.RH);
        utilisateur.setStatut("ACTIF");
        utilisateur.setNom("Test");
        utilisateur.setPrenom("Limite");
        utilisateur.setMotDePasseHash(passwordHasher.hash(MOT_DE_PASSE.toCharArray()));

        when(utilisateurDAO.findByIdentifiant(anyString())).thenReturn(Optional.of(utilisateur));
        when(tentativeDAO.findRecentByIdentifiant(anyString(), any())).thenReturn(List.of());

        authService = new AuthService(
                utilisateurDAO, tentativeDAO, passwordHasher, adminCodeHasher,
                sessionManager, new AuthorizationService(sessionManager), journalService,
                transactionManager, Clock.fixed(MAINTENANT, ZoneOffset.UTC)
        );
    }

    private static TentativeConnexion echec(OffsetDateTime date) {
        return new TentativeConnexion(null, IDENTIFIANT, null, null, false,
                "MOT_DE_PASSE_INCORRECT", date);
    }

    private static TentativeConnexion succes(OffsetDateTime date) {
        return new TentativeConnexion(null, IDENTIFIANT, null, null, true, null, date);
    }

    @Test
    @DisplayName("Moins de 3 échecs consécutifs : la connexion reste possible")
    void should_allow_login_when_fewer_than_threshold_failures() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any()))
                .thenReturn(List.of(echec(maintenant.minusSeconds(5)),
                        echec(maintenant.minusSeconds(10))));

        UserSession session = authService.login(IDENTIFIANT, MOT_DE_PASSE.toCharArray(), Role.RH);

        assertEquals(IDENTIFIANT, session.identifiant());
        assertEquals(Role.RH, session.role());
    }

    @Test
    @DisplayName("Au 3e échec, le délai progressif de 2 secondes bloque la tentative suivante")
    void should_block_when_third_failure_is_too_recent() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any()))
                .thenReturn(List.of(echec(maintenant.minusSeconds(1)),
                        echec(maintenant.minusSeconds(3)),
                        echec(maintenant.minusSeconds(5))));

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> authService.login(IDENTIFIANT, MOT_DE_PASSE.toCharArray(), Role.RH));

        assertEquals(AuthService.MSG_TROP_DE_TENTATIVES, ex.getMessage());
    }

    @Test
    @DisplayName("Le délai progressif est respecté : 2 secondes suffisent après 3 échecs")
    void should_allow_login_when_progressive_delay_elapsed() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any()))
                .thenReturn(List.of(echec(maintenant.minusSeconds(2)),
                        echec(maintenant.minusSeconds(4)),
                        echec(maintenant.minusSeconds(6))));

        UserSession session = authService.login(IDENTIFIANT, MOT_DE_PASSE.toCharArray(), Role.RH);

        assertEquals(IDENTIFIANT, session.identifiant());
    }

    @Test
    @DisplayName("Au 5e échec, le blocage passe à 300 secondes")
    void should_block_for_max_delay_when_max_failures_reached() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any()))
                .thenReturn(List.of(echec(maintenant.minusSeconds(AuthService.MAX_LOCKOUT_SECONDS - 1)),
                        echec(maintenant.minusSeconds(10)),
                        echec(maintenant.minusSeconds(20)),
                        echec(maintenant.minusSeconds(30)),
                        echec(maintenant.minusSeconds(40))));

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> authService.login(IDENTIFIANT, MOT_DE_PASSE.toCharArray(), Role.RH));

        assertEquals(AuthService.MSG_TROP_DE_TENTATIVES, ex.getMessage());
    }

    @Test
    @DisplayName("Après 300 secondes, une 6e tentative est de nouveau autorisée")
    void should_allow_login_when_max_lockout_elapsed() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any()))
                .thenReturn(List.of(echec(maintenant.minusSeconds(AuthService.MAX_LOCKOUT_SECONDS)),
                        echec(maintenant.minusSeconds(20)),
                        echec(maintenant.minusSeconds(30)),
                        echec(maintenant.minusSeconds(40)),
                        echec(maintenant.minusSeconds(50))));

        UserSession session = authService.login(IDENTIFIANT, MOT_DE_PASSE.toCharArray(), Role.RH);

        assertEquals(IDENTIFIANT, session.identifiant());
    }

    @Test
    @DisplayName("Une connexion réussie réinitialise le compteur d'échecs consécutifs")
    void should_reset_consecutive_counter_when_recent_success_exists() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any()))
                .thenReturn(List.of(succes(maintenant.minusSeconds(1)),
                        echec(maintenant.minusSeconds(2)),
                        echec(maintenant.minusSeconds(3)),
                        echec(maintenant.minusSeconds(4)),
                        echec(maintenant.minusSeconds(5))));

        UserSession session = authService.login(IDENTIFIANT, MOT_DE_PASSE.toCharArray(), Role.RH);

        assertEquals(IDENTIFIANT, session.identifiant());
    }

    @Test
    @DisplayName("Un identifiant inconnu subit la même limitation (pas de fuite d'information)")
    void should_rate_limit_unknown_identifier_too() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(utilisateurDAO.findByIdentifiant("inconnu.limite")).thenReturn(Optional.empty());
        when(tentativeDAO.findRecentByIdentifiant(eq("inconnu.limite"), any()))
                .thenReturn(List.of(
                        new TentativeConnexion(null, "inconnu.limite", null, null, false,
                                "IDENTIFIANT_INCONNU", maintenant.minusSeconds(1)),
                        new TentativeConnexion(null, "inconnu.limite", null, null, false,
                                "IDENTIFIANT_INCONNU", maintenant.minusSeconds(2)),
                        new TentativeConnexion(null, "inconnu.limite", null, null, false,
                                "IDENTIFIANT_INCONNU", maintenant.minusSeconds(3))));

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> authService.login("inconnu.limite", "MotDePasse1!".toCharArray(), Role.RH));

        assertEquals(AuthService.MSG_TROP_DE_TENTATIVES, ex.getMessage());
    }

    @Test
    @DisplayName("Un échec de mot de passe est enregistré et journalisé sans secret")
    void should_record_attempt_and_journal_when_password_is_wrong() throws SQLException {
        OffsetDateTime maintenant = OffsetDateTime.ofInstant(MAINTENANT, ZoneOffset.UTC);
        when(tentativeDAO.findRecentByIdentifiant(eq(IDENTIFIANT), any())).thenReturn(List.of());

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> authService.login(IDENTIFIANT, "MauvaisPass1!".toCharArray(), Role.RH));

        assertEquals(AuthService.MSG_IDENTIFIANTS_INCORRECTS, ex.getMessage());
        verify(tentativeDAO).save(
                org.mockito.ArgumentMatchers.argThat(t ->
                        t != null && !t.isSucces()
                                && "MOT_DE_PASSE_INCORRECT".equals(t.getMotifEchec())),
                same(connection));
        verify(journalDAO).save(
                org.mockito.ArgumentMatchers.argThat(j ->
                        j != null && "CONNEXION_ECHOUEE".equals(j.getAction())
                                && "ECHEC".equals(j.getResultat())
                                && !j.getDescription().contains("MauvaisPass1!")),
                same(connection));
    }
}
