package com.orangia.integration;

import com.orangia.dao.impl.FermeDAOImpl;
import com.orangia.dao.impl.ParcelleDAOImpl;
import com.orangia.model.Ferme;
import com.orangia.model.Parcelle;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class FermeParcelleIntegrationTest {

    private static final String URL = "jdbc:postgresql://localhost:5433/orangia_test";

    private Connection connection;
    private FermeDAOImpl fermeDAO;
    private ParcelleDAOImpl parcelleDAO;

    private static String dbUser() {
        return System.getenv().getOrDefault("DB_TEST_USER", "postgres");
    }

    private static String dbPassword() {
        return System.getenv().getOrDefault("DB_TEST_PASSWORD", "123456");
    }

    @BeforeAll
    static void verifierBaseTest() throws SQLException {
        try (Connection conn = DriverManager.getConnection(URL, dbUser(), dbPassword())) {
            assertNotNull(conn.getMetaData().getURL());
            assertTrue(conn.getMetaData().getURL().contains("orangia_test"));
            assertTrue(conn.getMetaData().getURL().contains(":5433"));
        }
    }

    @BeforeEach
    void setUp() throws SQLException {
        connection = DriverManager.getConnection(URL, dbUser(), dbPassword());
        connection.setAutoCommit(true);
        fermeDAO = new FermeDAOImpl(connection);
        parcelleDAO = new ParcelleDAOImpl(connection);
        nettoyerDonneesTest();
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            try {
                connection.setAutoCommit(true);
                nettoyerDonneesTest();
            } finally {
                connection.close();
            }
        }
    }

    private void nettoyerDonneesTest() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.executeUpdate("DELETE FROM parcelle WHERE code_parcelle LIKE 'TST-PCL-%'");
            st.executeUpdate("DELETE FROM ferme WHERE code_ferme LIKE 'TST-FRM-%'");
        }
    }

    @Test
    void crudJdbcEtRelationFermeParcelle() {
        Ferme ferme = new Ferme();
        ferme.setCodeFerme("TST-FRM-01");
        ferme.setNomFerme("Ferme Test");
        ferme.setLocalisation("Agadir");
        ferme.setSuperficie(new BigDecimal("50.00"));
        ferme.setStatut("ACTIVE");

        Ferme savedFerme = fermeDAO.save(ferme);
        assertNotNull(savedFerme);
        assertNotNull(savedFerme.getIdFerme());

        Parcelle parcelle = new Parcelle();
        parcelle.setIdFerme(savedFerme.getIdFerme());
        parcelle.setCodeParcelle("TST-PCL-01");
        parcelle.setNomParcelle("Parcelle Test");
        parcelle.setSuperficie(new BigDecimal("20.00"));
        parcelle.setVarieteOrange("Navel");
        parcelle.setNombreArbres(200);
        parcelle.setAnneePlantation(2022);
        parcelle.setStatut("ACTIVE");

        Parcelle savedParcelle = parcelleDAO.save(parcelle);
        assertNotNull(savedParcelle);
        assertNotNull(savedParcelle.getIdParcelle());
        assertEquals(1, parcelleDAO.findByFermeId(savedFerme.getIdFerme()).size());

        savedParcelle.setNomParcelle("Parcelle Test Modifiée");
        parcelleDAO.update(savedParcelle);
        assertEquals(
                "Parcelle Test Modifiée",
                parcelleDAO.findById(savedParcelle.getIdParcelle()).orElseThrow().getNomParcelle()
        );

        assertTrue(parcelleDAO.deactivate(savedParcelle.getIdParcelle()));
        assertEquals(
                "INACTIVE",
                parcelleDAO.findById(savedParcelle.getIdParcelle()).orElseThrow().getStatut()
        );

        assertTrue(fermeDAO.deactivate(savedFerme.getIdFerme()));
        assertEquals(
                "INACTIVE",
                fermeDAO.findById(savedFerme.getIdFerme()).orElseThrow().getStatut()
        );
    }

    @Test
    void contrainteForeignKey_fermeInexistante_doitEchouer() {
        Parcelle parcelle = new Parcelle();
        parcelle.setIdFerme(99999999L);
        parcelle.setCodeParcelle("TST-PCL-FK");
        parcelle.setNomParcelle("Parcelle FK");
        parcelle.setSuperficie(new BigDecimal("10.00"));
        parcelle.setStatut("ACTIVE");

        assertThrows(RuntimeException.class, () -> parcelleDAO.save(parcelle));
    }

    @Test
    void transactionRollback_annuleInsertion() throws SQLException {
        connection.setAutoCommit(false);

        Ferme ferme = new Ferme();
        ferme.setCodeFerme("TST-FRM-RB");
        ferme.setNomFerme("Ferme Rollback");
        ferme.setLocalisation("Agadir");
        ferme.setSuperficie(new BigDecimal("30.00"));
        ferme.setStatut("ACTIVE");

        Ferme saved = fermeDAO.save(ferme);
        connection.rollback();
        connection.setAutoCommit(true);

        if (saved != null && saved.getIdFerme() != null) {
            assertTrue(fermeDAO.findById(saved.getIdFerme()).isEmpty());
        }
    }
}
