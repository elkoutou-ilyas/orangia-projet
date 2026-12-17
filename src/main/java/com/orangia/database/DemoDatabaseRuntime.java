package com.orangia.database;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Starts the private PostgreSQL instance shipped with the Windows demo. */
public final class DemoDatabaseRuntime {
    private static final String APP_DIRECTORY = "Orangia Demo";
    private static final String DB_NAME = "orangia_demo";
    private static Path dataDirectory;
    private static Path pgCtl;
    private static Path psql;

    private DemoDatabaseRuntime() { }

    /**
     * Does nothing in IDE/Maven runs. A packaged application image carries the
     * PostgreSQL runtime next to its launcher and starts it before JavaFX/DAO
     * classes are initialized.
     */
    public static synchronized void startIfBundled() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return;
        Path appDirectory = applicationDirectory();
        if (appDirectory == null) return;
        Path postgresRoot = appDirectory.resolve("postgresql");
        Path initdb = postgresRoot.resolve("bin/initdb.exe");
        pgCtl = postgresRoot.resolve("bin/pg_ctl.exe");
        psql = postgresRoot.resolve("bin/psql.exe");
        Path postgres = postgresRoot.resolve("bin/postgres.exe");
        if (!Files.isRegularFile(initdb) || !Files.isRegularFile(pgCtl)
                || !Files.isRegularFile(psql) || !Files.isRegularFile(postgres)) return;

