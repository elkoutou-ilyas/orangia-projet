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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
