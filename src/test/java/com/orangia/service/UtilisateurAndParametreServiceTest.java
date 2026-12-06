package com.orangia.service;

import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.service.TestFakes.FakeJournalActionDAO;
import com.orangia.service.TestFakes.FakeParametreSystemeDAO;
import com.orangia.service.TestFakes.FakeUtilisateurDAO;
import com.orangia.service.UtilisateurService.ProfilUtilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UtilisateurAndParametreServiceTest {

    private FakeUtilisateurDAO utilisateurDAO;
    private FakeParametreSystemeDAO parametreDAO;
    private FakeJournalActionDAO journalDAO;
    private SessionManager sessionManager;
    private PasswordHasher passwordHasher;
    private AdminCodeHasher adminCodeHasher;
    private UtilisateurService utilisateurService;
    private ParametreSystemeService parametreService;

    @BeforeEach
    void setUp() {
        utilisateurDAO = new FakeUtilisateurDAO();
        parametreDAO = new FakeParametreSystemeDAO();
        journalDAO = new FakeJournalActionDAO();
        sessionManager = new SessionManager();
        AuthorizationService authz = new AuthorizationService(sessionManager);
        JournalActionService journalService = new JournalActionService(journalDAO);
        passwordHasher = new PasswordHasher(new SecureRandom(), 10_000);
        adminCodeHasher = new AdminCodeHasher(new SecureRandom(), 10_000);

        utilisateurService = new UtilisateurService(
                utilisateurDAO, passwordHasher, adminCodeHasher, authz, journalService,
                TestFakes.noOpTransactionManager());
        parametreService = new ParametreSystemeService(
                parametreDAO, authz, journalService, TestFakes.noOpTransactionManager());

        Utilisateur admin = new Utilisateur();
        admin.setIdentifiant("admin");
        admin.setRole(Role.ADMINISTRATEUR);
        admin.setMotDePasseHash(passwordHasher.hash("AdminPass1!".toCharArray()));
        admin.setCodeAccesHash(adminCodeHasher.hash("ADM12345".toCharArray()));
        admin.setNom("El");
        admin.setPrenom("Admin");
        admin.setStatut("ACTIF");
        utilisateurDAO.save(admin);

        sessionManager.openSession(admin, OffsetDateTime.now());
    }

    @Test
    void adminCanCreateAccountsResetSecretsAndProfileExcludesHashes() {
        ProfilUtilisateur resp = utilisateurService.creerCompte(
                "resp.agadir",
                "Secret123!".toCharArray(),
                null,
                Role.RESPONSABLE,
                1L,
                "Bennani",
                "Omar",
                "0600000001",
                "omar@orangia.ma"
        );
        assertEquals(Role.RESPONSABLE, resp.role());
        assertEquals(1L, resp.idFerme());
        assertFalse(resp.toString().contains("pbkdf2"));

        utilisateurService.reinitialiserMotDePasse(resp.idUtilisateur(), "NewPass99!".toCharArray(), "Oubli");
        Utilisateur stored = utilisateurDAO.findById(resp.idUtilisateur()).orElseThrow();
        assertTrue(passwordHasher.verify("NewPass99!".toCharArray(), stored.getMotDePasseHash()));
        assertTrue(journalDAO.entries.stream()
                .anyMatch(j -> "REINITIALISATION_MOT_DE_PASSE".equals(j.getAction())));

        // Modification & réaffectation de ferme par Admin
        ProfilUtilisateur modifie = utilisateurService.modifierCompte(
                resp.idUtilisateur(), Role.RESPONSABLE, 1L,
                "Bennani", "Omar-Ali", "0600000002", "omar2@orangia.ma");
        assertEquals("Omar-Ali", modifie.prenom());

        utilisateurService.assignerFerme(resp.idUtilisateur(), 2L);
        assertEquals(2L, utilisateurService.consulterProfil(resp.idUtilisateur()).idFerme());

        // Seul un Admin peut gérer les comptes
        sessionManager.openSession(stored, OffsetDateTime.now());
        assertThrows(AuthorizationException.class, () -> utilisateurService.listerUtilisateurs());
        assertDoesNotThrow(() -> utilisateurService.consulterMonProfil());
    }

    @Test
    void adminCanResetAdminCodeAndJournalizeWithoutExposingIt() {
        Utilisateur admin = utilisateurDAO.findByIdentifiant("admin").orElseThrow();

        utilisateurService.reinitialiserCodeAdmin(
                admin.getIdUtilisateur(), "NEWCODE2".toCharArray(), "Rotation du code");

        Utilisateur apres = utilisateurDAO.findById(admin.getIdUtilisateur()).orElseThrow();
        assertTrue(adminCodeHasher.verify("NEWCODE2".toCharArray(), apres.getCodeAccesHash()));
        assertFalse(apres.getCodeAccesHash().contains("NEWCODE2"));
        assertTrue(journalDAO.entries.stream()
                .anyMatch(j -> "REINITIALISATION_CODE_ADMIN".equals(j.getAction())));
        assertTrue(journalDAO.entries.stream()
                .noneMatch(j -> j.getDescription() != null
                        && j.getDescription().contains("NEWCODE2")));
    }

    @Test
    void rolePromotionRequiresCodeAndDemotionClearsAdminCodeHash() {
        ProfilUtilisateur rh = utilisateurService.creerCompte(
                "rh.test", "Secret123!".toCharArray(), null, Role.RH, null,
                "Idrissi", "Sara", null, "sara@orangia.ma");

        // Promotion refusée sans code alphanumérique.
        assertThrows(BusinessException.class, () -> utilisateurService.modifierCompte(
                rh.idUtilisateur(), Role.ADMINISTRATEUR, null,
                "Idrissi", "Sara", null, "sara@orangia.ma"));

        // Promotion réussie avec un code, hash persisté et vérifiable.
        ProfilUtilisateur promu = utilisateurService.modifierCompte(
                rh.idUtilisateur(), Role.ADMINISTRATEUR, null,
                "Idrissi", "Sara", null, "sara@orangia.ma", "ADMCODE1".toCharArray());
        assertEquals(Role.ADMINISTRATEUR, promu.role());
        Utilisateur apresPromotion = utilisateurDAO.findById(promu.idUtilisateur()).orElseThrow();
        assertNotNull(apresPromotion.getCodeAccesHash());
        assertTrue(adminCodeHasher.verify("ADMCODE1".toCharArray(), apresPromotion.getCodeAccesHash()));

        // Rétrogradation : le hash du code doit être effacé pour respecter la contrainte SQL.
        ProfilUtilisateur retrograde = utilisateurService.modifierCompte(
                rh.idUtilisateur(), Role.RH, null,
                "Idrissi", "Sara", null, "sara@orangia.ma");
        assertEquals(Role.RH, retrograde.role());
        Utilisateur apresRetrogradation = utilisateurDAO.findById(retrograde.idUtilisateur()).orElseThrow();
        assertNull(apresRetrogradation.getCodeAccesHash());
    }

    @Test
    void passwordResetShouldChangeOnlyPasswordHash() {
        ProfilUtilisateur cible = utilisateurService.creerCompte(
                "comp.test", "AncienPass1!".toCharArray(), null, Role.COMPTABLE, null,
                "Alaoui", "Nadia", null, "nadia@orangia.ma");
        Utilisateur avant = utilisateurDAO.findById(cible.idUtilisateur()).orElseThrow();
        String hashAvant = avant.getMotDePasseHash();

        utilisateurService.reinitialiserMotDePasse(
                cible.idUtilisateur(), "NouveauPass2!".toCharArray(), "Test reset");

        Utilisateur apres = utilisateurDAO.findById(cible.idUtilisateur()).orElseThrow();
        assertNotEquals(hashAvant, apres.getMotDePasseHash());
        assertTrue(passwordHasher.verify("NouveauPass2!".toCharArray(), apres.getMotDePasseHash()));
        assertEquals(Role.COMPTABLE, apres.getRole());
        assertEquals("ACTIF", apres.getStatut());
        assertNull(apres.getCodeAccesHash());
    }

    @Test
    void profileViewShouldNotExposeHashFields() {
        for (var component : ProfilUtilisateur.class.getRecordComponents()) {
            assertFalse(component.getName().toLowerCase().contains("hash"),
                    "Le profil ne doit jamais exposer un hash : " + component.getName());
        }
    }

    @Test
    void parametreSystemeShouldValidateAndAuditUpdates() {
        parametreService.updateHorairesTravail(LocalTime.of(7, 30), LocalTime.of(14, 30));
        parametreService.updateJoursRepos(EnumSet.of(DayOfWeek.SUNDAY, DayOfWeek.FRIDAY));
        parametreService.updatePrimeCabran(new BigDecimal("950.50"), 2);

        ParametresTravailSnapshot snap = parametreService.getParametresTravailSnapshot();
        assertEquals(LocalTime.of(7, 30), snap.heureDebutTravail());
        assertEquals(LocalTime.of(14, 30), snap.heureFinTravail());
        assertEquals(Set.of(DayOfWeek.FRIDAY, DayOfWeek.SUNDAY), snap.joursRepos());
        assertEquals(0, new BigDecimal("950.50").compareTo(snap.primeCabran()));
        assertEquals(2, snap.nombreAbsencesMaxPrimeCabran());

        assertThrows(BusinessException.class,
                () -> parametreService.updateHorairesTravail(LocalTime.of(18, 0), LocalTime.of(8, 0)));
        assertThrows(BusinessException.class,
                () -> parametreService.updatePrimeCabran(new BigDecimal("-1"), 2));

        // Non-Admin refusé en écriture, autorisé en lecture typée
        Utilisateur rh = new Utilisateur();
        rh.setIdUtilisateur(99L);
        rh.setIdentifiant("rh");
        rh.setRole(Role.RH);
        rh.setStatut("ACTIF");
        sessionManager.openSession(rh, OffsetDateTime.now());

        assertEquals(LocalTime.of(7, 30), parametreService.getHeureDebutTravail());
        assertThrows(AuthorizationException.class,
                () -> parametreService.updatePrimeCabran(new BigDecimal("500"), 1));
    }
}
