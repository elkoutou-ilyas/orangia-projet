package com.orangia.service;

import com.orangia.dao.interfaces.SauvegardeDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.ParametreSysteme;
import com.orangia.model.RestaurationSauvegarde;
import com.orangia.model.Role;
import com.orangia.model.Sauvegarde;
import com.orangia.model.Utilisateur;
import com.orangia.util.PostgresProcessExecutor;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Admin-only PostgreSQL backup/restore workflow. Commands run without a shell. */
public class SauvegardeService implements AutoCloseable {
    public record DatabaseOptions(String jdbcUrl, String user, String password) {
        public DatabaseOptions {
            Objects.requireNonNull(jdbcUrl); Objects.requireNonNull(user); Objects.requireNonNull(password);
        }
    }

    private static final String BACKUP_DIR = "BACKUP_DIRECTORY";
    private static final String RETENTION_DAYS = "DUREE_RETENTION_SAUVEGARDE_JOURS";
    private static final int DEFAULT_RETENTION_DAYS = 7;
    private static final Duration BACKUP_TIMEOUT = Duration.ofMinutes(20);
    private static final Duration RESTORE_TIMEOUT = Duration.ofMinutes(30);
    private static final Pattern VERSION = Pattern.compile("(?:PostgreSQL|pg_dump|pg_restore)\\)\\s+(\\d+)(?:\\.|\\s)", Pattern.CASE_INSENSITIVE);

    private final SauvegardeDAO dao;
    private final ParametreSystemeService parametres;
    private final JournalActionService journal;
    private final PostgresProcessExecutor processes;
    private final DatabaseOptions database;
    private final java.util.function.Supplier<Integer> serverMajorVersion;
    private final Function<String, Path> toolLocator;
    private final ReentrantLock operationLock = new ReentrantLock();
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean schedulerStarted = new AtomicBoolean();

    public SauvegardeService(SauvegardeDAO dao, ParametreSystemeService parametres,
                             JournalActionService journal, PostgresProcessExecutor processes,
                             DatabaseOptions database, java.util.function.Supplier<Integer> serverMajorVersion) {
        this(dao, parametres, journal, processes, database, serverMajorVersion, null);
    }

