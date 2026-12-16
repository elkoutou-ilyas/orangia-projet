package com.orangia.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {

    private DatabaseConnection() {
    }

    public static Connection getConnection() throws SQLException {
        String url = DatabaseConfig.getUrl();
        String user = DatabaseConfig.getUser();
        if (url == null || url.isBlank() || user == null || user.isBlank()) {
            throw new SQLException("La base PostgreSQL n'est pas configurée. Créez le fichier "
                    + DatabaseConfig.getExternalConfigFile()
                    + " avec db.url, db.user et db.password, puis redémarrez Orangia.", "08001");
        }
        try {
            return DriverManager.getConnection(url, user, DatabaseConfig.getPassword());
        } catch (SQLException e) {
            throw new SQLException("Connexion PostgreSQL impossible. Vérifiez que PostgreSQL est installé "
                    + "et démarré, puis contrôlez db.url, db.user et db.password dans "
                    + DatabaseConfig.getExternalConfigFile() + ".", e.getSQLState(), e.getErrorCode(), e);
        }
    }
}
