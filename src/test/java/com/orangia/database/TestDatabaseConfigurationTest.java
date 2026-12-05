package com.orangia.database;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Garde-fou : la configuration présente dans le classpath de test doit
 * pointer exclusivement vers la base de test {@code orangia_test} (port 5433).
 *
 * <p>Aucun identifiant ni mot de passe n'est affiché par ce test.</p>
 */
class TestDatabaseConfigurationTest {

    @Test
    void testClasspathMustTargetOrangiaTestOnPort5432() throws Exception {
        Properties properties = new Properties();
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("db.properties")) {
            assertNotNull(in, "src/test/resources/db.properties est absent du classpath de test.");
            properties.load(in);
        }

        String url = properties.getProperty("db.url");
        assertNotNull(url, "La propriété db.url est obligatoire.");
        assertTrue(url.contains(":5432/"),
                "La base de test doit utiliser le port 5432.");
        assertTrue(url.contains("orangia_test"),
                "La base de test doit être orangia_test.");
        assertFalse(url.contains(":5433/"),
                "Les tests ne doivent jamais cibler la base principale.");
    }
}
