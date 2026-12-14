package com.orangia.database;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TransactionManagerTest {

    @Test
    void preservesWorkFailureAndAttachesRollbackRestoreAndCloseFailures() {
        Connection connection = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    return switch (method.getName()) {
                        case "getAutoCommit" -> true;
                        case "rollback" -> throw new SQLException("rollback failed");
                        case "close" -> throw new SQLException("close failed");
                        case "setAutoCommit" -> {
                            if (Boolean.TRUE.equals(args[0])) throw new SQLException("restore failed");
                            yield null;
                        }
                        default -> null;
                    };
                });
        IllegalStateException failure = new IllegalStateException("work failed");
        TransactionManager manager = new TransactionManager(() -> connection);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> manager.executeInTransaction(conn -> { throw failure; }));

        assertEquals(failure, thrown);
        assertEquals(3, thrown.getSuppressed().length);
        assertEquals("rollback failed", thrown.getSuppressed()[0].getMessage());
        assertEquals("restore failed", thrown.getSuppressed()[1].getMessage());
        assertEquals("close failed", thrown.getSuppressed()[2].getMessage());
    }
}
