package com.orangia.database;

import com.orangia.exception.DatabaseException;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Utilitaire léger de gestion de transactions JDBC avec connexion partagée.
 *
 * <p>Permet aux Services d'exécuter plusieurs opérations DAO atomiquement
 * (commit si tout réussit, rollback explicite si une étape échoue).</p>
 */
public class TransactionManager {

    @FunctionalInterface
    public interface ConnectionSupplier {
        Connection getConnection() throws SQLException;
    }

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlConsumer {
        void accept(Connection connection) throws SQLException;
    }

    private final ConnectionSupplier connectionSupplier;

    public TransactionManager() {
        this(DatabaseConnection::getConnection);
    }

    public TransactionManager(ConnectionSupplier connectionSupplier) {
        if (connectionSupplier == null) {
            throw new IllegalArgumentException("ConnectionSupplier obligatoire.");
        }
        this.connectionSupplier = connectionSupplier;
    }

    public <T> T executeInTransaction(SqlFunction<T> work) {
        if (work == null) {
            throw new IllegalArgumentException("Le traitement transactionnel ne peut pas être null.");
        }

        Connection conn = null;
        boolean previousAutoCommit = true;
        Throwable transactionFailure = null;
        try {
            conn = connectionSupplier.getConnection();
            previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            T result = work.apply(conn);
            conn.commit();
            return result;
        } catch (RuntimeException e) {
            transactionFailure = e;
            rollbackQuietly(conn, e);
            throw e;
        } catch (SQLException e) {
            DatabaseException failure = new DatabaseException("Erreur lors de la transaction base de données.", e);
            transactionFailure = failure;
            rollbackQuietly(conn, failure);
            throw failure;
        } finally {
            restoreAndClose(conn, previousAutoCommit, transactionFailure);
        }
    }

    public void executeInTransactionVoid(SqlConsumer work) {
        executeInTransaction(conn -> {
            work.accept(conn);
            return null;
        });
    }

    private static void rollbackQuietly(Connection conn, Throwable original) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException rollbackEx) {
                original.addSuppressed(rollbackEx);
            }
        }
    }

    private static void restoreAndClose(Connection conn, boolean previousAutoCommit, Throwable primaryFailure) {
        if (conn != null) {
            DatabaseException cleanupFailure = null;
            try {
                conn.setAutoCommit(previousAutoCommit);
            } catch (SQLException restoreFailure) {
                if (primaryFailure != null) {
                    primaryFailure.addSuppressed(restoreFailure);
                } else {
                    cleanupFailure = new DatabaseException(
                            "La transaction est terminée, mais l'état auto-commit n'a pas pu être restauré.",
                            restoreFailure);
                }
            }
            try {
                conn.close();
            } catch (SQLException closeFailure) {
                if (primaryFailure != null) {
                    primaryFailure.addSuppressed(closeFailure);
                } else if (cleanupFailure != null) {
                    cleanupFailure.addSuppressed(closeFailure);
                } else {
                    cleanupFailure = new DatabaseException("Impossible de fermer la connexion après la transaction.", closeFailure);
                }
            }
            if (cleanupFailure != null) throw cleanupFailure;
        }
    }
}
