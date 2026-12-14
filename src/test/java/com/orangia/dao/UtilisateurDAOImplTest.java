package com.orangia.dao;

import com.orangia.TestDatabase;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests JDBC réels de {@link UtilisateurDAOImpl} sur une base locale jetable {@code orangia_test_disposable*}.
 *
 * <p>Chaque test commence par vérifier que le schéma attendu par {@code src/main}
 * existe. Si une table ou colonne manque, le test est ignoré et le rapport liste
 * les objets manquants : aucune table n'est créée par les tests.</p>
 */
class UtilisateurDAOImplTest {

    private UtilisateurDAOImpl dao;

    @BeforeEach
    void setUp() {
        TestDatabase.assumeSchemaReady();
        TestDatabase.reset();
        dao = new UtilisateurDAOImpl();
    }

    private static Utilisateur nouvelUtilisateur(
            String identifiant, Role role, Long idFerme, String statut) {
        Utilisateur u = new Utilisateur();
        u.setIdentifiant(identifiant);
        u.setMotDePasseHash("pbkdf2_sha256$v1$10000$c2Vs$dGVzdA==");
        u.setCodeAccesHash(null);
        u.setRole(role);
        u.setIdFerme(idFerme);
        u.setNom("Test");
        u.setPrenom("Dao");
        u.setTelephone("0600000000");
        u.setEmail(identifiant + "@orangia.test");
        u.setStatut(statut);
        return u;
    }

    @Test
    @DisplayName("save puis findByIdentifiant restituent le compte et son rôle")
    void should_persist_and_reload_user_when_saving() throws SQLException {
        Utilisateur sauvegarde = dao.save(nouvelUtilisateur("rh.dao", Role.RH, null, "ACTIF"));

        assertNotNull(sauvegarde.getIdUtilisateur());
        assertNotNull(sauvegarde.getDateCreation());

        Optional<Utilisateur> relu = dao.findByIdentifiant("rh.dao");

        assertTrue(relu.isPresent());
        assertAll(
                () -> assertEquals("rh.dao", relu.get().getIdentifiant()),
                () -> assertEquals(Role.RH, relu.get().getRole()),
                () -> assertNull(relu.get().getIdFerme()),
                () -> assertEquals("ACTIF", relu.get().getStatut()),
                () -> assertEquals(sauvegarde.getIdUtilisateur(), relu.get().getIdUtilisateur())
        );
    }

    @Test
    @DisplayName("findById et findAll retrouvent les comptes seedés")
    void should_find_by_id_and_all_when_users_exist() throws SQLException {
        Utilisateur admin = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT);

