package com.orangia.integration;

import com.orangia.TestDatabase;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.JournalAction;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.SessionManager.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Intégration authentification : vrais DAO JDBC, vrais hashers, base
 * {@code orangia_test_disposable*}. Le schéma est vérifié avant chaque test ; aucune table
 * n'est créée. Un schéma incomplet provoque un test ignoré avec la liste des
 * objets manquants.
 */
class AuthIntegrationTest {

    private Sprint4Fixture fixture;

    @BeforeEach
    void setUp() {
        TestDatabase.assumeSchemaReady();
        TestDatabase.reset();
        fixture = new Sprint4Fixture();
    }

    private List<JournalAction> journalSecurite() throws Exception {
        return fixture.journalActionDAO.search(
                null, "SECURITE", "AUTHENTIFICATION", null, null, null, null, 200);
    }

    @Test
    @DisplayName("Un Responsable valide ouvre une session avec sa ferme")
    void should_open_session_with_farm_when_responsable_credentials_are_valid() throws Exception {
        UserSession session = fixture.authService.login(
                TestDatabase.RESPONSABLE_IDENTIFIANT,
                TestDatabase.RESPONSABLE_MOT_DE_PASSE.toCharArray(),
                Role.RESPONSABLE);

        assertAll(
                () -> assertEquals(TestDatabase.RESPONSABLE_IDENTIFIANT, session.identifiant()),
                () -> assertEquals(Role.RESPONSABLE, session.role()),
                () -> assertEquals(TestDatabase.firstFermeId(), session.idFerme()),
                () -> assertTrue(fixture.sessionManager.isAuthenticated()),
                () -> assertTrue(session.toString().indexOf("pbkdf2") < 0)
        );
    }

    @Test
    @DisplayName("RH et Comptable se connectent chacun sur leur espace")
    void should_open_session_when_rh_or_comptable_credentials_are_valid() throws Exception {
        UserSession rh = fixture.authService.login(
                TestDatabase.RH_IDENTIFIANT,
                TestDatabase.RH_MOT_DE_PASSE.toCharArray(),
                Role.RH);
        fixture.authService.logout();

        UserSession comptable = fixture.authService.login(
                TestDatabase.COMPTABLE_IDENTIFIANT,
                TestDatabase.COMPTABLE_MOT_DE_PASSE.toCharArray(),
                Role.COMPTABLE);

        assertAll(
                () -> assertEquals(Role.RH, rh.role()),
                () -> assertNull(rh.idFerme()),
                () -> assertEquals(Role.COMPTABLE, comptable.role()),
                () -> assertNull(comptable.idFerme())
        );
    }

    @Test
    @DisplayName("L'Administrateur se connecte avec mot de passe et code alphanumérique")
    void should_open_session_when_admin_password_and_code_are_valid() throws Exception {
        UserSession session = fixture.authService.loginAdmin(
                TestDatabase.ADMIN_IDENTIFIANT,
                TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                TestDatabase.ADMIN_CODE.toCharArray());

        assertAll(
                () -> assertEquals(Role.ADMINISTRATEUR, session.role()),
                () -> assertEquals(TestDatabase.ADMIN_IDENTIFIANT, session.identifiant()),
                () -> assertTrue(fixture.sessionManager.isAuthenticated())
        );
    }

    @Test
    @DisplayName("Un code Admin absent est refusé avant toute vérification d'identité")
    void should_reject_admin_login_when_code_is_missing() {
        assertAll(
                () -> assertThrows(BusinessException.class, () -> fixture.authService.loginAdmin(
                        TestDatabase.ADMIN_IDENTIFIANT,
                        TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                        new char[0])),
                () -> assertThrows(BusinessException.class, () -> fixture.authService.loginAdmin(
                        TestDatabase.ADMIN_IDENTIFIANT,
                        TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                        null)),
                () -> assertFalse(fixture.sessionManager.isAuthenticated())
        );
    }

