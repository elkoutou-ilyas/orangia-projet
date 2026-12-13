package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.ParametreSystemeDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.ParametreSysteme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.SessionManager;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ParametreSystemeServiceTest {

    private ParametreSystemeDAO parametreDAO;
    private JournalActionDAO journalDAO;
    private Connection connection;
    private SessionManager sessionManager;
    private ParametreSystemeService service;
    private Utilisateur admin;

    @BeforeEach
    void setUp() {
        parametreDAO = mock(ParametreSystemeDAO.class);
        journalDAO = mock(JournalActionDAO.class);
        connection = mock(Connection.class);
        sessionManager = new SessionManager();

        AuthorizationService authorization = new AuthorizationService(sessionManager);
        JournalActionService journalService = new JournalActionService(journalDAO);
        TransactionManager transactionManager = new TransactionManager(() -> connection);
        service = new ParametreSystemeService(
                parametreDAO, authorization, journalService, transactionManager);

        admin = new Utilisateur();
        admin.setIdUtilisateur(1L);
        admin.setIdentifiant("admin.test");
        admin.setRole(Role.ADMINISTRATEUR);
        admin.setStatut("ACTIF");
        sessionManager.openSession(admin, OffsetDateTime.now());
    }

    private static ParametreSysteme parametre(String cle, String valeur) {
        ParametreSysteme p = new ParametreSysteme();
        p.setIdParametre(10L);
        p.setCle(cle);
        p.setValeur(valeur);
        return p;
    }

    @Test
    @DisplayName("Les valeurs par défaut sont retournées quand aucun paramètre n'existe")
    void should_return_defaults_when_no_parameter_stored() throws SQLException {
        when(parametreDAO.findByName(anyString())).thenReturn(Optional.empty());

        assertAll(
                () -> assertEquals(LocalTime.of(7, 30), ParametreSystemeService.DEFAULT_HEURE_DEBUT),
                () -> assertEquals(LocalTime.of(14, 30), ParametreSystemeService.DEFAULT_HEURE_FIN),
                () -> assertEquals(ParametreSystemeService.DEFAULT_HEURE_DEBUT, service.getHeureDebutTravail()),
                () -> assertEquals(ParametreSystemeService.DEFAULT_HEURE_FIN, service.getHeureFinTravail()),
                () -> assertEquals(ParametreSystemeService.DEFAULT_JOURS_REPOS, service.getJoursRepos()),
                () -> assertEquals(0, ParametreSystemeService.DEFAULT_PRIME_CABRAN
                        .compareTo(service.getPrimeCabran())),
                () -> assertEquals(ParametreSystemeService.DEFAULT_ABSENCES_MAX_CABRAN,
                        service.getNombreAbsencesMaxPrimeCabran())
        );
    }

    @Test
    @DisplayName("Les valeurs stockées sont parsées en types métier")
    void should_parse_stored_values_when_present() throws SQLException {
        when(parametreDAO.findByName(ParametreSystemeService.CLE_HEURE_DEBUT))
                .thenReturn(Optional.of(parametre(ParametreSystemeService.CLE_HEURE_DEBUT, "07:30")));
        when(parametreDAO.findByName(ParametreSystemeService.CLE_HEURE_FIN))
                .thenReturn(Optional.of(parametre(ParametreSystemeService.CLE_HEURE_FIN, "16:45")));
        when(parametreDAO.findByName(ParametreSystemeService.CLE_JOURS_REPOS))
                .thenReturn(Optional.of(parametre(ParametreSystemeService.CLE_JOURS_REPOS, "5,7")));
        when(parametreDAO.findByName(ParametreSystemeService.CLE_PRIME_CABRAN))
                .thenReturn(Optional.of(parametre(ParametreSystemeService.CLE_PRIME_CABRAN, "950.50")));
        when(parametreDAO.findByName(ParametreSystemeService.CLE_ABSENCES_MAX_PRIME_CABRAN))
                .thenReturn(Optional.of(parametre(
                        ParametreSystemeService.CLE_ABSENCES_MAX_PRIME_CABRAN, "3")));

        ParametresTravailSnapshot snapshot = service.getParametresTravailSnapshot();

        assertAll(
                () -> assertEquals(LocalTime.of(7, 30), snapshot.heureDebutTravail()),
                () -> assertEquals(LocalTime.of(16, 45), snapshot.heureFinTravail()),
                () -> assertEquals(Set.of(DayOfWeek.FRIDAY, DayOfWeek.SUNDAY), snapshot.joursRepos()),
                () -> assertEquals(0, new BigDecimal("950.50").compareTo(snapshot.primeCabran())),
                () -> assertEquals(3, snapshot.nombreAbsencesMaxPrimeCabran())
        );
    }

    @Test
    @DisplayName("Une valeur stockée invalide provoque une BusinessException")
    void should_throw_when_stored_value_is_invalid() throws SQLException {
        when(parametreDAO.findByName(ParametreSystemeService.CLE_HEURE_DEBUT))
                .thenReturn(Optional.of(parametre(ParametreSystemeService.CLE_HEURE_DEBUT, "99:99")));
        when(parametreDAO.findByName(ParametreSystemeService.CLE_JOURS_REPOS))
                .thenReturn(Optional.of(parametre(ParametreSystemeService.CLE_JOURS_REPOS, "8")));

        assertAll(
                () -> assertThrows(BusinessException.class, service::getHeureDebutTravail),
                () -> assertThrows(BusinessException.class, service::getJoursRepos)
        );
    }

    @Test
    @DisplayName("Les lectures typées exigent une session authentifiée")
    void should_throw_when_not_authenticated() {
        sessionManager.invalidate();

        assertAll(
                () -> assertThrows(AuthenticationException.class, service::getHeureDebutTravail),
                () -> assertThrows(AuthenticationException.class, service::getJoursRepos),
                () -> assertThrows(AuthenticationException.class, service::getParametresTravailSnapshot)
        );
    }

    @Test
    @DisplayName("L'Administrateur met à jour les horaires et les deux paramètres sont audités")
    void should_update_hours_and_audit_when_admin() throws SQLException {
        when(parametreDAO.findByName(anyString())).thenReturn(Optional.empty());
        when(parametreDAO.save(any(ParametreSysteme.class), same(connection))).thenAnswer(invocation -> {
            ParametreSysteme p = invocation.getArgument(0);
            p.setIdParametre(20L);
            return p;
        });

        service.updateHorairesTravail(LocalTime.of(8, 0), LocalTime.of(17, 0));

        verify(parametreDAO, times(2)).save(any(ParametreSysteme.class), same(connection));
        verify(journalDAO, times(2)).save(
                org.mockito.ArgumentMatchers.argThat(j ->
                        j != null && "MODIFICATION_PARAMETRE".equals(j.getAction())
                                && "PARAMETRES".equals(j.getModule())),
                same(connection));
    }

    @Test
    @DisplayName("Un horaire de début postérieur ou égal à la fin est refusé")
    void should_reject_invalid_hours_when_start_not_before_end() throws SQLException {
        assertAll(
                () -> assertThrows(BusinessException.class,
                        () -> service.updateHorairesTravail(LocalTime.of(18, 0), LocalTime.of(8, 0))),
                () -> assertThrows(BusinessException.class,
                        () -> service.updateHorairesTravail(LocalTime.of(8, 0), LocalTime.of(8, 0))),
                () -> assertThrows(BusinessException.class,
                        () -> service.updateHorairesTravail(null, LocalTime.of(8, 0)))
        );
        verify(parametreDAO, never()).save(any(ParametreSysteme.class), same(connection));
    }

    @Test
    @DisplayName("Un ensemble de jours de repos vide est refusé")
    void should_reject_empty_rest_days() {
        assertThrows(BusinessException.class, () -> service.updateJoursRepos(Set.of()));
        assertThrows(BusinessException.class, () -> service.updateJoursRepos(null));
    }

    @Test
    @DisplayName("Une prime négative ou un seuil négatif est refusé")
    void should_reject_negative_prime_or_threshold() {
        assertAll(
                () -> assertThrows(BusinessException.class,
                        () -> service.updatePrimeCabran(new BigDecimal("-1"), 2)),
                () -> assertThrows(BusinessException.class,
                        () -> service.updatePrimeCabran(new BigDecimal("100"), -1))
        );
    }

    @Test
    @DisplayName("Un non-Administrateur ne peut modifier aucun paramètre")
    void should_deny_parameter_update_when_caller_is_not_admin() {
        Utilisateur rh = new Utilisateur();
        rh.setIdUtilisateur(2L);
        rh.setIdentifiant("rh.test");
        rh.setRole(Role.RH);
        rh.setStatut("ACTIF");
        sessionManager.openSession(rh, OffsetDateTime.now());

        assertAll(
                () -> assertThrows(AuthorizationException.class,
                        () -> service.updateHorairesTravail(LocalTime.of(8, 0), LocalTime.of(17, 0))),
                () -> assertThrows(AuthorizationException.class,
                        () -> service.updateJoursRepos(EnumSet.of(DayOfWeek.SUNDAY))),
                () -> assertThrows(AuthorizationException.class,
                        () -> service.updatePrimeCabran(new BigDecimal("800"), 2)),
                () -> assertThrows(AuthorizationException.class, service::listerTous)
        );
    }

    @Test
    @DisplayName("listerTous retourne une liste non modifiable pour l'Administrateur")
    void should_list_all_parameters_as_unmodifiable_when_admin() throws SQLException {
        when(parametreDAO.findAll()).thenReturn(List.of(
                parametre("A", "1"), parametre("B", "2")));

        List<ParametreSysteme> liste = service.listerTous();

        assertAll(
                () -> assertEquals(2, liste.size()),
                () -> assertThrows(UnsupportedOperationException.class,
                        () -> liste.add(parametre("C", "3")))
        );
    }

    @Test
    @DisplayName("Une erreur SQL de lecture devient une DatabaseException")
    void should_wrap_sql_exception_when_reading_parameter() throws SQLException {
        when(parametreDAO.findByName(eq(ParametreSystemeService.CLE_HEURE_DEBUT)))
                .thenThrow(new SQLException("panne"));

        assertThrows(DatabaseException.class, service::getHeureDebutTravail);
    }
}
