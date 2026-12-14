package com.orangia.util;

import javafx.concurrent.Task;
import javafx.concurrent.WorkerStateEvent;
import javafx.application.Platform;
import javafx.scene.Node;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.event.EventHandler;
import java.util.function.Consumer;

/** Runs screen database work off the JavaFX thread and defers screen resource
 * cleanup until every submitted operation has completed. */
public final class DatabaseTaskRunner implements AutoCloseable {
    private final Executor executor;
    private final List<AutoCloseable> resources = new ArrayList<>();
    private volatile int activeTasks;
    private volatile boolean closeRequested;
    private Node viewRoot;
    private boolean rootWasDisabled;

    public DatabaseTaskRunner(Executor executor) {
        this.executor = Objects.requireNonNull(executor, "executor obligatoire");
    }

    public synchronized void own(AutoCloseable resource) {
        AutoCloseable owned = Objects.requireNonNull(resource, "resource obligatoire");
        if (closeRequested) {
            try { owned.close(); }
            catch (Exception e) { System.err.println("Erreur lors de la fermeture d'une ressource d'écran : " + e.getMessage()); }
            return;
        }
        resources.add(owned);
    }

    public void attachView(Node root) {
        viewRoot = Objects.requireNonNull(root, "root obligatoire");
        rootWasDisabled = root.isDisable();
        if (activeTasks > 0) root.setDisable(true);
    }

    public synchronized <T> Task<T> submit(Callable<T> operation, Consumer<T> onSuccess,
                              Consumer<Throwable> onFailure) {
        if (closeRequested) throw new IllegalStateException("L'écran est déjà fermé.");
        if (activeTasks > 0) {
            if (onFailure != null) Platform.runLater(() -> {
                if (!closeRequested) onFailure.accept(
                        new IllegalStateException("Une opération est déjà en cours sur cet écran."));
            });
            return null;
        }
        AtomicBoolean workReleased = new AtomicBoolean();
        Runnable releaseWork = () -> {
            if (workReleased.compareAndSet(false, true)) finishWork();
        };
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception {
                try { return operation.call(); }
                finally { releaseWork.run(); }
            }
        };
        activeTasks++;
        if (viewRoot != null) viewRoot.setDisable(true);
        task.setOnSucceeded(event -> {
            try {
                if (!closeRequested && onSuccess != null) onSuccess.accept(task.getValue());
            } finally {
                restoreViewIfIdle();
            }
        });
        task.setOnFailed(event -> {
            try {
                if (!closeRequested && onFailure != null) onFailure.accept(task.getException());
            } finally {
                restoreViewIfIdle();
            }
        });
        task.setOnCancelled(event -> restoreViewIfIdle());
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } finally {
                    releaseWork.run();
                    if (!closeRequested) Platform.runLater(this::restoreViewIfIdle);
                }
            });
        } catch (RuntimeException e) {
            activeTasks--;
            if (activeTasks == 0 && closeRequested) closeResourcesIfIdle();
            restoreViewIfIdle();
            throw e;
        }
        return task;
    }

    /** Submit a preconfigured JavaFX Task while preserving its handlers and
     * suppressing view callbacks after its screen has closed. */
    public synchronized void execute(Task<?> task) {
        if (closeRequested) throw new IllegalStateException("L'écran est déjà fermé.");
        Objects.requireNonNull(task, "task obligatoire");
        activeTasks++;
        if (viewRoot != null) viewRoot.setDisable(true);
        EventHandler<WorkerStateEvent> succeeded = task.getOnSucceeded();
        EventHandler<WorkerStateEvent> failed = task.getOnFailed();
        EventHandler<WorkerStateEvent> cancelled = task.getOnCancelled();
        task.setOnSucceeded(event -> {
            try { if (!closeRequested && succeeded != null) succeeded.handle(event); }
            finally { restoreViewIfIdle(); }
        });
        task.setOnFailed(event -> {
            try { if (!closeRequested && failed != null) failed.handle(event); }
            finally { restoreViewIfIdle(); }
        });
        task.setOnCancelled(event -> {
            try { if (!closeRequested && cancelled != null) cancelled.handle(event); }
            finally { restoreViewIfIdle(); }
        });
        try {
            executor.execute(() -> {
                try { task.run(); }
                finally {
                    finishWork();
                    if (!closeRequested) Platform.runLater(this::restoreViewIfIdle);
                }
            });
        } catch (RuntimeException e) {
            activeTasks--;
            if (activeTasks == 0 && closeRequested) closeResourcesIfIdle();
            restoreViewIfIdle();
            throw e;
        }
    }

    @Override
    public synchronized void close() {
        closeRequested = true;
        closeResourcesIfIdle();
    }

    private synchronized void finishWork() {
        activeTasks--;
        closeResourcesIfIdle();
    }

    private void restoreViewIfIdle() {
        if (activeTasks == 0 && !closeRequested && viewRoot != null) viewRoot.setDisable(rootWasDisabled);
    }

    private synchronized void closeResourcesIfIdle() {
        if (!closeRequested || activeTasks != 0) return;
        for (AutoCloseable resource : resources) {
            try {
                resource.close();
            } catch (Exception e) {
                System.err.println("Erreur lors de la fermeture d'une ressource d'écran : " + e.getMessage());
            }
        }
        resources.clear();
    }
}
