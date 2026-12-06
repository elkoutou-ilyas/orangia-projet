package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.JournalAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JournalActionServiceTest {

    private JournalActionDAO journalDAO;
    private JournalActionService service;

    @BeforeEach
    void setUp() {
        journalDAO = mock(JournalActionDAO.class);
        service = new JournalActionService(journalDAO);
    }

    @Test
    @DisplayName("Les clés sensibles sont masquées, y compris imbriquées et dans le texte")
    void should_redact_sensitive_values_when_logging_action() throws SQLException {
        when(journalDAO.save(any(JournalAction.class))).thenAnswer(inv -> inv.getArgument(0));

        JournalAction logged = service.logAction(
                1L, 2L, "TEST_ACTION", "ADMINISTRATION", "UTILISATEUR", 5L,
                "Connexion avec password=MonSecret",
                Map.of("motDePasseHash", "hashSecret",
                        "statut", "ACTIF",
                        "details", Map.of("codeAdmin", "NESTED_SECRET")),
                Map.of("codeAcces", "ADM123", "statut", "DESACTIVE"),
                JournalActionService.RESULTAT_SUCCES,
                null
        );

        assertAll(
                () -> assertNotNull(logged),
                () -> assertFalse(logged.getDescription().contains("MonSecret")),
                () -> assertTrue(logged.getDescription().contains("[REDACTED]")),
                () -> assertFalse(logged.getAnciennesValeurs().contains("hashSecret")),
                () -> assertFalse(logged.getAnciennesValeurs().contains("NESTED_SECRET")),
                () -> assertTrue(logged.getAnciennesValeurs().contains("[REDACTED]")),
                () -> assertFalse(logged.getNouvellesValeurs().contains("ADM123")),
                () -> assertTrue(logged.getNouvellesValeurs().contains("[REDACTED]")),
                () -> assertEquals("SUCCES", logged.getResultat())
        );
    }

    @Test
    @DisplayName("Un événement de sécurité anonyme conserve l'identifiant tenté")
    void should_log_anonymous_security_event_when_identifiant_tente_present() throws SQLException {
        when(journalDAO.save(any(JournalAction.class))).thenAnswer(inv -> inv.getArgument(0));

        JournalAction logged = service.logSecurityEvent(
                null, "  inconnu  ", null, "CONNEXION_ECHOUEE",
                "Tentative inconnue", JournalActionService.RESULTAT_ECHEC, "IDENTIFIANT_INCONNU");

        assertAll(
                () -> assertNull(logged.getUtilisateur()),
                () -> assertEquals("inconnu", logged.getIdentifiantTente()),
                () -> assertEquals("SECURITE", logged.getModule()),
                () -> assertEquals("AUTHENTIFICATION", logged.getTypeOperation()),
                () -> assertEquals("ECHEC", logged.getResultat()),
                () -> assertEquals("IDENTIFIANT_INCONNU", logged.getMotif())
        );
    }

    @Test
    @DisplayName("Sans utilisateur ni identifiant tenté, la journalisation est refusée")
    void should_throw_when_no_user_and_no_attempted_identifier() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.logSecurityEvent(null, null, null, "ACTION",
                        "Description", "ECHEC", null));

        assertTrue(ex.getMessage().toLowerCase().contains("identifiant"));
    }

    @Test
    @DisplayName("Une action vide ou un résultat inconnu est refusé")
    void should_throw_when_action_blank_or_result_invalid() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.logAction(1L, null, " ", "MODULE", "TYPE", null,
                                "desc", null, null, "SUCCES", null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.logAction(1L, null, "ACTION", "MODULE", "TYPE", null,
                                "desc", null, null, "PEUT_ETRE", null))
        );
    }

    @Test
    @DisplayName("Un résultat nul est normalisé en SUCCES")
    void should_default_to_success_when_result_is_null() throws SQLException {
        when(journalDAO.save(any(JournalAction.class))).thenAnswer(inv -> inv.getArgument(0));

        JournalAction logged = service.logAction(1L, null, "ACTION", "MODULE", "TYPE", null,
                "desc", null, null, null, null);

        assertEquals("SUCCES", logged.getResultat());
    }

    @Test
    @DisplayName("La surcharge transactionnelle utilise la connexion fournie")
    void should_use_given_connection_when_logging_in_transaction() throws SQLException {
        Connection connection = mock(Connection.class);
        when(journalDAO.save(any(JournalAction.class), same(connection)))
                .thenAnswer(inv -> inv.getArgument(0));

        JournalAction logged = service.logAction(1L, null, "ACTION", "MODULE", "TYPE", null,
                "desc", null, null, "SUCCES", null, connection);

        ArgumentCaptor<JournalAction> captor = ArgumentCaptor.forClass(JournalAction.class);
        verify(journalDAO).save(captor.capture(), same(connection));
        assertEquals("ACTION", captor.getValue().getAction());
        assertEquals("MODULE", captor.getValue().getModule());
        assertSame(logged, captor.getValue());
    }

    @Test
    @DisplayName("Une erreur SQL devient une DatabaseException sans exposer de secret")
    void should_wrap_sql_exception_when_saving() throws SQLException {
        when(journalDAO.save(any(JournalAction.class))).thenThrow(new SQLException("panne"));

        DatabaseException ex = assertThrows(DatabaseException.class,
                () -> service.logAction(1L, null, "ACTION", "MODULE", "TYPE", null,
                        "desc", null, null, "SUCCES", null));

        assertFalse(ex.getMessage().contains("panne"));
    }

    @Test
    @DisplayName("toSanitizedJson masque les clés sensibles de façon récursive")
    void should_sanitize_keys_recursively_when_serializing() {
        String json = JournalActionService.toSanitizedJson(Map.of(
                "motDePasse", "secret",
                "nested", Map.of("adminCode", "code", "valeur", "ok")));

        assertAll(
                () -> assertTrue(json.contains("[REDACTED]")),
                () -> assertFalse(json.contains("secret")),
                () -> assertFalse(json.contains("\"code\"")),
                () -> assertTrue(json.contains("ok"))
        );
    }

    @Test
    @DisplayName("toSanitizedJson retourne null pour une map vide ou nulle")
    void should_return_null_when_no_values_to_serialize() {
        assertAll(
                () -> assertNull(JournalActionService.toSanitizedJson(null)),
                () -> assertNull(JournalActionService.toSanitizedJson(Map.of()))
        );
    }
}