    @Test
    @DisplayName("Un code Admin incorrect est refusé avec le message générique")
    void should_reject_admin_login_when_code_is_wrong() throws Exception {
        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> fixture.authService.loginAdmin(
                        TestDatabase.ADMIN_IDENTIFIANT,
                        TestDatabase.ADMIN_MOT_DE_PASSE.toCharArray(),
                        "WRONG999".toCharArray()));

        assertAll(
                () -> assertEquals(com.orangia.service.AuthService.MSG_IDENTIFIANTS_INCORRECTS,
                        stripAccents(ex.getMessage())),
                () -> assertFalse(fixture.sessionManager.isAuthenticated()),
                () -> assertTrue(journalSecurite().stream().anyMatch(j ->
                        "CONNEXION_ADMIN_ECHOUEE".equals(j.getAction())
                                && "ECHEC".equals(j.getResultat())))
        );
    }

    @Test
    @DisplayName("Un mot de passe incorrect renvoie un message générique et journalise l'échec")
    void should_reject_login_with_generic_message_when_password_is_wrong() throws Exception {
        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> fixture.authService.login(
                        TestDatabase.RH_IDENTIFIANT,
                        "MauvaisPass1!".toCharArray(),
                        Role.RH));

        JournalAction echec = journalSecurite().stream()
                .filter(j -> "CONNEXION_ECHOUEE".equals(j.getAction()))
                .findFirst()
                .orElseThrow();

        assertAll(
                () -> assertEquals(stripAccents(com.orangia.service.AuthService.MSG_IDENTIFIANTS_INCORRECTS),
                        stripAccents(ex.getMessage())),
                () -> assertEquals(TestDatabase.RH_IDENTIFIANT, echec.getIdentifiantTente()),
                () -> assertEquals("MOT_DE_PASSE_INCORRECT", echec.getMotif()),
                () -> assertEquals("ECHEC", echec.getResultat()),
                () -> assertNotNull(echec.getDateAction()),
                () -> assertFalse(String.valueOf(echec.getDescription()).contains("MauvaisPass1!")),
                () -> assertFalse(String.valueOf(echec.getAnciennesValeurs()).contains("MauvaisPass1!"))
        );
    }

    @Test
    @DisplayName("Un identifiant inconnu ne révèle pas son absence")
    void should_return_same_generic_message_when_identifier_is_unknown() throws Exception {
        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> fixture.authService.login(
                        "fantome.sprint4", "MotDePasse1!".toCharArray(), Role.RH));

        JournalAction echec = journalSecurite().stream()
                .filter(j -> "CONNEXION_ECHOUEE".equals(j.getAction()))
                .findFirst()
                .orElseThrow();

        assertAll(
                () -> assertEquals(stripAccents(com.orangia.service.AuthService.MSG_IDENTIFIANTS_INCORRECTS),
                        stripAccents(ex.getMessage())),
                () -> assertNull(echec.getUtilisateur()),
                () -> assertEquals("fantome.sprint4", echec.getIdentifiantTente()),
                () -> assertEquals("IDENTIFIANT_INCONNU", echec.getMotif())
        );
    }

    @Test
    @DisplayName("Un compte désactivé est refusé et l'échec est journalisé")
    void should_reject_login_when_account_is_disabled() throws Exception {
        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> fixture.authService.login(
                        TestDatabase.DESACTIVE_IDENTIFIANT,
                        TestDatabase.DESACTIVE_MOT_DE_PASSE.toCharArray(),
                        Role.RH));

        JournalAction echec = journalSecurite().stream()
                .filter(j -> "CONNEXION_REFUSEE_STATUT".equals(j.getAction()))
                .findFirst()
                .orElseThrow();

        assertAll(
                () -> assertTrue(stripAccents(ex.getMessage()).toLowerCase().contains("desactive")),
                () -> assertEquals("DESACTIVE", echec.getMotif()),
                () -> assertEquals(TestDatabase.DESACTIVE_IDENTIFIANT, echec.getIdentifiantTente()),
                () -> assertNull(ex.getCause())
        );
    }

    @Test
    @DisplayName("Un compte présenté sur le mauvais espace est refusé")
    void should_reject_login_when_selected_space_does_not_match_role() throws Exception {
        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> fixture.authService.login(
                        TestDatabase.RH_IDENTIFIANT,
                        TestDatabase.RH_MOT_DE_PASSE.toCharArray(),
                        Role.COMPTABLE));

        assertAll(
                () -> assertEquals(stripAccents(com.orangia.service.AuthService.MSG_MAUVAIS_ESPACE),
                        stripAccents(ex.getMessage())),
                () -> assertFalse(fixture.sessionManager.isAuthenticated()),
                () -> assertTrue(journalSecurite().stream().anyMatch(j ->
                        "ACCES_ESPACE_NON_AUTORISE".equals(j.getAction())
                                && "MAUVAIS_ESPACE".equals(j.getMotif())))
        );
    }

    @Test
    @DisplayName("Le logout détruit la session et journalise la déconnexion")
    void should_invalidate_session_and_journal_when_logging_out() throws Exception {
        UserSession session = fixture.authService.login(
                TestDatabase.RH_IDENTIFIANT,
                TestDatabase.RH_MOT_DE_PASSE.toCharArray(),
                Role.RH);

        fixture.authService.logout();

        JournalAction deconnexion = journalSecurite().stream()
                .filter(j -> "DECONNEXION".equals(j.getAction()))
                .findFirst()
                .orElseThrow();

        assertAll(
                () -> assertFalse(fixture.sessionManager.isAuthenticated()),
                () -> assertTrue(fixture.authService.getSessionCourante().isEmpty()),
                () -> assertEquals(session.idUtilisateur(), deconnexion.getUtilisateur().getIdUtilisateur()),
                () -> assertEquals("SUCCES", deconnexion.getResultat())
        );
    }

    @Test
    @DisplayName("La base ne contient jamais mot de passe ni code Admin en clair")
    void should_store_only_hashes_in_database() throws Exception {
        Utilisateur admin = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT);
        Utilisateur rh = TestDatabase.findUser(TestDatabase.RH_IDENTIFIANT);

        assertAll(
                () -> assertNotEquals(TestDatabase.ADMIN_MOT_DE_PASSE, admin.getMotDePasseHash()),
                () -> assertFalse(admin.getMotDePasseHash().contains(TestDatabase.ADMIN_MOT_DE_PASSE)),
                () -> assertNotEquals(TestDatabase.ADMIN_CODE, admin.getCodeAccesHash()),
                () -> assertFalse(admin.getCodeAccesHash().contains(TestDatabase.ADMIN_CODE)),
                () -> assertTrue(admin.getMotDePasseHash().startsWith("pbkdf2_sha256$v1$")),
                () -> assertTrue(admin.getCodeAccesHash().startsWith("orangia_admin_code$v1$")),
                () -> assertNotEquals(TestDatabase.RH_MOT_DE_PASSE, rh.getMotDePasseHash()),
                () -> assertFalse(rh.getMotDePasseHash().contains(TestDatabase.RH_MOT_DE_PASSE)),
                () -> assertNull(rh.getCodeAccesHash())
        );
    }

    @Test
    @DisplayName("Le login met à jour la date de dernière connexion en base")
    void should_update_last_login_when_authentication_succeeds() throws Exception {
        fixture.authService.login(
                TestDatabase.RH_IDENTIFIANT,
                TestDatabase.RH_MOT_DE_PASSE.toCharArray(),
                Role.RH);

        Utilisateur relu = TestDatabase.findUser(TestDatabase.RH_IDENTIFIANT);
        assertNotNull(relu);
        assertTrue(fixture.utilisateurDAO.findById(relu.getIdUtilisateur()).orElseThrow()
                .getDerniereConnexion() != null);
    }

    private static String stripAccents(String value) {
        return value == null ? null : java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
    }
}
