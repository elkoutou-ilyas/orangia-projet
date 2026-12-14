package com.orangia;

import com.orangia.database.DatabaseConnection;
import com.orangia.database.DatabaseConfig;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.PasswordHasher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Utilitaires JDBC réservés aux tests sur une base locale disposable explicitement autorisée. */
public final class TestDatabase {

    public static final String ADMIN_IDENTIFIANT = "admin.test";
    public static final String ADMIN_MOT_DE_PASSE = "AdminPass1!";
    public static final String ADMIN_CODE = "ADM1TEST";

    public static final String RH_IDENTIFIANT = "rh.test";
    public static final String RH_MOT_DE_PASSE = "RhPass123!";

    public static final String COMPTABLE_IDENTIFIANT = "comptable.test";
    public static final String COMPTABLE_MOT_DE_PASSE = "Compta123!";

    public static final String RESPONSABLE_IDENTIFIANT = "responsable.test";
    public static final String RESPONSABLE_MOT_DE_PASSE = "Responsable123!";

    public static final String DESACTIVE_IDENTIFIANT = "desactive.test";
    public static final String DESACTIVE_MOT_DE_PASSE = "Desactive123!";

    private TestDatabase() {
    }

    public static void assumeSchemaReady() {
        assumeDisposableTarget();
        List<String> missing = new ArrayList<>();
        try (Connection connection = openConnection()) {
            for (String table : List.of("ROLE", "FERME", "UTILISATEUR",
                    "JOURNAL_ACTION", "TENTATIVE_CONNEXION", "PARAMETRE_SYSTEME")) {
                if (!tableExists(connection, table)) {
                    missing.add(table);
                }
            }

            if (!missing.isEmpty()) {
                assumeTrue(false,
                        "Schéma de la base jetable incomplet. Tables manquantes: " + String.join(", ", missing));
            }

            if (!columnExists(connection, "JOURNAL_ACTION", "module")) {
                assumeTrue(false,
                        "Schéma de la base jetable incomplet. Colonne manquante: JOURNAL_ACTION.module");
            }
        } catch (SQLException exception) {
            assumeTrue(false, "Base PostgreSQL jetable indisponible: " + exception.getMessage());
        }
    }

    public static void reset() {
        assumeDisposableTarget();
        assumeSchemaReady();

        PasswordHasher passwordHasher = new PasswordHasher();
        AdminCodeHasher adminCodeHasher = new AdminCodeHasher();

        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);

            try (Statement statement = connection.createStatement()) {
                statement.execute("TRUNCATE TABLE TENTATIVE_CONNEXION, JOURNAL_ACTION, UTILISATEUR CASCADE");

                statement.execute("INSERT INTO ROLE (nom_role, description) VALUES "
                        + "('ADMINISTRATEUR', 'Administration générale'), "
                        + "('RESPONSABLE', 'Responsable de ferme'), "
                        + "('RH', 'Gestion RH'), "
                        + "('COMPTABLE', 'Gestion financière') "
                        + "ON CONFLICT (nom_role) DO NOTHING");

                statement.execute("INSERT INTO FERME (code_ferme, nom_ferme, localisation, superficie, statut) VALUES "
                        + "('FRM-001', 'Ferme Agadir', 'Agadir', 120.00, 'ACTIVE'), "
                        + "('FRM-002', 'Ferme Taroudant', 'Taroudant', 80.50, 'ACTIVE'), "
                        + "('FRM-003', 'Ferme Marrakech', 'Marrakech', 95.00, 'ACTIVE') "
                        + "ON CONFLICT (code_ferme) DO NOTHING");
            }

            insertUser(connection, "ADMINISTRATEUR", null, ADMIN_IDENTIFIANT,
                    passwordHasher.hash(ADMIN_MOT_DE_PASSE.toCharArray()),
                    adminCodeHasher.hash(ADMIN_CODE.toCharArray()), "Test", "Admin", "ACTIF");
            insertUser(connection, "RESPONSABLE", firstFermeId(connection), RESPONSABLE_IDENTIFIANT,
                    passwordHasher.hash(RESPONSABLE_MOT_DE_PASSE.toCharArray()), null,
                    "Test", "Responsable", "ACTIF");
            insertUser(connection, "RH", null, RH_IDENTIFIANT,
                    passwordHasher.hash(RH_MOT_DE_PASSE.toCharArray()), null,
                    "Test", "RH", "ACTIF");
            insertUser(connection, "COMPTABLE", null, COMPTABLE_IDENTIFIANT,
                    passwordHasher.hash(COMPTABLE_MOT_DE_PASSE.toCharArray()), null,
                    "Test", "Comptable", "ACTIF");
            insertUser(connection, "RH", null, DESACTIVE_IDENTIFIANT,
                    passwordHasher.hash(DESACTIVE_MOT_DE_PASSE.toCharArray()), null,
                    "Test", "Desactive", "DESACTIVE");