        assertAll(
                () -> assertTrue(dao.findById(admin.getIdUtilisateur()).isPresent()),
                () -> assertTrue(dao.findById(-1L).isEmpty()),
                () -> assertTrue(dao.findByIdentifiant("inconnu.dao").isEmpty()),
                () -> assertEquals(5, dao.findAll().size())
        );
    }

    @Test
    @DisplayName("findResponsableActifByFermeId ne retourne que le Responsable actif de la ferme")
    void should_find_active_responsable_by_farm() throws SQLException {
        long idFerme = TestDatabase.firstFermeId();

        Optional<Utilisateur> responsable = dao.findResponsableActifByFermeId(idFerme);

        assertTrue(responsable.isPresent());
        assertAll(
                () -> assertEquals(TestDatabase.RESPONSABLE_IDENTIFIANT, responsable.get().getIdentifiant()),
                () -> assertEquals(Role.RESPONSABLE, responsable.get().getRole()),
                () -> assertEquals(idFerme, responsable.get().getIdFerme()),
                () -> assertTrue(dao.findResponsableActifByFermeId(-1L).isEmpty())
        );
    }

    @Test
    @DisplayName("update remplace les champs modifiables sans toucher au mot de passe")
    void should_update_user_profile_when_saving_changes() throws SQLException {
        Utilisateur cible = TestDatabase.findUser(TestDatabase.RH_IDENTIFIANT);
        String hashInitial = cible.getMotDePasseHash();

        cible.setNom("NouveauNom");
        cible.setPrenom("NouveauPrenom");
        cible.setTelephone("0611111111");
        cible.setEmail("nouveau@orangia.test");
        dao.update(cible);

        Utilisateur relu = dao.findById(cible.getIdUtilisateur()).orElseThrow();
        assertAll(
                () -> assertEquals("NouveauNom", relu.getNom()),
                () -> assertEquals("NouveauPrenom", relu.getPrenom()),
                () -> assertEquals("0611111111", relu.getTelephone()),
                () -> assertEquals("nouveau@orangia.test", relu.getEmail()),
                () -> assertEquals(hashInitial, relu.getMotDePasseHash())
        );
    }

    @Test
    @DisplayName("deactivate puis activate changent uniquement le statut")
    void should_change_status_when_deactivating_and_activating() throws SQLException {
        Utilisateur cible = TestDatabase.findUser(TestDatabase.RH_IDENTIFIANT);

        dao.deactivate(cible.getIdUtilisateur());
        assertEquals("DESACTIVE", dao.findById(cible.getIdUtilisateur()).orElseThrow().getStatut());

        dao.activate(cible.getIdUtilisateur());
        assertEquals("ACTIF", dao.findById(cible.getIdUtilisateur()).orElseThrow().getStatut());
    }

    @Test
    @DisplayName("updatePasswordHash et updateCodeAccesHash écrivent le hash fourni sans le modifier")
    void should_store_given_hashes_when_updating_credentials() throws SQLException {
        Utilisateur cible = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT);
        String nouveauMotDePasse = "pbkdf2_sha256$v1$10000$bm91dmVhdQ==$aGFzaA==";
        String nouveauCode = "orangia_admin_code$v1$10000$bm91dmVhdQ==$aGFzaA==";

        dao.updatePasswordHash(cible.getIdUtilisateur(), nouveauMotDePasse);
        dao.updateCodeAccesHash(cible.getIdUtilisateur(), nouveauCode);

        Utilisateur relu = dao.findById(cible.getIdUtilisateur()).orElseThrow();
        assertAll(
                () -> assertEquals(nouveauMotDePasse, relu.getMotDePasseHash()),
                () -> assertEquals(nouveauCode, relu.getCodeAccesHash())
        );
    }

    @Test
    @DisplayName("assignFerme et updateDerniereConnexion mettent à jour la ligne ciblée")
    void should_assign_farm_and_last_login_when_requested() throws SQLException {
        Utilisateur cible = TestDatabase.findUser(TestDatabase.RESPONSABLE_IDENTIFIANT);
        long idFerme = TestDatabase.firstFermeId();
        OffsetDateTime date = OffsetDateTime.of(2026, 12, 5, 8, 30, 0, 0, ZoneOffset.UTC);

        dao.assignFerme(cible.getIdUtilisateur(), idFerme);
        dao.updateDerniereConnexion(cible.getIdUtilisateur(), date);

        Utilisateur relu = dao.findById(cible.getIdUtilisateur()).orElseThrow();
        assertAll(
                () -> assertEquals(idFerme, relu.getIdFerme()),
                () -> assertNotNull(relu.getDerniereConnexion()),
                () -> assertEquals(date.toInstant(), relu.getDerniereConnexion().toInstant())
        );
    }

    @Test
    @DisplayName("Les lectures ne renvoient jamais un utilisateur null dans findAll")
    void should_return_only_non_null_users_when_listing() throws SQLException {
        List<Utilisateur> utilisateurs = dao.findAll();

        assertAll(
                () -> assertFalse(utilisateurs.isEmpty()),
                () -> assertTrue(utilisateurs.stream().allMatch(u -> u.getIdUtilisateur() != null)),
                () -> assertTrue(utilisateurs.stream().anyMatch(
                        u -> TestDatabase.ADMIN_IDENTIFIANT.equals(u.getIdentifiant())))
        );
    }
}
