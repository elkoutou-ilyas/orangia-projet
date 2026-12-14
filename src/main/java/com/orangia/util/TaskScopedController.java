package com.orangia.util;

/** Implemented by FXML controllers that perform work through a screen scope. */
public interface TaskScopedController {
    void setDatabaseTaskRunner(DatabaseTaskRunner taskRunner);
}
