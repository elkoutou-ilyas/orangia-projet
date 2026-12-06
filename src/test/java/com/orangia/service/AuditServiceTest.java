package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.JournalAction;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager;
import com.orangia.service.TestFakes.FakeJournalActionDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link AuditService} (read-only audit consultation).
 */
class AuditServiceTest {

    private FakeJournalActionDAO journalDAO;
    private SessionManager sessionManager;
    private AuditService auditService;

    @BeforeEach
    void setUp() {
        journalDAO = new FakeJournalActionDAO();
        sessionManager = new SessionManager();
        AuthorizationService authz = new AuthorizationService(sessionManager);
        auditService = new AuditService(journalDAO, authz);

        Utilisateur admin = new Utilisateur();
        admin.setIdUtilisateur(1L);
        admin.setIdentifiant("admin");
        admin.setRole(Role.ADMINISTRATEUR);
        admin.setStatut("ACTIF");
        sessionManager.openSession(admin, OffsetDateTime.now(ZoneOffset.UTC));
    }

    private JournalAction entry(Long userId, String action, String module, String type, Long opId, Long farmId, OffsetDateTime when) {
        JournalAction j = new JournalAction();
        if (userId != null) {
            Utilisateur u = new Utilisateur();
            u.setIdUtilisateur(userId);
            j.setUtilisateur(u);
        }
        j.setAction(action);
        j.setModule(module);
        j.setTypeOperation(type);
        j.setIdOperation(opId);
        j.setIdFerme(farmId);
        j.setDateAction(when);
        j.setResultat("SUCCES");
        return j;
    }

    @Test
    @DisplayName("Admin can search audit entries and results are filtered")
    void should_return_filtered_results_for_admin() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        journalDAO.save(entry(1L, "A1", "RH", "SALAIRE", 100L, 10L, now.minusMinutes(10)));
        journalDAO.save(entry(2L, "A2", "PRODUCTION", "RECOLTE", 200L, 20L, now.minusMinutes(5)));
        journalDAO.save(entry(1L, "A3", "RH", "SALAIRE", 101L, 10L, now.minusMinutes(1)));

        List<JournalAction> rhOnly = auditService.rechercher(null, "RH", null, null, 10L, null, null, 50);

        assertEquals(2, rhOnly.size());
        assertTrue(rhOnly.stream().allMatch(j -> "RH".equals(j.getModule())));
        assertTrue(rhOnly.stream().allMatch(j -> Long.valueOf(10L).equals(j.getIdFerme())));
    }

    @Test
    @DisplayName("Date range is validated as [start, end)")
    void should_reject_invalid_date_range() {
        OffsetDateTime t = OffsetDateTime.now(ZoneOffset.UTC);
        assertAll(
                () -> assertThrows(BusinessException.class,
                        () -> auditService.rechercher(null, null, null, null, null, t, t, 10)),
                () -> assertThrows(BusinessException.class,
                        () -> auditService.rechercher(null, null, null, null, null, t, t.minusSeconds(1), 10))
        );
    }

    @Test
    @DisplayName("Null/invalid limit falls back to default limit")
    void should_use_default_limit_when_limit_invalid() throws Exception {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        for (int i = 0; i < 3; i++) {
            journalDAO.save(entry(1L, "A" + i, "SECURITE", "AUTHENTIFICATION", (long) i, null, now.minusMinutes(i)));
        }

        List<JournalAction> withNull = auditService.rechercher(null, "SECURITE", null, null, null, null, null, null);
        List<JournalAction> withZero = auditService.rechercher(null, "SECURITE", null, null, null, null, null, 0);

        assertEquals(3, withNull.size());
        assertEquals(3, withZero.size());
    }

    @Test
    @DisplayName("Non-admin is denied")
    void should_deny_non_admin() {
        Utilisateur comptable = new Utilisateur();
        comptable.setIdUtilisateur(3L);
        comptable.setIdentifiant("comp");
        comptable.setRole(Role.COMPTABLE);
        comptable.setStatut("ACTIF");
        sessionManager.openSession(comptable, OffsetDateTime.now(ZoneOffset.UTC));

        assertThrows(AuthorizationException.class,
                () -> auditService.rechercher(null, null, null, null, null, null, null, 10));
    }

    @Test
    @DisplayName("Unauthenticated user is denied")
    void should_deny_unauthenticated() {
        sessionManager.invalidate();
        assertThrows(Exception.class,
                () -> auditService.rechercher(null, null, null, null, null, null, null, 10));
    }

    @Test
    @DisplayName("Audit service exposes no mutating operations and DAO is append-only")
    void should_be_read_only() {
        for (var method : JournalActionDAO.class.getMethods()) {
            String name = method.getName().toLowerCase();
            assertFalse(name.startsWith("update") || name.startsWith("delete") || name.startsWith("remove"),
                    "Journal must remain append-only: " + method.getName());
        }
        for (var method : AuditService.class.getDeclaredMethods()) {
            String name = method.getName().toLowerCase();
            assertFalse(name.startsWith("update") || name.startsWith("delete") || name.startsWith("remove"),
                    "Audit must remain read-only: " + method.getName());
        }
    }

    @Test
    @DisplayName("Constructor rejects null dependencies")
    void should_reject_null_dependencies() {
        AuthorizationService authz = new AuthorizationService(sessionManager);
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new AuditService(null, authz)),
                () -> assertThrows(IllegalArgumentException.class, () -> new AuditService(journalDAO, null))
        );
    }
}