package com.orangia.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Loads JDBC connection parameters from the per-user demo configuration first,
 * then from the classpath for development and test runs.
 *
 * <p>Installed demo: {@code %APPDATA%/Orangia Demo/db.properties}.<br>
 * Development: {@code src/main/resources/db.properties}.<br>
 * Tests: {@code src/test/resources/db.properties}.</p>
 *
 * <p>No credentials are hard-coded in this class.</p>
 */
public final class DatabaseConfig {

    private static final String PROPERTIES_FILE = "db.properties";

    private static final String URL;
    private static final String USER;
    private static final String PASSWORD;

    static {
        Properties props = new Properties();
        Path externalFile = externalConfigFile();
        try {
            if (Files.isRegularFile(externalFile)) {
                try (InputStream in = Files.newInputStream(externalFile)) {
                    props.load(in);
                }
            } else {
                try (InputStream in = DatabaseConfig.class.getClassLoader()
                        .getResourceAsStream(PROPERTIES_FILE)) {
                    if (in != null) props.load(in);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Impossible de lire la configuration PostgreSQL " + externalFile + ".", e);
        }
        URL      = valeur(props, "ORANGIA_DB_URL", "DB_URL", "db.url");
        USER     = valeur(props, "ORANGIA_DB_USER", "DB_USER", "db.user");
        PASSWORD = valeur(props, "ORANGIA_DB_PASSWORD", "DB_PASSWORD", "db.password");
    }

    private DatabaseConfig() {
    }

    public static String getUrl() {
        return URL;
    }

    public static String getUser() {
        return USER;
    }

    public static String getPassword() {
        return PASSWORD;
    }

    public static Path getExternalConfigFile() {
        return externalConfigFile();
    }

    private static Path externalConfigFile() {
        String configuredPath = System.getProperty("orangia.config.file");
        if (configuredPath != null && !configuredPath.isBlank()) return Path.of(configuredPath);
        String appData = System.getenv("APPDATA");
        Path root = appData == null || appData.isBlank()
                ? Path.of(System.getProperty("user.home"))
                : Path.of(appData);
        return root.resolve("Orangia Demo").resolve(PROPERTIES_FILE);
    }

    private static String valeur(Properties props, String primaryEnv, String alternateEnv, String key) {
        String value = System.getenv(primaryEnv);
        if (value == null || value.isBlank()) value = System.getenv(alternateEnv);
        if (value == null || value.isBlank()) value = props.getProperty(key);
        return value == null ? "" : value.trim();
    }
}
