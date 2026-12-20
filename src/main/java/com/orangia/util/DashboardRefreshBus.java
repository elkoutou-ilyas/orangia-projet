package com.orangia.util;

import javafx.application.Platform;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bus léger de notification pour rafraîchir automatiquement les tableaux de bord
 * dès qu'une action métier modifie la base de données.
 */
public final class DashboardRefreshBus {

    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private DashboardRefreshBus() {
    }

    public static AutoCloseable subscribe(Runnable listener) {
        if (listener == null) return () -> {};
        LISTENERS.add(listener);
        return () -> LISTENERS.remove(listener);
    }

    public static void notifyDataChanged() {
        for (Runnable listener : LISTENERS) {
            try {
                if (Platform.isFxApplicationThread()) {
                    listener.run();
                } else {
                    Platform.runLater(listener);
                }
            } catch (IllegalStateException toolkitNotInitialized) {
                // In unit tests without JavaFX toolkit, run listener directly.
                listener.run();
            }
        }
    }
}
