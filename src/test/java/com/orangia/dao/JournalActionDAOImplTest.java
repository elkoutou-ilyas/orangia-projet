package com.orangia.dao;

import com.orangia.TestDatabase;
import com.orangia.dao.impl.JournalActionDAOImpl;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.model.JournalAction;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests JDBC réels de {@link JournalActionDAOImpl} sur une base locale jetable {@code orangia_test_disposable*}.
 * Le journal est vérifié comme append-only (aucune méthode update/delete).
 */
class JournalActionDAOImplTest {

    private static final OffsetDateTime T1 =
            OffsetDateTime.of(2026, 12, 5, 8, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime T2 =
            OffsetDateTime.of(2026, 12, 5, 9, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime T3 =
            OffsetDateTime.of(2026, 12, 5, 10, 0, 0, 0, ZoneOffset.UTC);

    private JournalActionDAOImpl dao;
    private Utilisateur admin;

    @BeforeEach
    void setUp() {
        TestDatabase.assumeSchemaReady();
        TestDatabase.reset();
        dao = new JournalActionDAOImpl();
        admin = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT);
    }

    private JournalAction action(String nom, OffsetDateTime date, String module,
            String type, Long idOperation, Long idFerme) {
        JournalAction a = new JournalAction();
        a.setUtilisateur(admin);
        a.setAction(nom);
        a.setModule(module);
        a.setTypeOperation(type);
        a.setIdOperation(idOperation);
        a.setIdFerme(idFerme);
        a.setDateAction(date);
        a.setDescription("Description " + nom);
        a.setAnciennesValeurs("{\"statut\":\"ACTIF\"}");
        a.setNouvellesValeurs("{\"statut\":\"DESACTIVE\"}");
        a.setResultat("SUCCES");
        a.setMotif("TEST");
        return a;
    }

    @Test
    @DisplayName("save persiste une entrée et retourne son identifiant généré")
    void should_persist_entry_when_saving() throws SQLException {
        JournalAction sauvegarde = dao.save(
                action("CONNEXION_REUSSIE", T1, "SECURITE", "AUTHENTIFICATION", null, null));

        assertAll(
                () -> assertNotNull(sauvegarde.getIdAction()),
                () -> assertEquals(1, dao.findAll().size())
        );
    }

    @Test
    @DisplayName("findAll retourne les entrées de la plus récente à la plus ancienne")
    void should_order_entries_descending_when_listing() throws SQLException {
        dao.save(action("ANCIENNE", T1, "SECURITE", "AUTHENTIFICATION", null, null));
        dao.save(action("RECENTE", T3, "PARAMETRES", "PARAMETRE", 7L, 1L));

        List<JournalAction> entrees = dao.findAll();

        assertAll(
                () -> assertEquals(2, entrees.size()),
                () -> assertEquals("RECENTE", entrees.get(0).getAction()),
                () -> assertEquals("ANCIENNE", entrees.get(1).getAction()),
                () -> assertEquals(admin.getIdUtilisateur(), entrees.get(0).getUtilisateur().getIdUtilisateur())
        );
    }

    @Test
    @DisplayName("findByUtilisateur ne retourne que les entrées du compte ciblé")
    void should_filter_by_user_when_searching() throws SQLException {
        dao.save(action("A1", T1, "SECURITE", "AUTHENTIFICATION", null, null));

        List<JournalAction> entrees = dao.findByUtilisateur(admin.getIdUtilisateur());
        assertEquals(1, entrees.size());

        assertTrue(dao.findByUtilisateur(-1L).isEmpty());
    }

    @Test
    @DisplayName("findByDateRange applique un intervalle semi-ouvert [début, fin[")
    void should_apply_half_open_interval_when_searching_by_date() throws SQLException {
        dao.save(action("DANS", T1, "SECURITE", "AUTHENTIFICATION", null, null));
        dao.save(action("BORNE_FIN", T2, "SECURITE", "AUTHENTIFICATION", null, null));

        List<JournalAction> entrees = dao.findByDateRange(T1, T2);

        assertAll(
                () -> assertEquals(1, entrees.size()),
                () -> assertEquals("DANS", entrees.get(0).getAction())
        );
    }

    @Test
    @DisplayName("search combine les filtres module, type et identifiant d'opération")
    void should_combine_filters_when_searching() throws SQLException {
        Long idFerme = TestDatabase.firstFermeId();
        dao.save(action("PARAM", T1, "PARAMETRES", "PARAMETRE", 10L, idFerme));
        dao.save(action("AUTRE", T2, "SECURITE", "AUTHENTIFICATION", 20L, idFerme));

        List<JournalAction> parametres = dao.search(
                null, "PARAMETRES", "PARAMETRE", 10L, idFerme, null, null, 50);

        assertAll(
                () -> assertEquals(1, parametres.size()),
                () -> assertEquals("PARAM", parametres.get(0).getAction()),
                () -> assertEquals("PARAMETRES", parametres.get(0).getModule()),
                () -> assertEquals(10L, parametres.get(0).getIdOperation()),
                () -> assertEquals(idFerme, parametres.get(0).getIdFerme())
        );
    }

    @Test
    @DisplayName("search respecte la limite demandée et la valeur par défaut pour une limite nulle")
    void should_respect_limit_when_searching() throws SQLException {
        dao.save(action("A1", T1, "MODULE", "TYPE", null, null));
        dao.save(action("A2", T2, "MODULE", "TYPE", null, null));
        dao.save(action("A3", T3, "MODULE", "TYPE", null, null));

        assertAll(
                () -> assertEquals(1, dao.search(null, "MODULE", null, null, null, null, null, 1).size()),
                () -> assertEquals(3, dao.search(null, "MODULE", null, null, null, null, null, 0).size())
        );
    }

    @Test
    @DisplayName("Une entrée anonyme conserve l'identifiant tenté et un utilisateur null")
    void should_keep_attempted_identifier_when_user_is_null() throws SQLException {
        JournalAction anonyme = new JournalAction();
        anonyme.setIdentifiantTente("inconnu.dao");
        anonyme.setAction("CONNEXION_ECHOUEE");
        anonyme.setModule("SECURITE");
        anonyme.setTypeOperation("AUTHENTIFICATION");
        anonyme.setDateAction(T1);
        anonyme.setDescription("Tentative inconnue");
        anonyme.setResultat("ECHEC");

        dao.save(anonyme);

        JournalAction relu = dao.findAll().get(0);
        assertAll(
                () -> assertNull(relu.getUtilisateur()),
                () -> assertEquals("inconnu.dao", relu.getIdentifiantTente()),
                () -> assertEquals("ECHEC", relu.getResultat())
        );
    }

    @Test
    @DisplayName("L'interface du journal reste append-only")
    void should_expose_no_mutating_operation_when_inspecting_interface() {
        for (var method : JournalActionDAO.class.getMethods()) {
            String nom = method.getName().toLowerCase();
            assertFalse(nom.startsWith("update") || nom.startsWith("delete") || nom.startsWith("remove"),
                    "Le journal doit rester append-only : " + method.getName());
        }
    }
}
