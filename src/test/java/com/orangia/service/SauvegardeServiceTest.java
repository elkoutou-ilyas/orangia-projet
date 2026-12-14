package com.orangia.service;

import com.orangia.dao.interfaces.SauvegardeDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Role;
import com.orangia.model.ParametreSysteme;
import com.orangia.model.Sauvegarde;
import com.orangia.model.Utilisateur;
import com.orangia.util.PostgresProcessExecutor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class SauvegardeServiceTest {
    private SauvegardeService service;

    @TempDir Path tempDir;

    @AfterEach
    void fermerService() {
        if (service != null) service.close();
    }

    @Test
    void seulsLesAdministrateursPeuventLireHistorique() {
        SauvegardeDAO dao = mock(SauvegardeDAO.class);
        service = service(dao, mock(ParametreSystemeService.class));
        Utilisateur responsable = new Utilisateur();
        responsable.setRole(Role.RESPONSABLE);

        assertThrows(AuthorizationException.class, () -> service.historique(responsable));
        verifyNoInteractions(dao);
    }

    @Test
    void restaurationSansConfirmationEstRefuseeAvantAccesAuDao() {
        SauvegardeDAO dao = mock(SauvegardeDAO.class);
        service = service(dao, mock(ParametreSystemeService.class));

        assertThrows(AuthorizationException.class, () -> service.restaurer(12L, admin(), false));
        verifyNoInteractions(dao);
    }

    @Test
    void restaurationEstBloqueeParLeServiceSurLesBasesProtegees() {
        for (String db : List.of("orangia", "orangia_test", "ORANGIA_TEST")) {
            SauvegardeDAO dao = mock(SauvegardeDAO.class);
            PostgresProcessExecutor runner = new PostgresProcessExecutor((args, env, timeout) -> {
                throw new AssertionError("Aucun processus PostgreSQL ne doit être lancé pour une base protégée.");
            });
            service = new SauvegardeService(dao, mock(ParametreSystemeService.class),
                    mock(JournalActionService.class), runner,
                    new SauvegardeService.DatabaseOptions("jdbc:postgresql://localhost:5432/" + db, "u", "secret"),
                    () -> 17, binary -> tempDir.resolve(binary));

            assertThrows(AuthorizationException.class, () -> service.restaurer(12L, admin(), true));
            verifyNoInteractions(dao);
            service.close();
            service = null;
        }
    }

    @Test
    void sauvegardeAutomatiqueDuJourEstIgnoreeSiDejaReussie() {
        SauvegardeDAO dao = mock(SauvegardeDAO.class);
        when(dao.hasSuccessfulAutomaticOn(any(LocalDate.class))).thenReturn(true);
        service = service(dao, mock(ParametreSystemeService.class));

        assertNull(service.sauvegardeAutomatiqueDuJour());
        verify(dao).hasSuccessfulAutomaticOn(any(LocalDate.class));
        verify(dao, never()).save(any());
    }

    @Test
    void sauvegardeManuelleUtiliseUnRunnerMockeEtEnregistreLesMetadonnees() throws Exception {
        SauvegardeDAO dao = mock(SauvegardeDAO.class);
        ParametreSystemeService params = mock(ParametreSystemeService.class);
        when(params.listerTous()).thenReturn(List.of(parametre("BACKUP_DIRECTORY", tempDir.toString()),
                parametre("DUREE_RETENTION_SAUVEGARDE_JOURS", "7")));
        when(dao.save(any())).thenAnswer(call -> {
            Sauvegarde s = call.getArgument(0);
            return new Sauvegarde(3L, s.nomFichier(), s.cheminFichier(), s.type(), s.etat(), s.tailleOctets(),
                    s.dateDebut(), s.dateFin(), s.messageErreur(), s.declencheePar());
        });
        PostgresProcessExecutor runner = new PostgresProcessExecutor((args, env, timeout) -> {
            assertTrue(!args.contains("secret"));
            if (args.get(1).equals("--version")) {
                assertTrue(!env.containsKey("PGPASSWORD"));
                return new PostgresProcessExecutor.Result(0, "pg_dump (PostgreSQL) 17.5", false);
            }
            assertEquals("secret", env.get("PGPASSWORD"));
            int fileArg = args.indexOf("--file");
            Files.write(Path.of(args.get(fileArg + 1)), new byte[]{1, 2, 3});
            return new PostgresProcessExecutor.Result(0, "", false);
        });
        service = new SauvegardeService(dao, params, mock(JournalActionService.class), runner,
                new SauvegardeService.DatabaseOptions("jdbc:postgresql://localhost:5432/orangia", "u", "secret"),
                () -> 17, binary -> tempDir.resolve(binary));

        Sauvegarde result = service.sauvegardeManuelle(admin());

        assertEquals(Sauvegarde.Etat.REUSSIE.name(), result.etat());
        assertEquals(3L, result.tailleOctets());
        assertTrue(Files.exists(Path.of(result.cheminFichier())));
        verify(dao).update(result);
    }

    @Test
    void echecDePgDumpEstMarqueCommeEchoueSansExposerLeMotDePasse() {
        SauvegardeDAO dao = mock(SauvegardeDAO.class);
        ParametreSystemeService params = mock(ParametreSystemeService.class);
        when(params.listerTous()).thenReturn(List.of(parametre("BACKUP_DIRECTORY", tempDir.toString())));
        when(dao.save(any())).thenAnswer(call -> {
            Sauvegarde s = call.getArgument(0);
            return new Sauvegarde(9L, s.nomFichier(), s.cheminFichier(), s.type(), s.etat(), s.tailleOctets(),
                    s.dateDebut(), s.dateFin(), s.messageErreur(), s.declencheePar());
        });
        AtomicReference<Sauvegarde> miseAJour = new AtomicReference<>();
        doAnswer(call -> { miseAJour.set(call.getArgument(0)); return null; }).when(dao).update(any());
        PostgresProcessExecutor runner = new PostgresProcessExecutor((args, env, timeout) -> {
            if (args.get(1).equals("--version")) return new PostgresProcessExecutor.Result(0, "pg_dump (PostgreSQL) 17.5", false);
            return new PostgresProcessExecutor.Result(1, "password=secret", false);
        });
        service = new SauvegardeService(dao, params, mock(JournalActionService.class), runner,
                new SauvegardeService.DatabaseOptions("jdbc:postgresql://localhost:5432/orangia", "u", "secret"),
                () -> 17, binary -> tempDir.resolve(binary));

        assertThrows(IllegalStateException.class, () -> service.sauvegardeManuelle(admin()));

        assertEquals(Sauvegarde.Etat.ECHOUEE.name(), miseAJour.get().etat());
        assertFalse(miseAJour.get().messageErreur().contains("secret"));
    }

    @Test
    void retentionSupprimeLesSauvegardesPlusAnciennesQueLaDureeEtProtegeLesReferences() throws Exception {
        SauvegardeDAO dao = mock(SauvegardeDAO.class);
        ParametreSystemeService params = mock(ParametreSystemeService.class);
        when(params.listerTous()).thenReturn(List.of(parametre("BACKUP_DIRECTORY", tempDir.toString()),
                parametre("DUREE_RETENTION_SAUVEGARDE_JOURS", "7")));
        Path expireePath = tempDir.resolve("expiree.dump");
        Path recentePath = tempDir.resolve("recente.dump");
        Path restaureePath = tempDir.resolve("restauree.dump");
        Path sansLienPath = tempDir.resolve("notes.txt");
        Files.write(expireePath, new byte[]{1});
        Files.write(recentePath, new byte[]{1});
        Files.write(restaureePath, new byte[]{1});
        Files.writeString(sansLienPath, "unrelated");
        Sauvegarde expiree = backup(1L, expireePath, OffsetDateTime.now().minusDays(8));
        Sauvegarde recente = backup(2L, recentePath, OffsetDateTime.now().minusDays(3));
        Sauvegarde restauree = backup(3L, restaureePath, OffsetDateTime.now().minusDays(20));
        when(dao.findSuccessful()).thenReturn(List.of(expiree, recente, restauree));
        when(dao.isUsedByRestoration(1L)).thenReturn(false);
        when(dao.isUsedByRestoration(2L)).thenReturn(false);
        when(dao.isUsedByRestoration(3L)).thenReturn(true);
        when(dao.save(any())).thenAnswer(call -> {
            Sauvegarde s = call.getArgument(0);
            return new Sauvegarde(4L, s.nomFichier(), s.cheminFichier(), s.type(), s.etat(), s.tailleOctets(),
                    s.dateDebut(), s.dateFin(), s.messageErreur(), s.declencheePar());
        });
        PostgresProcessExecutor runner = new PostgresProcessExecutor((args, env, timeout) -> {
            if (args.get(1).equals("--version")) return new PostgresProcessExecutor.Result(0, "pg_dump (PostgreSQL) 17.5", false);
            Files.write(Path.of(args.get(args.indexOf("--file") + 1)), new byte[]{1, 2});
            return new PostgresProcessExecutor.Result(0, "", false);
        });
        service = new SauvegardeService(dao, params, mock(JournalActionService.class), runner,
                new SauvegardeService.DatabaseOptions("jdbc:postgresql://localhost:5432/orangia", "u", "secret"),
                () -> 17, binary -> tempDir.resolve(binary));

        service.sauvegardeManuelle(admin());

        assertTrue(Files.notExists(expireePath));
        assertTrue(Files.exists(recentePath));
        assertTrue(Files.exists(restaureePath));
        assertTrue(Files.exists(sansLienPath));
        verify(dao).delete(1L);
        verify(dao, never()).delete(2L);
        verify(dao, never()).delete(3L);
    }

    private static Sauvegarde backup(Long id, Path path, OffsetDateTime date) {
        return new Sauvegarde(id, path.getFileName().toString(), path.toString(), "MANUELLE",
                Sauvegarde.Etat.REUSSIE.name(), 1L, date, date, null, 1L);
    }

    private static SauvegardeService service(SauvegardeDAO dao, ParametreSystemeService params) {
        JournalActionService journal = mock(JournalActionService.class);
        PostgresProcessExecutor executor = new PostgresProcessExecutor((args, env, timeout) -> {
            throw new AssertionError("Une commande PostgreSQL ne doit pas être lancée par ces tests.");
        });
        return new SauvegardeService(dao, params, journal, executor,
                new SauvegardeService.DatabaseOptions("jdbc:postgresql://localhost:5432/orangia", "u", "secret"), () -> 17);
    }

    private static Utilisateur admin() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(1L);
        utilisateur.setRole(Role.ADMINISTRATEUR);
        return utilisateur;
    }

    private static ParametreSysteme parametre(String cle, String valeur) {
        ParametreSysteme parametre = new ParametreSysteme();
        parametre.setCle(cle);
        parametre.setValeur(valeur);
        return parametre;
    }
}
