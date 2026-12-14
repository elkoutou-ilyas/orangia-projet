package com.orangia.integration;

import com.orangia.TestDatabase;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.JournalAction;
import com.orangia.model.Role;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for the Administrator flow: account management,
 * access control, and audit consultation on the dedicated local {@code orangia_test_disposable*} database.
 */
class AdminIntegrationTest {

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
    @DisplayName("Admin creates RH/Comptable/Responsable accounts and lists profiles without secrets")
    void should_create_accounts_and_list_profiles_without_secrets() throws Exception {
        loginAdmin();

        ProfilUtilisateur rh = fixture.utilisateurService.creerCompte(
                "nouveau.rh", "NouveauPass1!".toCharArray(), null,
                Role.RH, null, "Nouveau", "RH", null, "nouveau.rh@orangia.test");
        ProfilUtilisateur comptable = fixture.utilisateurService.creerCompte(
                "nouveau.comptable", "NouveauPass1!".toCharArray(), null,
                Role.COMPTABLE, null, "Nouveau", "Comptable", null, "nouveau.comptable@orangia.test");
        long fermeLibreId = fermeLibreId();
        ProfilUtilisateur responsable = fixture.utilisateurService.creerCompte(
                "nouveau.resp", "NouveauPass1!".toCharArray(), null,
                Role.RESPONSABLE, fermeLibreId, "Nouveau", "Responsable", null, "nouveau.resp@orangia.test");

        List<ProfilUtilisateur> profils = fixture.utilisateurService.listerUtilisateurs();

        assertAll(
                () -> assertEquals(Role.RH, rh.role()),
                () -> assertEquals(Role.COMPTABLE, comptable.role()),
                () -> assertEquals(Role.RESPONSABLE, responsable.role()),
                () -> assertEquals(fermeLibreId, responsable.idFerme()),
                () -> assertTrue(profils.stream().anyMatch(p -> "nouveau.rh".equals(p.identifiant()))),
                () -> assertTrue(profils.stream().anyMatch(p -> "nouveau.comptable".equals(p.identifiant()))),
                () -> assertTrue(profils.stream().noneMatch(p -> p.identifiant() == null))
        );

        ProfilUtilisateur relu = fixture.utilisateurService.consulterProfil(rh.idUtilisateur());
        assertAll(
                () -> assertEquals("nouveau.rh", relu.identifiant()),
                () -> assertEquals("ACTIF", relu.statut()),
                () -> assertNull(relu.idFerme())
        );
    }

    @Test
    @DisplayName("A disabled account cannot log in")
    void should_prevent_login_when_admin_disables_account() throws Exception {
        loginAdmin();
        ProfilUtilisateur rh = fixture.utilisateurService.creerCompte(
                "rh.desactive", "NouveauPass1!".toCharArray(), null,
                Role.RH, null, "RH", "Desactive", null, "rh.desactive@orangia.test");
        fixture.utilisateurService.desactiverCompte(rh.idUtilisateur(), "Test desactivation");
        fixture.authService.logout();

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> fixture.authService.login("rh.desactive", "NouveauPass1!".toCharArray(), Role.RH));