    public SauvegardeService(SauvegardeDAO dao, ParametreSystemeService parametres,
                             JournalActionService journal, PostgresProcessExecutor processes,
                             DatabaseOptions database, java.util.function.Supplier<Integer> serverMajorVersion,
                             Function<String, Path> toolLocator) {
        this.dao = Objects.requireNonNull(dao);
        this.parametres = Objects.requireNonNull(parametres);
        this.journal = Objects.requireNonNull(journal);
        this.processes = Objects.requireNonNull(processes);
        this.database = Objects.requireNonNull(database);
        this.serverMajorVersion = Objects.requireNonNull(serverMajorVersion);
        this.toolLocator = toolLocator;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "orangia-sauvegarde-quotidienne"); thread.setDaemon(true); return thread;
        });
    }

    public List<Sauvegarde> historique(Utilisateur acteur) { exigerAdmin(acteur); return dao.findAll(); }
    public List<RestaurationSauvegarde> historiqueRestaurations(Utilisateur acteur) { exigerAdmin(acteur); return dao.findRestaurations(); }

    public Sauvegarde sauvegardeManuelle(Utilisateur acteur) {
        exigerAdmin(acteur);
        return executerSauvegarde(Sauvegarde.Type.MANUELLE, acteur.getIdUtilisateur());
    }

    public Sauvegarde sauvegardeAutomatiqueDuJour() {
        LocalDate aujourdhui = LocalDate.now();
        if (dao.hasSuccessfulAutomaticOn(aujourdhui)) return null;
        return executerSauvegarde(Sauvegarde.Type.AUTOMATIQUE, null);
    }

    private Sauvegarde executerSauvegarde(Sauvegarde.Type type, Long declencheePar) {
        if (!operationLock.tryLock()) throw new IllegalStateException("Une opération de sauvegarde/restauration est déjà en cours.");
        Sauvegarde ligne = null;
        Path fichier = null;
        try {
            Path repertoire = repertoireSauvegarde();
            Files.createDirectories(repertoire);
            if (!Files.isDirectory(repertoire) || !Files.isWritable(repertoire))
                throw new IllegalArgumentException("Le dossier de sauvegarde n'est pas accessible en écriture.");
            String nom = "orangia-" + type.name().toLowerCase() + "-" + OffsetDateTime.now().toInstant().toEpochMilli()
                    + "-" + java.util.UUID.randomUUID() + ".dump";
            fichier = repertoire.resolve(nom).normalize();
            verifierDansDossier(fichier, repertoire);
            ligne = dao.save(new Sauvegarde(null, nom, fichier.toString(), type.name(), Sauvegarde.Etat.EN_COURS.name(),
                    null, OffsetDateTime.now(), null, null, declencheePar));
            Path dump = resolveExecutable("pg_dump", "ORANGIA_PG_DUMP");
            verifierVersion(dump, "pg_dump");
            DbTarget target = lireTarget();
            List<String> args = new ArrayList<>(List.of("--host", target.host(), "--port", String.valueOf(target.port()),
                    "--username", database.user(), "--format=custom", "--no-password", "--file", fichier.toString(), target.db()));
            PostgresProcessExecutor.Result result = processes.execute(dump, args, database.password(), BACKUP_TIMEOUT);
            if (result.timedOut()) throw new IllegalStateException("La sauvegarde a dépassé le délai maximal.");
            if (result.exitCode() != 0) throw new IllegalStateException(messageProcess(result.stderr(), "pg_dump a échoué."));
            if (!Files.isRegularFile(fichier, LinkOption.NOFOLLOW_LINKS) || Files.size(fichier) == 0)
                throw new IllegalStateException("pg_dump a terminé sans produire un fichier valide.");
            ligne = new Sauvegarde(ligne.id(), ligne.nomFichier(), ligne.cheminFichier(), ligne.type(),
                    Sauvegarde.Etat.REUSSIE.name(), Files.size(fichier), ligne.dateDebut(), OffsetDateTime.now(), null, declencheePar);
            dao.update(ligne);
            journal.logAction(declencheePar, null, "SAUVEGARDE_CREEE", "ADMIN", "SAUVEGARDE", ligne.id(),
                    "Sauvegarde PostgreSQL terminée.", null, Map.of("type", type.name(), "fichier", nom,
                            "tailleOctets", Files.size(fichier)), JournalActionService.RESULTAT_SUCCES, null);
            appliquerRetention();
            return ligne;
        } catch (Exception e) {
            if (ligne != null) {
                Sauvegarde echouee = new Sauvegarde(ligne.id(), ligne.nomFichier(), ligne.cheminFichier(), ligne.type(),
                        Sauvegarde.Etat.ECHOUEE.name(), safeSize(fichier), ligne.dateDebut(), OffsetDateTime.now(),
                        messageSecurise(e), declencheePar);
                try { dao.update(echouee); } catch (RuntimeException ignored) { }
                if (declencheePar != null) {
                    try { journal.logAction(declencheePar, null, "SAUVEGARDE_ECHOUEE", "ADMIN", "SAUVEGARDE",
                            ligne.id(), "Échec de sauvegarde PostgreSQL.", null, null,
                            JournalActionService.RESULTAT_ECHEC, messageSecurise(e)); } catch (RuntimeException ignored) { }
                }
            }
            if (e instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException(messageSecurise(e), e);
        } finally { operationLock.unlock(); }
    }

    public RestaurationSauvegarde restaurer(Long idSauvegarde, Utilisateur acteur, boolean confirmationExplicite) {
        exigerAdmin(acteur);
        if (!confirmationExplicite) throw new AuthorizationException("Une confirmation explicite est obligatoire avant restauration.");
        if (!operationLock.tryLock()) throw new IllegalStateException("Une opération de sauvegarde/restauration est déjà en cours.");
        Sauvegarde sauvegarde = null;
        RestaurationSauvegarde tentative = null;
        boolean commandeRestaurationReussie = false;
        try {
            DbTarget target = lireTarget();
            verifierCibleRestauration(target);
            sauvegarde = dao.findById(idSauvegarde).orElseThrow(() -> new IllegalArgumentException("Sauvegarde introuvable."));
            if (!Sauvegarde.Etat.REUSSIE.name().equals(sauvegarde.etat())) throw new IllegalArgumentException("Seules les sauvegardes réussies peuvent être restaurées.");
            Path repertoire = repertoireSauvegarde();
            Path fichier = Path.of(sauvegarde.cheminFichier()).toAbsolutePath().normalize();
            verifierDansDossier(fichier, repertoire);
            if (!Files.isRegularFile(fichier, LinkOption.NOFOLLOW_LINKS) || !Files.isReadable(fichier) || Files.size(fichier) == 0)
                throw new IllegalArgumentException("Le fichier de sauvegarde est absent, vide ou inaccessible.");
            Path restore = resolveExecutable("pg_restore", "ORANGIA_PG_RESTORE");
            verifierVersion(restore, "pg_restore");
            PostgresProcessExecutor.Result inspect = processes.execute(restore, List.of("--list", fichier.toString()), database.password(), Duration.ofSeconds(30));
            if (inspect.timedOut() || inspect.exitCode() != 0) throw new IllegalArgumentException("Le fichier n'est pas une archive pg_restore valide.");
            tentative = dao.saveRestauration(new RestaurationSauvegarde(null, sauvegarde.id(), acteur.getIdUtilisateur(),
                    "EN_COURS", OffsetDateTime.now(), null, null));
            List<String> args = List.of("--clean", "--if-exists", "--no-owner", "--exit-on-error", "--host", target.host(),
                    "--port", String.valueOf(target.port()), "--username", database.user(), "--dbname", target.db(), fichier.toString());
            PostgresProcessExecutor.Result result = processes.execute(restore, args, database.password(), RESTORE_TIMEOUT);
            if (result.timedOut()) throw new IllegalStateException("La restauration a dépassé le délai maximal.");
            if (result.exitCode() != 0) throw new IllegalStateException(messageProcess(result.stderr(), "pg_restore a échoué."));
            commandeRestaurationReussie = true;
            tentative = new RestaurationSauvegarde(tentative.id(), sauvegarde.id(), acteur.getIdUtilisateur(),
                    "REUSSIE", tentative.debut(), OffsetDateTime.now(), null);
            dao.updateRestauration(tentative);
            try {
                journal.logAction(acteur.getIdUtilisateur(), null, "RESTAURATION_TERMINEE", "ADMIN", "SAUVEGARDE",
                        sauvegarde.id(), "Restauration PostgreSQL terminée.", null,
                        Map.of("fichier", sauvegarde.nomFichier()), JournalActionService.RESULTAT_SUCCES, null);
            } catch (RuntimeException auditFailure) {
                tentative = new RestaurationSauvegarde(tentative.id(), tentative.idSauvegarde(), tentative.idUtilisateur(),
                        tentative.etat(), tentative.debut(), tentative.fin(),
                        "Restauration effectuée; journal d'audit indisponible.");
                try { dao.updateRestauration(tentative); } catch (RuntimeException ignored) { }
            }
            return tentative;
        } catch (Exception e) {
            if (tentative != null && !commandeRestaurationReussie) {
                tentative = new RestaurationSauvegarde(tentative.id(), tentative.idSauvegarde(), tentative.idUtilisateur(),
                        "ECHOUEE", tentative.debut(), OffsetDateTime.now(), messageSecurise(e));
                try { dao.updateRestauration(tentative); } catch (RuntimeException ignored) { }
            }
            if (commandeRestaurationReussie)
                throw new IllegalStateException("pg_restore s'est terminé correctement, mais le résultat n'a pas pu être enregistré; vérifiez la base restaurée.", e);
            if (e instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException(messageSecurise(e), e);
        } finally { operationLock.unlock(); }
    }

    public void demarrerSauvegardeAutomatique() {
        if (!schedulerStarted.compareAndSet(false, true)) return;
        Runnable travail = () -> {
            try { sauvegardeAutomatiqueDuJour(); } catch (RuntimeException ignored) { /* persisted as failed when possible */ }
        };
        scheduler.execute(travail);
        scheduler.scheduleAtFixedRate(travail, 24, 24, TimeUnit.HOURS);
    }

    private void appliquerRetention() {
        int retentionDays = parametres.listerTous().stream().filter(p -> RETENTION_DAYS.equals(p.getCle()))
                .map(ParametreSysteme::getValeur).mapToInt(SauvegardeService::lireJoursRetention)
                .findFirst().orElse(DEFAULT_RETENTION_DAYS);
        OffsetDateTime dateLimite = OffsetDateTime.now().minusDays(retentionDays);
        Path dossier = repertoireSauvegarde();
        List<Sauvegarde> expired = dao.findSuccessful().stream()
                .filter(s -> Sauvegarde.Etat.REUSSIE.name().equals(s.etat()))
                .filter(s -> s.dateDebut() != null && s.dateDebut().isBefore(dateLimite))
                .toList();
        for (Sauvegarde ancienne : expired) {
            try {
                if (dao.isUsedByRestoration(ancienne.id())) continue;
                Path path = Path.of(ancienne.cheminFichier()).toAbsolutePath().normalize();
                verifierDansDossier(path, dossier);
                if (Files.isSymbolicLink(path)) continue;
                Files.deleteIfExists(path);
                if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) dao.delete(ancienne.id());
            } catch (IOException | RuntimeException ignored) { /* retain metadata on cleanup failure */ }
        }
    }

    private static int lireJoursRetention(String valeur) {
        try { return Math.max(1, Math.min(Integer.parseInt(valeur), 30)); }
        catch (RuntimeException ignored) { return DEFAULT_RETENTION_DAYS; }
    }

    private Path repertoireSauvegarde() {
        String configured = parametres.listerTous().stream().filter(p -> BACKUP_DIR.equals(p.getCle()))
                .map(ParametreSysteme::getValeur).filter(v -> v != null && !v.isBlank()).findFirst().orElse("~/Orangia/backups/");
        String expanded = configured.startsWith("~") ? System.getProperty("user.home") + configured.substring(1) : configured;
        return Path.of(expanded).toAbsolutePath().normalize();
    }

    private static void verifierDansDossier(Path fichier, Path dossier) throws IOException {
        Path base = dossier.toAbsolutePath().normalize();
        Path normalized = fichier.toAbsolutePath().normalize();
        if (!normalized.startsWith(base) || normalized.equals(base)) throw new IllegalArgumentException("Chemin de sauvegarde hors du dossier configuré.");
        if (Files.exists(normalized, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(normalized))
            throw new IllegalArgumentException("Les liens symboliques ne sont pas acceptés pour les sauvegardes.");
    }

    private Path executable(String binary, String envKey) {
        String configured = System.getenv(envKey);
        if (configured != null && !configured.isBlank()) {
            Path path = Path.of(configured).toAbsolutePath().normalize();
            if (Files.isRegularFile(path) && Files.isExecutable(path)) return path;
            throw new IllegalStateException("Le chemin configuré pour " + binary + " n'est pas exécutable.");
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) for (String directory : pathEnv.split(Pattern.quote(java.io.File.pathSeparator))) {
            for (String name : List.of(binary, binary + ".exe")) {
                Path candidate = Path.of(directory).resolve(name);
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) return candidate.toAbsolutePath().normalize();
            }
        }
        throw new IllegalStateException(binary + " est absent. Configurez " + envKey + " ou installez les outils client PostgreSQL.");
    }

    private Path resolveExecutable(String binary, String envKey) {
        return toolLocator == null ? executable(binary, envKey) : Objects.requireNonNull(toolLocator.apply(binary));
    }

    private void verifierVersion(Path executable, String label) throws IOException, InterruptedException {
        PostgresProcessExecutor.Result result = processes.execute(executable, List.of("--version"), null, Duration.ofSeconds(10));
        if (result.exitCode() != 0 || result.timedOut()) throw new IllegalStateException("Impossible de vérifier la version de " + label + ".");
        Matcher matcher = VERSION.matcher(result.stderr());
        if (!matcher.find()) throw new IllegalStateException("La version de " + label + " n'est pas reconnue.");
        int toolMajor = Integer.parseInt(matcher.group(1));
        int serverMajor = serverMajorVersion.get();
        if (toolMajor < serverMajor)
            throw new IllegalStateException(label + " v" + toolMajor + " ne peut pas traiter le serveur PostgreSQL v" + serverMajor + ".");
    }

    private DbTarget lireTarget() {
        String url = database.jdbcUrl();
        if (!url.startsWith("jdbc:postgresql://")) throw new IllegalArgumentException("URL PostgreSQL non prise en charge.");
        URI uri = URI.create(url.substring("jdbc:".length()));
        String path = uri.getPath();
        if (uri.getHost() == null || path == null || path.length() < 2) throw new IllegalArgumentException("URL PostgreSQL incomplète.");
        String db = URLDecoder.decode(path.substring(1), StandardCharsets.UTF_8);
        return new DbTarget(uri.getHost(), uri.getPort() < 0 ? 5432 : uri.getPort(), db);
    }

    private static void verifierCibleRestauration(DbTarget target) {
        if ("orangia".equalsIgnoreCase(target.db()) || "orangia_test".equalsIgnoreCase(target.db()))
            throw new AuthorizationException("La restauration est désactivée pour les bases protégées orangia et orangia_test.");
    }

    private static String messageProcess(String stderr, String fallback) {
        if (stderr == null || stderr.isBlank()) return fallback;
        String safe = stderr.replaceAll("(?i)(password|passwd|pwd)=\\S+", "$1=[redacted]").trim();
        return safe.length() > 800 ? safe.substring(0, 800) : safe;
    }
    private static String messageSecurise(Exception e) { return messageProcess(e.getMessage(), "Opération PostgreSQL échouée."); }
    private static Long safeSize(Path path) { try { return path != null && Files.exists(path) ? Files.size(path) : null; } catch (IOException e) { return null; } }
    private static void exigerAdmin(Utilisateur acteur) { if (acteur == null || acteur.getRole() != Role.ADMINISTRATEUR) throw new AuthorizationException("Action réservée à l'Administrateur."); }
    @Override public void close() {
        scheduler.shutdownNow();
        try { scheduler.awaitTermination(5, TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
    private record DbTarget(String host, int port, String db) { }
}
