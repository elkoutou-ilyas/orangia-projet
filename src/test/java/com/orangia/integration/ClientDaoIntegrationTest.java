package com.orangia.integration;

import com.orangia.dao.impl.ClientDAOImpl;
import com.orangia.database.DatabaseConfig;
import com.orangia.database.DatabaseConnection;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Client;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sprint 4 - Membre 6 - intégration PostgreSQL : ClientDAOImpl + contraintes de la table CLIENT.
 *
 * <p>SÉCURITÉ : ces tests s'exécutent UNIQUEMENT sur la base {@code orangia_test}. Si
 * {@code src/test/resources/db.properties} pointe ailleurs (ex. la base principale), tous les tests
 * sont ignorés (skipped) pour ne jamais écrire dans la base de développement.</p>
 *
 * <p>Pré-requis : exécuter 001_schema.sql, 002_seed.sql (et 003_views.sql) sur orangia_test.</p>
 */
class ClientDaoIntegrationTest {

    private static final String PREFIXE = "ITEST-";

    private final ClientDAOImpl dao = new ClientDAOImpl();

    @BeforeEach
    void verifierBaseDeTest() {
        String url = DatabaseConfig.getUrl();
        Assumptions.assumeTrue(url != null && url.contains("orangia_test"),
                "Tests d'intégration ignorés : db.url doit cibler orangia_test (actuel : " + url + ")");
        try (Connection c = DatabaseConnection.getConnection()) {
            Assumptions.assumeTrue(c.isValid(2), "Connexion PostgreSQL indisponible");
        } catch (SQLException e) {
            Assumptions.assumeTrue(false, "Connexion PostgreSQL impossible : " + e.getMessage());
        }
        nettoyer();
    }

    @AfterEach
    void nettoyerApres() {
        String url = DatabaseConfig.getUrl();
        if (url != null && url.contains("orangia_test")) {
            try {
                nettoyer();
            } catch (RuntimeException ignored) {
                // base indisponible : rien à nettoyer
            }
        }
    }

    private static void nettoyer() {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM CLIENT WHERE code_client LIKE ?")) {
            ps.setString(1, PREFIXE + "%");
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Nettoyage impossible", e);
        }
    }

    private static Client nouveauClient() {
        Client c = new Client();
        c.setCodeClient(PREFIXE + UUID.randomUUID().toString().substring(0, 8));
        c.setNomClient("Client de test");
        c.setStatut("ACTIF");
        return c;
    }

    private static int compter(String codeClient) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM CLIENT WHERE code_client = ?")) {
            ps.setString(1, codeClient);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // ---------------- Requêtes JDBC du DAO ----------------

    @Test
    @DisplayName("save + findById : le client est inséré avec un id généré")
    void saveEtFindById() {
        Client c = nouveauClient();
        c.setEmail("itest@client.ma");
        c.setVille("Agadir");

        Client sauve = dao.save(c);

        assertNotNull(sauve.getIdClient());
        Client relu = dao.findById(sauve.getIdClient()).orElseThrow();
        assertEquals(c.getCodeClient(), relu.getCodeClient());
        assertEquals("itest@client.ma", relu.getEmail());
        assertEquals("Agadir", relu.getVille());
        assertEquals("ACTIF", relu.getStatut());
    }

    @Test
    void updatePersisteLesModifications() {
        Client sauve = dao.save(nouveauClient());
        sauve.setNomClient("Nom modifié");
        sauve.setTelephone("0528000099");

        dao.update(sauve);

        Client relu = dao.findById(sauve.getIdClient()).orElseThrow();
        assertEquals("Nom modifié", relu.getNomClient());
        assertEquals("0528000099", relu.getTelephone());
    }

    @Test
    @DisplayName("Désactivation : la ligne est conservée avec le statut INACTIF")
    void deactivateConserveLaLigne() throws SQLException {
        Client sauve = dao.save(nouveauClient());

        dao.deactivate(sauve.getIdClient());

        assertEquals("INACTIF", dao.findById(sauve.getIdClient()).orElseThrow().getStatut());
        assertEquals(1, compter(sauve.getCodeClient()));
        assertTrue(dao.findByStatut("INACTIF").stream()
                .anyMatch(c -> c.getIdClient().equals(sauve.getIdClient())));
    }

    @Test
    void findByNomInsensibleALaCasse() {
        Client c = nouveauClient();
        c.setNomClient("Zzyzx Primeurs");
        dao.save(c);

        List<Client> trouves = dao.findByNom("zzyzx");
        assertEquals(1, trouves.size());
        assertTrue(dao.findByNom("introuvable-xyz-123").isEmpty());
    }

    @Test
    void findByIdInexistant() {
        assertFalse(dao.findById(-1L).isPresent());
    }

    // ---------------- Contraintes ----------------

    @Test
    @DisplayName("UNIQUE : deux clients avec le même code_client sont refusés")
    void contrainteUnique() {
        Client premier = dao.save(nouveauClient());
        Client doublon = nouveauClient();
        doublon.setCodeClient(premier.getCodeClient());

        assertThrows(DatabaseException.class, () -> dao.save(doublon));
    }

    @Test
    @DisplayName("NOT NULL : nom_client et code_client obligatoires")
    void contrainteNotNull() {
        Client sansNom = nouveauClient();
        sansNom.setNomClient(null);
        assertThrows(DatabaseException.class, () -> dao.save(sansNom));

        Client sansCode = nouveauClient();
        sansCode.setCodeClient(null);
        assertThrows(DatabaseException.class, () -> dao.save(sansCode));
    }

    @Test
    @DisplayName("CHECK : statut limité à ACTIF / INACTIF")
    void contrainteCheckStatut() {
        Client c = nouveauClient();
        c.setStatut("SUSPENDU");
        assertThrows(DatabaseException.class, () -> dao.save(c));
    }

    @Test
    @DisplayName("CHECK : format d'e-mail validé par la base")
    void contrainteCheckEmail() {
        Client c = nouveauClient();
        c.setEmail("pas-un-email");
        assertThrows(DatabaseException.class, () -> dao.save(c));
    }

    // ---------------- Transactions ----------------

    @Test
    @DisplayName("Transaction : ROLLBACK annule l'insertion")
    void transactionRollback() throws SQLException {
        String code = PREFIXE + "RB-" + UUID.randomUUID().toString().substring(0, 6);
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO CLIENT (code_client, nom_client, statut) VALUES (?, 'Rollback', 'ACTIF')")) {
                ps.setString(1, code);
                ps.executeUpdate();
            }
            c.rollback();
        }
        assertEquals(0, compter(code));
    }

    @Test
    @DisplayName("Transaction : COMMIT rend l'insertion visible depuis une autre connexion")
    void transactionCommit() throws SQLException {
        String code = PREFIXE + "CM-" + UUID.randomUUID().toString().substring(0, 6);
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO CLIENT (code_client, nom_client, statut) VALUES (?, 'Commit', 'ACTIF')")) {
                ps.setString(1, code);
                ps.executeUpdate();
            }
            c.commit();
        }
        assertEquals(1, compter(code));
    }

    // ---------------- BUG CONNU ----------------

    @Test
    @Disabled("BUG CONNU : ClientDAOImpl ignore la colonne 'notes' (INSERT, UPDATE et map). "
            + "Retirer @Disabled après correction du DAO.")
    void notesDuClientSontPersistees() {
        Client c = nouveauClient();
        c.setNotes("Client régulier, paiement à 30 jours");
        Client sauve = dao.save(c);

        assertEquals("Client régulier, paiement à 30 jours",
                dao.findById(sauve.getIdClient()).orElseThrow().getNotes());
    }
}