        try {
            Path localAppData = localAppData();
            Path appData = localAppData.resolve(APP_DIRECTORY);
            Files.createDirectories(appData);
            dataDirectory = appData.resolve("postgresql-data");
            Path propertiesFile = roamingAppData().resolve(APP_DIRECTORY).resolve("db.properties");
            Files.createDirectories(propertiesFile.getParent());
            Path stateFile = appData.resolve("database-port.txt");
            boolean fresh = !Files.exists(dataDirectory);
            if (!fresh && !Files.isRegularFile(dataDirectory.resolve("PG_VERSION"))) {
                try (var entries = Files.list(dataDirectory)) {
                    if (entries.findAny().isPresent()) {
                        throw new IOException("Une initialisation PostgreSQL incomplète existe dans " + dataDirectory
                                + ". Les données n'ont pas été supprimées.");
                    }
                }
                fresh = true;
            }
            Path readyMarker = dataDirectory.resolve(".orangia-demo-ready");
            if (!fresh && !Files.isRegularFile(readyMarker)) {
                throw new IOException("La base locale de démonstration existe mais son initialisation n'est pas terminée. "
                        + "Les données n'ont pas été remplacées; utilisez la procédure de réinitialisation sécurisée.");
            }
            Files.createDirectories(dataDirectory);

            int port = readPort(stateFile);
            if (port < 0 || (!isRunning(dataDirectory) && !isPortAvailable(port))) port = availablePort();

            if (fresh) {
                run(List.of(initdb.toString(), "--pgdata=" + dataDirectory,
                        "--username=orangia_demo", "--encoding=UTF8", "--locale=C",
                        "--auth-local=trust", "--auth-host=trust", "--no-instructions"), Duration.ofMinutes(2));
            }
            writePostgresConfig(dataDirectory, port);
            Files.writeString(stateFile, Integer.toString(port), StandardCharsets.UTF_8);
            if (!isRunning(dataDirectory)) {
                run(List.of(pgCtl.toString(), "--pgdata=" + dataDirectory,
                        "--log=" + appData.resolve("postgresql.log"), "--wait", "--timeout=90", "start"),
                        Duration.ofSeconds(100));
            }

            if (fresh) initializeSchema(appDirectory, port);
            Files.writeString(propertiesFile,
                    "# Auto-generated for the private, local Orangia Demo database.\n"
                            + "db.url=jdbc:postgresql://127.0.0.1:" + port + "/" + DB_NAME + "?sslmode=disable\n"
                            + "db.user=orangia_demo\n"
                            + "db.password=\n", StandardCharsets.UTF_8);
            System.setProperty("orangia.config.file", propertiesFile.toString());
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Impossible de préparer la base locale de démonstration. "
                    + "Aucune base existante n'a été remplacée; consultez le journal PostgreSQL de l'application.", e);
        }
    }

    public static synchronized void stop() {
        if (pgCtl == null || dataDirectory == null || !isRunning(dataDirectory)) return;
        try {
            run(List.of(pgCtl.toString(), "--pgdata=" + dataDirectory, "--wait", "--timeout=30", "stop"),
                    Duration.ofSeconds(35));
        } catch (IOException e) {
            System.err.println("Impossible d'arrêter proprement PostgreSQL de démonstration: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void initializeSchema(Path appDirectory, int port) throws IOException, InterruptedException {
        run(List.of(psql.toString(), "--host=127.0.0.1", "--port=" + port, "--username=orangia_demo",
                "--dbname=postgres", "--no-psqlrc", "--set=ON_ERROR_STOP=on",
                "--command=CREATE DATABASE orangia_demo"), Duration.ofSeconds(30));
        Path migrations = appDirectory.resolve("demo-db/migrations");
        for (String name : List.of("001_schema.sql", "demo_seed.sql", "003_views.sql",
                "004_auth_audit.sql", "005_auth_alignment.sql", "010_correction_presence_detail.sql",
                "011_sauvegarde_restauration.sql", "012_pending_correction_unique.sql")) {
            Path migration = migrations.resolve(name);
            if (!Files.isRegularFile(migration)) throw new IOException("Migration de démonstration absente: " + migration);
            run(List.of(psql.toString(), "--host=127.0.0.1", "--port=" + port,
                    "--username=orangia_demo", "--dbname=" + DB_NAME, "--no-psqlrc",
                    "--set=ON_ERROR_STOP=on", "--file=" + migration), Duration.ofMinutes(2));
        }
        Files.writeString(dataDirectory.resolve(".orangia-demo-ready"), "schema=1\n", StandardCharsets.UTF_8);
    }

    private static void writePostgresConfig(Path data, int port) throws IOException {
        Path config = data.resolve("postgresql.conf");
        String previous = Files.readString(config, StandardCharsets.UTF_8);
        int previousDemoConfig = previous.lastIndexOf("\n# Orangia Demo: isolated loopback-only PostgreSQL instance");
        if (previousDemoConfig >= 0) previous = previous.substring(0, previousDemoConfig) + "\n";
        String settings = "\n# Orangia Demo: isolated loopback-only PostgreSQL instance\n"
                + "listen_addresses = '127.0.0.1'\nport = " + port + "\n"
                + "unix_socket_directories = ''\nmax_connections = 40\nshared_buffers = '64MB'\n"
                + "logging_collector = on\nlog_directory = 'log'\nlog_filename = 'postgresql-%Y-%m-%d.log'\n";
        Files.writeString(config, previous + settings,
                StandardCharsets.UTF_8);
    }

    private static boolean isRunning(Path data) {
        try {
            Result result = execute(List.of(pgCtl.toString(), "--pgdata=" + data, "status"), Duration.ofSeconds(10));
            return result.code == 0 && !result.timedOut;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            return false;
        }
    }

    private static int readPort(Path file) {
        try {
            int port = Integer.parseInt(Files.readString(file, StandardCharsets.UTF_8).trim());
            return port > 1024 && port < 65536 ? port : -1;
        } catch (IOException | NumberFormatException e) { return -1; }
    }

    private static int availablePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 0, java.net.InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    private static boolean isPortAvailable(int port) {
        try (ServerSocket ignored = new ServerSocket(port, 0, java.net.InetAddress.getByName("127.0.0.1"))) {
            return true;
        } catch (IOException e) { return false; }
    }

    private static Path applicationDirectory() {
        try {
            Path location = Path.of(DemoDatabaseRuntime.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI()).toAbsolutePath();
            Path app = Files.isDirectory(location) ? location : location.getParent();
            return app != null && Files.isDirectory(app.resolve("postgresql")) ? app : null;
        } catch (Exception e) { return null; }
    }

    private static Path localAppData() {
        String value = System.getenv("LOCALAPPDATA");
        return value == null || value.isBlank() ? Path.of(System.getProperty("user.home"), "AppData", "Local")
                : Path.of(value);
    }

    private static Path roamingAppData() {
        String value = System.getenv("APPDATA");
        return value == null || value.isBlank() ? Path.of(System.getProperty("user.home"), "AppData", "Roaming")
                : Path.of(value);
    }

    private static void run(List<String> command, Duration timeout) throws IOException, InterruptedException {
        Result result = execute(command, timeout);
        if (result.timedOut || result.code != 0) {
            throw new IOException("Échec d'une commande PostgreSQL (code " + result.code + "): " + result.output);
        }
    }

    private static Result execute(List<String> command, Duration timeout) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(new ArrayList<>(command));
        Path bin = Path.of(command.getFirst()).getParent();
        String path = builder.environment().getOrDefault("PATH", "");
        builder.environment().put("PATH", bin + java.io.File.pathSeparator + path);
        Path outputFile = Files.createTempFile(localAppData(), "orangia-postgres-", ".log");
        builder.redirectErrorStream(true);
        builder.redirectOutput(outputFile.toFile());
        Process process = builder.start();
        try {
            boolean done = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!done) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            String output = Files.readString(outputFile, StandardCharsets.UTF_8);
            return new Result(done ? process.exitValue() : -1, output, !done);
        } finally {
            Files.deleteIfExists(outputFile);
        }
    }

    private record Result(int code, String output, boolean timedOut) { }
}
