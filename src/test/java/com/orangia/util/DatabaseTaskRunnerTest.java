package com.orangia.util;

import org.junit.jupiter.api.Test;
import javafx.concurrent.Task;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatabaseTaskRunnerTest {

    @Test
    void closesResourceRegisteredAfterScopeWasClosed() {
        DatabaseTaskRunner runner = new DatabaseTaskRunner(Runnable::run);
        AtomicInteger closeCount = new AtomicInteger();

        runner.close();
        runner.own(closeCount::incrementAndGet);

        assertEquals(1, closeCount.get());
    }

    @Test
    void releasesResourceWhenQueuedTaskIsCancelledBeforeItStarts() {
        QueuedExecutor executor = new QueuedExecutor();
        DatabaseTaskRunner runner = new DatabaseTaskRunner(executor);
        AtomicInteger closeCount = new AtomicInteger();
        runner.own(closeCount::incrementAndGet);
        Task<String> task = runner.submit(() -> "not run", null, null);

        runner.close();
        try {
            task.cancel(true);
        } catch (IllegalStateException ignored) {
            // A JavaFX toolkit is not running in this headless unit test.
        }
        assertEquals(0, closeCount.get());

        executor.runNext();

        assertEquals(1, closeCount.get());
    }

    private static final class QueuedExecutor implements Executor {
        private Runnable work;

        @Override
        public synchronized void execute(Runnable command) {
            work = command;
        }

        synchronized void runNext() {
            if (work == null) throw new AssertionError("No queued operation was submitted.");
            Runnable queued = work;
            work = null;
            try {
                queued.run();
            } catch (IllegalStateException ignored) {
                // No JavaFX toolkit is available for Task event delivery.
            }
        }
    }
}