            connection.commit();
        } catch (SQLException exception) {
            throw new IllegalStateException("Impossible de réinitialiser la base PostgreSQL jetable", exception);
        }
    }

    public static Utilisateur findUser(String identifiant) {
        String sql = "SELECT u.id_utilisateur, u.id_role, u.id_ferme, u.identifiant, "
                + "u.mot_de_passe_hash, u.code_acces_hash, u.nom, u.prenom, u.telephone, u.email, "
                + "u.statut, u.date_creation, u.derniere_connexion, r.nom_role "
                + "FROM UTILISATEUR u JOIN ROLE r ON r.id_role = u.id_role "
                + "WHERE u.identifiant = ?";

        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, identifiant);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }

                Utilisateur utilisateur = new Utilisateur();
                utilisateur.setIdUtilisateur(result.getObject("id_utilisateur", Long.class));
                utilisateur.setRole(Role.valueOf(result.getString("nom_role")));
                utilisateur.setIdFerme(result.getObject("id_ferme", Long.class));
                utilisateur.setIdentifiant(result.getString("identifiant"));
                utilisateur.setMotDePasseHash(result.getString("mot_de_passe_hash"));
                utilisateur.setCodeAccesHash(result.getString("code_acces_hash"));
                utilisateur.setNom(result.getString("nom"));
                utilisateur.setPrenom(result.getString("prenom"));
                utilisateur.setTelephone(result.getString("telephone"));
                utilisateur.setEmail(result.getString("email"));
                utilisateur.setStatut(result.getString("statut"));
                utilisateur.setDateCreation(result.getObject("date_creation", java.time.OffsetDateTime.class));
                utilisateur.setDerniereConnexion(result.getObject("derniere_connexion", java.time.OffsetDateTime.class));
                return utilisateur;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Impossible de lire l'utilisateur de test " + identifiant, exception);
        }
    }

    public static long firstFermeId() {
        try (Connection connection = openConnection()) {
            return firstFermeId(connection);
        } catch (SQLException exception) {
            throw new IllegalStateException("Impossible de lire la ferme de test", exception);
        }
    }

    private static Connection openConnection() throws SQLException {
        assumeDisposableTarget();
        SQLException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return DatabaseConnection.getConnection();
            } catch (SQLException e) {
                last = e;
                if (attempt >= 3) {
                    throw e;
                }
                try {
                    Thread.sleep(400L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
        throw last;
    }

    public static void assumeDisposableTarget() {
        String url = DatabaseConfig.getUrl();
        boolean allowed = false;
        try {
            if (url != null && url.startsWith("jdbc:postgresql://")) {
                URI uri = URI.create(url.substring("jdbc:".length()));
                String database = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
                String host = uri.getHost();
                allowed = "true".equalsIgnoreCase(System.getenv("ORANGIA_TEST_ALLOW_RESET"))
                        && database.startsWith("orangia_test_disposable")
                        && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "::1".equals(host));
            }
        } catch (RuntimeException ignored) {
            allowed = false;
        }
        assumeTrue(allowed,
                "Les tests PostgreSQL nécessitant des écritures exigent une base locale nommée orangia_test_disposable*. "
                        + "Définissez ORANGIA_TEST_ALLOW_RESET=true seulement pour une base jetable vérifiée. "
                        + "Les bases orangia et orangia_test sont protégées.");
    }

    private static long firstFermeId(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT id_ferme FROM FERME WHERE code_ferme = 'FRM-001'")) {
            if (result.next()) {
                return result.getLong(1);
            }
        }

        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT MIN(id_ferme) FROM FERME")) {
            if (result.next() && result.getObject(1) != null) {
                return result.getLong(1);
            }
        }

        throw new SQLException("Aucune ferme disponible dans la base PostgreSQL jetable");
    }

    private static void insertUser(Connection connection, String role, Long fermeId,
                                   String identifiant, String passwordHash, String codeHash,
                                   String nom, String prenom, String statut) throws SQLException {
        String sql = "INSERT INTO UTILISATEUR "
                + "(id_role, id_ferme, identifiant, mot_de_passe_hash, code_acces_hash, "
                + "nom, prenom, telephone, email, statut) "
                + "VALUES ((SELECT id_role FROM ROLE WHERE nom_role = ?), ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, role);
            if (fermeId == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, fermeId);
            }
            statement.setString(3, identifiant);
            statement.setString(4, passwordHash);
            if (codeHash == null) {
                statement.setNull(5, java.sql.Types.VARCHAR);
            } else {
                statement.setString(5, codeHash);
            }
            statement.setString(6, nom);
            statement.setString(7, prenom);
            statement.setString(8, "0600000000");
            statement.setString(9, identifiant + "@orangia.test");
            statement.setString(10, statut);
            statement.executeUpdate();
        }
    }

    private static boolean tableExists(Connection connection, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?")) {
            statement.setString(1, table.toLowerCase());
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static boolean columnExists(Connection connection, String table, String column)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?")) {
            statement.setString(1, table.toLowerCase());
            statement.setString(2, column.toLowerCase());
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }
}
