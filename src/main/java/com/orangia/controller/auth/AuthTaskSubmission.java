package com.orangia.controller.auth;

import com.orangia.util.DatabaseTaskRunner;
import javafx.concurrent.Task;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Submits authentication work and clears captured secret arrays on every exit path. */
final class AuthTaskSubmission {
    private AuthTaskSubmission() {}

    static <T> Task<T> submit(DatabaseTaskRunner runner,
                              Callable<T> operation,
                              Consumer<T> onSuccess,
                              Consumer<Throwable> onFailure,
                              char[]... secrets) {
        try {
            Task<T> task = runner.submit(() -> {
                try {
                    return operation.call();
                } finally {
                    clear(secrets);
                }
            }, onSuccess, onFailure);
            if (task == null) clear(secrets);
            return task;
        } catch (RuntimeException e) {
            clear(secrets);
            throw e;
        }
    }

    static void clear(char[]... secrets) {
        for (char[] secret : secrets) {
            if (secret != null) Arrays.fill(secret, '\0');
        }
    }
}
