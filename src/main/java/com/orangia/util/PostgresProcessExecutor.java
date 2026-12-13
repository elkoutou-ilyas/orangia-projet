package com.orangia.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Starts PostgreSQL utilities without a shell and never includes environment secrets in diagnostics. */
public class PostgresProcessExecutor {
    public record Result(int exitCode, String stderr, boolean timedOut) { }

    @FunctionalInterface
    public interface CommandRunner {
        Result execute(List<String> arguments, Map<String, String> environment, Duration timeout)
                throws IOException, InterruptedException;
    }

    private final CommandRunner commandRunner;

    public PostgresProcessExecutor() { this(PostgresProcessExecutor::runProcess); }
    public PostgresProcessExecutor(CommandRunner commandRunner) {
        this.commandRunner = java.util.Objects.requireNonNull(commandRunner);
    }

    public Result execute(Path executable, List<String> arguments, String password, Duration timeout)
            throws IOException, InterruptedException {
        java.util.ArrayList<String> command = new java.util.ArrayList<>();
        command.add(executable.toString()); command.addAll(arguments);
        return commandRunner.execute(List.copyOf(command), password == null ? Map.of() : Map.of("PGPASSWORD", password), timeout);
    }

    private static Result runProcess(List<String> command, Map<String, String> environment, Duration timeout)
            throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.environment().putAll(environment);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        AtomicReference<byte[]> errorBytes = new AtomicReference<>(new byte[0]);
        Thread errorReader = Thread.ofVirtual().start(() -> {
            try (var stream = process.getInputStream()) { errorBytes.set(stream.readAllBytes()); }
            catch (IOException ignored) { }
        });
        boolean done = false;
        try {
            done = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!done) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            errorReader.join(5000);
            String stderr = new String(errorBytes.get(), StandardCharsets.UTF_8);
            return new Result(done ? process.exitValue() : -1, stderr, !done);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
