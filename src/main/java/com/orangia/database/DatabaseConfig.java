package com.orangia.database;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Loads JDBC connection parameters from an external properties file.
 *
 * <p>Development : src/main/resources/db.properties  → orangia-project (port 5432)<br>
 * Test          : src/test/resources/db.properties   → orangia_test_disposable* (port 5432)</p>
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
        try (InputStream in = DatabaseConfig.class
                .getClassLoader()
                .getResourceAsStream(PROPERTIES_FILE)) {
            if (in == null) {
                throw new IllegalStateException(
                        "Configuration file not found on classpath: " + PROPERTIES_FILE);
            }
            props.load(in);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Failed to load database configuration: " + e.getMessage(), e);
        }
        URL      = props.getProperty("db.url");
        USER     = props.getProperty("db.user");
        PASSWORD = props.getProperty("db.password");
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
}