        assertNotNull(ex.getMessage());
        assertFalse(fixture.sessionManager.isAuthenticated());
    }

    @Test
    @DisplayName("A suspended then reactivated account can log in again")
    void should_allow_login_after_reactivation() throws Exception {
        loginAdmin();
        ProfilUtilisateur rh = fixture.utilisateurService.creerCompte(
                "rh.suspendu", "NouveauPass1!".toCharArray(), null,
                Role.RH, null, "RH", "Suspendu", null, "rh.suspendu@orangia.test");
        fixture.utilisateurService.suspendreCompte(rh.idUtilisateur(), "Suspension temporaire");

        fixture.authService.logout();
        assertThrows(AuthenticationException.class,
                () -> fixture.authService.login("rh.suspendu", "NouveauPass1!".toCharArray(), Role.RH));

        loginAdmin();
        fixture.utilisateurService.activerCompte(rh.idUtilisateur(), "Reactivation");
        fixture.authService.logout();

        UserSession session = fixture.authService.login("rh.suspendu", "NouveauPass1!".toCharArray(), Role.RH);
        assertAll(
                () -> assertEquals("rh.suspendu", session.identifiant()),
                () -> assertEquals(Role.RH, session.role()),
                () -> assertTrue(fixture.sessionManager.isAuthenticated())
        );
    }

    @Test
    @DisplayName("Admin cannot disable their own account")
    void should_reject_self_deactivation() throws Exception {
        loginAdmin();
        Long adminId = fixture.sessionManager.requireSession().idUtilisateur();

        assertThrows(BusinessException.class,
                () -> fixture.utilisateurService.desactiverCompte(adminId, "Auto-desactivation interdite"));
    }

    @Test
    @DisplayName("Non-admin cannot manage users or consult the audit log")
    void should_deny_admin_operations_to_non_admin() throws Exception {
        fixture.authService.login(
                TestDatabase.RH_IDENTIFIANT,
                TestDatabase.RH_MOT_DE_PASSE.toCharArray(),
                Role.RH);

        assertAll(
                () -> assertThrows(Exception.class, () -> fixture.utilisateurService.listerUtilisateurs()),
                () -> assertThrows(Exception.class, () -> fixture.utilisateurService.creerCompte(
                        "x.y", "NouveauPass1!".toCharArray(), null, Role.RH, null,
                        "X", "Y", null, "x.y@orangia.test")),
                () -> assertThrows(Exception.class, () -> fixture.auditService.rechercher(
                        null, null, null, null, null, null, null, 50))
        );
    }

    @Test
    @DisplayName("Admin can search the audit log and see security actions")
    void should_allow_admin_to_search_audit_log() throws Exception {
        assertThrows(AuthenticationException.class,
                () -> fixture.authService.login(
                        TestDatabase.RH_IDENTIFIANT,
                        "WrongPass1!".toCharArray(),
                        Role.RH));

        loginAdmin();
        OffsetDateTime debut = OffsetDateTime.now().minusMinutes(5);
        OffsetDateTime fin = OffsetDateTime.now().plusMinutes(5);

        List<JournalAction> resultats = fixture.auditService.rechercher(
                null, "SECURITE", "AUTHENTIFICATION", null, null, debut, fin, 100);

        assertFalse(resultats.isEmpty());
        assertTrue(resultats.stream().anyMatch(j -> "CONNEXION_ECHOUEE".equals(j.getAction())));
        assertTrue(resultats.stream().noneMatch(j -> {
            String d = String.valueOf(j.getDescription()) + String.valueOf(j.getAnciennesValeurs()) + String.valueOf(j.getNouvellesValeurs());
            return d.contains("WrongPass1!");
        }));
    }

    @Test
    @DisplayName("Responsable farm assignment is persisted")
    void should_assign_responsable_to_farm() throws Exception {
        loginAdmin();
        long fermeId = fermeLibreId();

        ProfilUtilisateur responsable = fixture.utilisateurService.creerCompte(
                "resp.affecte", "NouveauPass1!".toCharArray(), null,
                Role.RESPONSABLE, fermeId, "Resp", "Affecte", null, "resp.affecte@orangia.test");

        ProfilUtilisateur relu = fixture.utilisateurService.consulterProfil(responsable.idUtilisateur());
        assertAll(
                () -> assertEquals(Role.RESPONSABLE, relu.role()),
                () -> assertEquals(fermeId, relu.idFerme()),
                () -> assertEquals("resp.affecte", relu.identifiant())
        );
    }

    private long fermeLibreId() throws Exception {
        try (var conn = com.orangia.database.DatabaseConnection.getConnection();
             var st = conn.createStatement();
             var rs = st.executeQuery(
                     "SELECT f.id_ferme FROM FERME f WHERE NOT EXISTS ("
                             + "SELECT 1 FROM UTILISATEUR u JOIN ROLE r ON r.id_role = u.id_role "
                             + "WHERE u.id_ferme = f.id_ferme AND r.nom_role = 'RESPONSABLE' AND u.statut = 'ACTIF'"
                             + ") ORDER BY f.id_ferme LIMIT 1")) {
            assertTrue(rs.next(), "Une ferme sans responsable actif est requise dans la base jetable");
            return rs.getLong(1);
        }
    }
}
