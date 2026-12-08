package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.JournalAction;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UtilisateurServiceTest {

    private UtilisateurDAO utilisateurDAO;
    private JournalActionDAO journalDAO;
    private Connection connection;
    private SessionManager sessionManager;
    private UtilisateurService service;
    private PasswordHasher passwordHasher;
    private AdminCodeHasher adminCodeHasher;
    private Utilisateur admin;

    @BeforeEach
    void setUp() {
        utilisateurDAO = mock(UtilisateurDAO.class);
        journalDAO = mock(JournalActionDAO.class);
        connection = mock(Connection.class);
        sessionManager = new SessionManager();
        passwordHasher = new PasswordHasher(new SecureRandom(), 10_000);
        adminCodeHasher = new AdminCodeHasher(new SecureRandom(), 10_000);

        AuthorizationService authorization = new AuthorizationService(sessionManager);
        JournalActionService journalService = new JournalActionService(journalDAO);
        TransactionManager transactionManager = new TransactionManager(() -> connection);

        service = new UtilisateurService(
                utilisateurDAO, passwordHasher, adminCodeHasher,
                authorization, journalService, transactionManager);

        admin = user(1L, "admin.test", Role.ADMINISTRATEUR, null, "ACTIF",
                passwordHasher.hash("AdminPass1!".toCharArray()),
                adminCodeHasher.hash("ADM12345".toCharArray()));
        sessionManager.openSession(admin, OffsetDateTime.now());
    }

    private static Utilisateur user(
            Long id, String identifiant, Role role, Long idFerme, String statut,
            String passwordHash, String codeHash) {
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(id);
        u.setIdentifiant(identifiant);
        u.setRole(role);
        u.setIdFerme(idFerme);
        u.setStatut(statut);
        u.setNom("Nom");
        u.setPrenom("Prenom");
        u.setMotDePasseHash(passwordHash);
        u.setCodeAccesHash(codeHash);
        return u;
    }

    @Test
    @DisplayName("L'Administrateur crée un compte : mot de passe haché, aucun code pour un non-Admin")
    void should_create_account_with_hashed_password_when_admin() throws SQLException {
        when(utilisateurDAO.findByIdentifiant("resp.test")).thenReturn(Optional.empty());
        when(utilisateurDAO.findResponsableActifByFermeId(5L)).thenReturn(Optional.empty());
        when(utilisateurDAO.save(any(Utilisateur.class), same(connection))).thenAnswer(invocation -> {
            Utilisateur u = invocation.getArgument(0);
            u.setIdUtilisateur(50L);
            return u;
        });

        ProfilUtilisateur profil = service.creerCompte(
                "resp.test", "NouveauPass1!".toCharArray(), null, Role.RESPONSABLE, 5L,
                "Bennani", "Omar", "0600000001", "omar@orangia.test");

        ArgumentCaptor<Utilisateur> captor = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurDAO).save(captor.capture(), same(connection));
        Utilisateur enregistre = captor.getValue();

        assertAll(
                () -> assertEquals(50L, profil.idUtilisateur()),
                () -> assertEquals(Role.RESPONSABLE, profil.role()),
                () -> assertEquals(5L, profil.idFerme()),
                () -> assertEquals("ACTIF", profil.statut()),
                () -> assertNull(enregistre.getCodeAccesHash()),
                () -> assertFalse(enregistre.getMotDePasseHash().contains("NouveauPass1!")),
                () -> assertTrue(passwordHasher.verify(
                        "NouveauPass1!".toCharArray(), enregistre.getMotDePasseHash()))
        );
        verify(journalDAO).save(
                org.mockito.ArgumentMatchers.argThat(j ->
                        j != null && "CREATION_UTILISATEUR".equals(j.getAction())),
                same(connection));
    }

    @Test
    @DisplayName("Un non-Administrateur ne peut pas créer de compte")
    void should_deny_account_creation_when_caller_is_not_admin() {
        sessionManager.openSession(
                user(2L, "rh.test", Role.RH, null, "ACTIF", "hash", null),
                OffsetDateTime.now());

        assertThrows(AuthorizationException.class, () -> service.creerCompte(
                "x.test", "NouveauPass1!".toCharArray(), null, Role.RH, null,
                "Nom", "Prenom", null, null));
    }

    @Test
    @DisplayName("La réinitialisation du mot de passe accepte le nouveau et refuse l'ancien")
    void should_reset_password_and_refuse_old_one_when_admin_resets() throws SQLException {
        String ancienHash = passwordHasher.hash("AncienPass1!".toCharArray());
        Utilisateur cible = user(60L, "rh.cible", Role.RH, null, "ACTIF", ancienHash, null);
        when(utilisateurDAO.findById(60L)).thenReturn(Optional.of(cible));

        service.reinitialiserMotDePasse(60L, "NouveauPass2!".toCharArray(), "Rotation");

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(utilisateurDAO).updatePasswordHash(eq(60L), hashCaptor.capture(), same(connection));
        String nouveauHash = hashCaptor.getValue();

        assertAll(
                () -> assertNotEquals(ancienHash, nouveauHash),
                () -> assertTrue(passwordHasher.verify(
                        "NouveauPass2!".toCharArray(), nouveauHash)),
                () -> assertFalse(passwordHasher.verify(
                        "AncienPass1!".toCharArray(), nouveauHash)),
                () -> assertFalse(nouveauHash.contains("NouveauPass2!"))
        );
        verify(journalDAO).save(
                org.mockito.ArgumentMatchers.argThat(j ->
                        j != null && "REINITIALISATION_MOT_DE_PASSE".equals(j.getAction())
                                && "ECHEC".equals(j.getResultat()) == false),
                same(connection));
    }

    @Test
    @DisplayName("Le code Admin est réinitialisé, haché et jamais journalisé en clair")
    void should_reset_admin_code_without_storing_plaintext_when_admin_resets() throws SQLException {
        Utilisateur cible = user(70L, "admin.cible", Role.ADMINISTRATEUR, null, "ACTIF",
                passwordHasher.hash("AdminPass1!".toCharArray()),
                adminCodeHasher.hash("OLDCODE1".toCharArray()));
        when(utilisateurDAO.findById(70L)).thenReturn(Optional.of(cible));

        service.reinitialiserCodeAdmin(70L, "NEWCODE2".toCharArray(), "Rotation annuelle");

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(utilisateurDAO).updateCodeAccesHash(eq(70L), hashCaptor.capture(), same(connection));
        String nouveauHash = hashCaptor.getValue();

        ArgumentCaptor<JournalAction> journalCaptor = ArgumentCaptor.forClass(JournalAction.class);
        verify(journalDAO).save(journalCaptor.capture(), same(connection));

        assertAll(
                () -> assertTrue(adminCodeHasher.verify("NEWCODE2".toCharArray(), nouveauHash)),
                () -> assertFalse(adminCodeHasher.verify("OLDCODE1".toCharArray(), nouveauHash)),
                () -> assertFalse(nouveauHash.contains("NEWCODE2")),
                () -> assertEquals("REINITIALISATION_CODE_ADMIN", journalCaptor.getValue().getAction()),
                () -> assertFalse(String.valueOf(journalCaptor.getValue().getDescription()).contains("NEWCODE2")),
                () -> assertFalse(String.valueOf(journalCaptor.getValue().getMotif()).contains("NEWCODE2"))
        );
    }

    @Test
    @DisplayName("Le code Admin est refusé pour un compte non-Administrateur")
    void should_refuse_admin_code_reset_when_target_is_not_admin() throws SQLException {
        when(utilisateurDAO.findById(71L)).thenReturn(Optional.of(
                user(71L, "rh.cible", Role.RH, null, "ACTIF", "hash", null)));

        assertThrows(BusinessException.class,
                () -> service.reinitialiserCodeAdmin(71L, "NEWCODE2".toCharArray(), "test"));
        verify(utilisateurDAO, never()).updateCodeAccesHash(anyLong(), anyString(), same(connection));
    }

    @Test
    @DisplayName("Une promotion en Administrateur exige un code, une rétrogradation l'efface")
    void should_require_code_for_promotion_and_clear_it_on_demotion() throws SQLException {
        Utilisateur cible = user(80L, "rh.promu", Role.RH, null, "ACTIF", "hash", null);
        when(utilisateurDAO.findById(80L)).thenReturn(Optional.of(cible));

        assertThrows(BusinessException.class, () -> service.modifierCompte(
                80L, Role.ADMINISTRATEUR, null, "Nom", "Prenom", null, null));

        ProfilUtilisateur promu = service.modifierCompte(
                80L, Role.ADMINISTRATEUR, null, "Nom", "Prenom", null, null,
                "ADMCODE1".toCharArray());
        assertEquals(Role.ADMINISTRATEUR, promu.role());
        assertNotNull(cible.getCodeAccesHash());
        assertTrue(adminCodeHasher.verify("ADMCODE1".toCharArray(), cible.getCodeAccesHash()));

        ProfilUtilisateur retrograde = service.modifierCompte(
                80L, Role.RH, null, "Nom", "Prenom", null, null);
        assertEquals(Role.RH, retrograde.role());
        assertNull(cible.getCodeAccesHash());
        verify(utilisateurDAO, org.mockito.Mockito.times(2)).update(cible, connection);
    }

    @Test
    @DisplayName("Un Administrateur ne peut pas désactiver son propre compte")
    void should_refuse_self_deactivation_when_target_is_current_admin() throws SQLException {
        when(utilisateurDAO.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(BusinessException.class,
                () -> service.desactiverCompte(1L, "test"));
        verify(utilisateurDAO, never()).updateStatut(anyLong(), anyString(), same(connection));
    }

    @Test
    @DisplayName("Le profil consulté ne contient jamais de hash ni de code")
    void should_expose_profile_without_secrets_when_consulting() throws SQLException {
        Utilisateur cible = user(90L, "comp.test", Role.COMPTABLE, null, "ACTIF",
                passwordHasher.hash("Pass1234!".toCharArray()), null);
        when(utilisateurDAO.findById(90L)).thenReturn(Optional.of(cible));

        ProfilUtilisateur profil = service.consulterProfil(90L);

        assertAll(
                () -> assertEquals("comp.test", profil.identifiant()),
                () -> assertFalse(profil.toString().contains("pbkdf2")),
                () -> assertFalse(profil.toString().contains("orangia_admin_code"))
        );
        for (var component : ProfilUtilisateur.class.getRecordComponents()) {
            String nom = component.getName().toLowerCase();
            assertFalse(nom.contains("hash") || nom.contains("code"),
                    "Le profil ne doit pas exposer : " + component.getName());
        }
    }

    @Test
    @DisplayName("Un utilisateur ne peut consulter que son propre profil")
    void should_deny_other_profile_when_caller_is_not_admin() throws SQLException {
        Utilisateur rh = user(91L, "rh.autre", Role.RH, null, "ACTIF", "hash", null);
        sessionManager.openSession(rh, OffsetDateTime.now());

        assertThrows(AuthorizationException.class, () -> service.consulterProfil(92L));
        verify(utilisateurDAO, never()).findById(92L);
    }

    @Test
    @DisplayName("La liste des comptes est réservée à l'Administrateur et sans hashes")
    void should_list_profiles_without_hashes_when_admin() throws SQLException {
        when(utilisateurDAO.findAll()).thenReturn(List.of(
                user(1L, "a", Role.ADMINISTRATEUR, null, "ACTIF", "hashA", "codeA"),
                user(2L, "b", Role.RH, null, "ACTIF", "hashB", null)));

        List<ProfilUtilisateur> profils = service.listerUtilisateurs();

        assertAll(
                () -> assertEquals(2, profils.size()),
                () -> assertTrue(profils.stream().noneMatch(p -> p.toString().contains("hashA"))),
                () -> assertTrue(profils.stream().noneMatch(p -> p.toString().contains("codeA")))
        );
    }

    @Test
    @DisplayName("Un Responsable doit être associé à une ferme valide")
    void should_refuse_responsable_creation_without_farm() {
        sessionManager.openSession(admin, OffsetDateTime.now());

        assertThrows(BusinessException.class, () -> service.creerCompte(
                "resp.sansferme", "NouveauPass1!".toCharArray(), null, Role.RESPONSABLE, null,
                "Nom", "Prenom", null, null));
    }

    @Test
    @DisplayName("Une ferme déjà pilotée par un autre Responsable actif est refusée")
    void should_refuse_farm_already_managed_by_another_responsable() throws SQLException {
        when(utilisateurDAO.findByIdentifiant("resp.concurrent")).thenReturn(Optional.empty());
        when(utilisateurDAO.findResponsableActifByFermeId(5L)).thenReturn(Optional.of(
                user(99L, "resp.existant", Role.RESPONSABLE, 5L, "ACTIF", "hash", null)));

        assertThrows(BusinessException.class, () -> service.creerCompte(
                "resp.concurrent", "NouveauPass1!".toCharArray(), null, Role.RESPONSABLE, 5L,
                "Nom", "Prenom", null, null));
    }

    @Test
    @DisplayName("Le premier Administrateur est créé ACTIF avec mot de passe et code hachés")
    void should_create_first_admin_with_hashed_secrets() throws SQLException {
        when(utilisateurDAO.existsByRole(Role.ADMINISTRATEUR)).thenReturn(false);
        when(utilisateurDAO.existsByRole(eq(Role.ADMINISTRATEUR), same(connection))).thenReturn(false);
        when(utilisateurDAO.save(any(Utilisateur.class), same(connection))).thenAnswer(invocation -> {
            Utilisateur u = invocation.getArgument(0);
            u.setIdUtilisateur(50L);
            return u;
        });

        char[] motDePasse = "AdminPass1!".toCharArray();
        char[] codeAdmin = "ADMCODE1".toCharArray();

        ProfilUtilisateur profil = service.creerPremierAdministrateur(
                "admin.unique", motDePasse, motDePasse.clone(),
                codeAdmin, codeAdmin.clone(),
                "Admin", "Unique", "admin@orangia.test");

        ArgumentCaptor<Utilisateur> captor = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurDAO).save(captor.capture(), same(connection));
        Utilisateur enregistre = captor.getValue();

        assertAll(
                () -> assertEquals(50L, profil.idUtilisateur()),
                () -> assertEquals(Role.ADMINISTRATEUR, profil.role()),
                () -> assertNull(profil.idFerme()),
                () -> assertEquals("ACTIF", profil.statut()),
                () -> assertNotNull(enregistre.getMotDePasseHash()),
                () -> assertNotNull(enregistre.getCodeAccesHash()),
                () -> assertFalse(enregistre.getMotDePasseHash().contains("AdminPass1!")),
                () -> assertFalse(enregistre.getCodeAccesHash().contains("ADMCODE1")),
                () -> assertTrue(passwordHasher.verify(
                        "AdminPass1!".toCharArray(), enregistre.getMotDePasseHash())),
                () -> assertTrue(adminCodeHasher.verify(
                        "ADMCODE1".toCharArray(), enregistre.getCodeAccesHash()))
        );
        verify(journalDAO).save(
                org.mockito.ArgumentMatchers.argThat(j -> j != null
                        && "CREATION_ADMINISTRATEUR_INITIAL".equals(j.getAction())),
                same(connection));
    }

    @Test
    @DisplayName("Un second Administrateur est refusé sans écriture en base")
    void should_refuse_second_admin_when_one_exists() throws SQLException {
        when(utilisateurDAO.existsByRole(Role.ADMINISTRATEUR)).thenReturn(true);

        char[] motDePasse = "AdminPass1!".toCharArray();
        char[] codeAdmin = "ADMCODE1".toCharArray();

        assertThrows(BusinessException.class, () -> service.creerPremierAdministrateur(
                "admin.second", motDePasse, motDePasse.clone(),
                codeAdmin, codeAdmin.clone(),
                "Admin", "Second", null));

        verify(utilisateurDAO, never()).save(any(Utilisateur.class), same(connection));
    }

    @Test
    @DisplayName("Une confirmation de mot de passe différente est refusée")
    void should_refuse_first_admin_when_password_confirmation_differs() {
        char[] motDePasse = "AdminPass1!".toCharArray();
        char[] codeAdmin = "ADMCODE1".toCharArray();

        assertThrows(BusinessException.class, () -> service.creerPremierAdministrateur(
                "admin.mismatch", motDePasse, "AutrePass2!".toCharArray(),
                codeAdmin, codeAdmin.clone(),
                "Admin", "Mismatch", null));
    }
}
