package com.orangia.dao;

import com.orangia.TestDatabase;
import com.orangia.dao.impl.ParametreSystemeDAOImpl;
import com.orangia.model.ParametreSysteme;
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
 * Tests JDBC réels de {@link ParametreSystemeDAOImpl} sur une base locale jetable {@code orangia_test_disposable*}.
 * Aucun objet de schéma n'est créé : un schéma incomplet provoque un test ignoré.
 */
class ParametreSystemeDAOImplTest {

    private ParametreSystemeDAOImpl dao;
    private Utilisateur admin;

    @BeforeEach
    void setUp() {
        TestDatabase.assumeSchemaReady();
        TestDatabase.reset();
        dao = new ParametreSystemeDAOImpl();
        admin = TestDatabase.findUser(TestDatabase.ADMIN_IDENTIFIANT);
    }

    private ParametreSysteme parametre(String cle, String valeur, String description) {
        ParametreSysteme p = new ParametreSysteme();
        p.setCle(cle);
        p.setValeur(valeur);
        p.setDescription(description);
        p.setModifiePar(admin);
        p.setDateModification(OffsetDateTime.of(2026, 12, 5, 9, 0, 0, 0, ZoneOffset.UTC));
        return p;
    }

    @Test
    @DisplayName("save puis findByName restituent la clé, la valeur et le modificateur")
    void should_persist_and_reload_parameter_when_saving() throws SQLException {
        ParametreSysteme sauvegarde = dao.save(
                parametre("HEURE_DEBUT_TRAVAIL", "07:30", "Début de journée"));

        assertNotNull(sauvegarde.getIdParametre());

        Optional<ParametreSysteme> relu = dao.findByName("HEURE_DEBUT_TRAVAIL");

        assertTrue(relu.isPresent());
        assertAll(
                () -> assertEquals("HEURE_DEBUT_TRAVAIL", relu.get().getCle()),
                () -> assertEquals("07:30", relu.get().getValeur()),
                () -> assertEquals("Début de journée", relu.get().getDescription()),
                () -> assertNotNull(relu.get().getModifiePar()),
                () -> assertEquals(admin.getIdUtilisateur(), relu.get().getModifiePar().getIdUtilisateur()),
                () -> assertNotNull(relu.get().getDateModification())
        );
    }

    @Test
    @DisplayName("findByName retourne vide pour une clé inconnue")
    void should_return_empty_when_parameter_is_unknown() throws SQLException {
        assertTrue(dao.findByName("CLE_INEXISTANTE").isEmpty());
    }

    @Test
    @DisplayName("findAll retourne les paramètres triés par clé")
    void should_list_parameters_sorted_by_key() throws SQLException {
        dao.save(parametre("B_CLE", "2", null));
        dao.save(parametre("A_CLE", "1", null));

        List<ParametreSysteme> parametres = dao.findAll();

        assertAll(
                () -> assertEquals(2, parametres.size()),
                () -> assertEquals("A_CLE", parametres.get(0).getCle()),
                () -> assertEquals("B_CLE", parametres.get(1).getCle())
        );
    }

    @Test
    @DisplayName("update remplace valeur, description et date de modification")
    void should_update_parameter_when_saving_changes() throws SQLException {
        ParametreSysteme p = dao.save(parametre("PRIME_CABRAN", "800", "Prime initiale"));

        p.setValeur("950");
        p.setDescription("Prime révisée");
        OffsetDateTime nouvelleDate = OffsetDateTime.of(2027, 1, 2, 10, 15, 0, 0, ZoneOffset.UTC);
        p.setDateModification(nouvelleDate);
        dao.update(p);

        ParametreSysteme relu = dao.findByName("PRIME_CABRAN").orElseThrow();
        assertAll(
                () -> assertEquals("950", relu.getValeur()),
                () -> assertEquals("Prime révisée", relu.getDescription()),
                () -> assertEquals(nouvelleDate.toInstant(), relu.getDateModification().toInstant())
        );
    }

    @Test
    @DisplayName("Un paramètre sans modificateur est accepté")
    void should_accept_null_modifier_when_saving() throws SQLException {
        ParametreSysteme p = parametre("JOURS_REPOS", "7", "Dimanche");
        p.setModifiePar(null);

        ParametreSysteme sauvegarde = dao.save(p);

        ParametreSysteme relu = dao.findByName("JOURS_REPOS").orElseThrow();
        assertAll(
                () -> assertNotNull(sauvegarde.getIdParametre()),
                () -> assertNull(relu.getModifiePar())
        );
    }
}
