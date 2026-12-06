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
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JournalAndAuditServiceTest {

    private FakeJournalActionDAO journalDAO;
    private SessionManager sessionManager;
    private JournalActionService journalService;
    private AuditService auditService;

    @BeforeEach
    void setUp() {
        journalDAO = new FakeJournalActionDAO();
        sessionManager = new SessionManager();
        AuthorizationService authz = new AuthorizationService(sessionManager);
        journalService = new JournalActionService(journalDAO);
        auditService = new AuditService(journalDAO, authz);

        Utilisateur admin = new Utilisateur();
        admin.setIdUtilisateur(1L);
        admin.setIdentifiant("admin");
        admin.setRole(Role.ADMINISTRATEUR);
        admin.setStatut("ACTIF");
        sessionManager.openSession(admin, OffsetDateTime.now(ZoneOffset.UTC));
    }

    @Test
    void journalShouldRedactSensitiveKeysAndSupportAnonymousAttempts() {
        JournalAction logged = journalService.logAction(
                1L, 2L, "TEST_ACTION", "ADMINISTRATION", "UTILISATEUR", 5L,
                "Test password=MonSecret",
                Map.of("motDePasseHash", "secretHash", "statut", "ACTIF",
                        "details", Map.of("codeAdmin", "NESTED_SECRET")),
                Map.of("codeAdmin", "ADM123", "statut", "DESACTIVE"),
                JournalActionService.RESULTAT_SUCCES,
                null
        );

        assertFalse(logged.getDescription().contains("MonSecret"));
        assertFalse(logged.getAnciennesValeurs().contains("secretHash"));
        assertFalse(logged.getNouvellesValeurs().contains("ADM123"));
        assertFalse(logged.getAnciennesValeurs().contains("NESTED_SECRET"));
        assertTrue(logged.getAnciennesValeurs().contains("[REDACTED]"));

        JournalAction anon = journalService.logSecurityEvent(
                null, "hacker", null, "CONNEXION_ECHOUEE",
                "Tentative inconnue", JournalActionService.RESULTAT_ECHEC, "IDENTIFIANT_INCONNU"
        );
        assertNull(anon.getUtilisateur());
        assertEquals("hacker", anon.getIdentifiantTente());
    }

    @Test
    void auditShouldFilterInReadOnlyAndRestrictToAdmin() {
        journalService.logAction(1L, 10L, "A1", "RH", "SALAIRE", 100L,
                "Calcul", null, null, "SUCCES", null);
        journalService.logAction(2L, 20L, "A2", "PRODUCTION", "RECOLTE", 200L,
                "Récolte", null, null, "SUCCES", null);

        List<JournalAction> rhOnly = auditService.rechercher(
                null, "RH", null, null, 10L, null, null, 50);
        assertEquals(1, rhOnly.size());
        assertEquals("A1", rhOnly.get(0).getAction());

        OffsetDateTime t1 = OffsetDateTime.now(ZoneOffset.UTC);
        assertThrows(BusinessException.class,
                () -> auditService.rechercher(null, null, null, null, null, t1, t1, 10));

        // Non-Admin refusé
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
    void journalAndAuditShouldExposeNoMutatingOrDeleteOperation() {
        for (var method : JournalActionDAO.class.getMethods()) {
            String name = method.getName().toLowerCase();
            assertFalse(name.startsWith("update") || name.startsWith("delete") || name.startsWith("remove"),
                    "Le journal doit rester append-only : " + method.getName());
        }
        for (var method : AuditService.class.getDeclaredMethods()) {
            String name = method.getName().toLowerCase();
            assertFalse(name.startsWith("update") || name.startsWith("delete") || name.startsWith("remove"),
                    "L'audit doit rester en lecture seule : " + method.getName());
        }
    }
}
