package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.NotificationDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.FichePresence;
import com.orangia.model.Notification;
import com.orangia.model.Presence;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.NotificationService.DestinataireOption;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.validation.PresenceValidator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.orangia.service.RHTestSupport.stub;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PointageEtNotificationsEnhancementsTest {

    private static ParametresTravailSnapshot params7h() {
        return new ParametresTravailSnapshot(
                LocalTime.of(7, 30),
                LocalTime.of(14, 30),
                EnumSet.of(DayOfWeek.SUNDAY),
                new BigDecimal("800"),
                2,
                new BigDecimal("13"),
                new BigDecimal("120"),
                new BigDecimal("7")
        );
    }

    private static TransactionManager noOpTransactionManager() {
        Connection fakeConn = mock(Connection.class);
        try {
            when(fakeConn.getAutoCommit()).thenReturn(true);
        } catch (Exception ignored) {}
        return new TransactionManager(() -> fakeConn);
    }

    @Test
    void responsablePeutDeclarerHeuresPartiellesPourOuvrierPresent() {
        FichePresence fiche = new FichePresence();
        fiche.setIdFiche(10L);
        fiche.setIdFerme(2L);
        LocalDate date = LocalDate.of(2026, 4, 15);
        fiche.setDateFiche(date);
        fiche.setStatut("BROUILLON");

        List<Presence> saved = new ArrayList<>();
        PresenceDAO pdao = stub(PresenceDAO.class, (m, a) -> switch (m.getName()) {
            case "findByOuvrierAndDateForUpdate" -> Optional.empty();
            case "save" -> {
                Presence p = (Presence) a[0];
                p.setIdPresence((long) (saved.size() + 1));
                saved.add(p);
                yield p;
            }
            default -> null;
        });
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m, a) -> switch (m.getName()) {
            case "findById", "findByIdForUpdate" -> Optional.of(fiche);
            default -> null;
        });
        AffectationOuvrier aff = new AffectationOuvrier();
        aff.setIdFerme(2L);
        aff.setDateDebut(date.minusDays(5));
        AffectationOuvrierDAO adao = stub(AffectationOuvrierDAO.class, (m, a) -> Optional.of(aff));
        JournalActionService journal = new JournalActionService(stub(JournalActionDAO.class, (m, a) -> null));

        PresenceService service = new PresenceService(
                pdao, fdao, new PresenceValidator(),
                PointageEtNotificationsEnhancementsTest::params7h,
                adao, noOpTransactionManager(), journal);

        Utilisateur resp = new Utilisateur();
        resp.setIdUtilisateur(5L);
        resp.setRole(Role.RESPONSABLE);
        resp.setIdFerme(2L);

        Presence p1 = new Presence();
        p1.setIdFiche(10L);
        p1.setIdOuvrier(101L);
        p1.setDatePresence(date);
        p1.setStatutPresence("PRESENT");
        p1.setHeuresTravaillees(new BigDecimal("5.5"));

        Presence p2 = new Presence();
        p2.setIdFiche(10L);
        p2.setIdOuvrier(102L);
        p2.setDatePresence(date);
        p2.setStatutPresence("PRESENT");
        p2.setHeuresTravaillees(new BigDecimal("7"));

        Presence p3 = new Presence();
        p3.setIdFiche(10L);
        p3.setIdOuvrier(103L);
        p3.setDatePresence(date);
        p3.setStatutPresence("ABSENT");

        service.enregistrerPresencesFiche(List.of(p1, p2, p3), resp);

        assertEquals(3, saved.size());
        assertEquals(new BigDecimal("5.5"), saved.get(0).getHeuresTravaillees());
        assertFalse(saved.get(0).isHoraireComplet());
        assertEquals(new BigDecimal("7"), saved.get(1).getHeuresTravaillees());
        assertTrue(saved.get(1).isHoraireComplet());
        assertEquals(BigDecimal.ZERO, saved.get(2).getHeuresTravaillees());
        assertFalse(saved.get(2).isHoraireComplet());
    }

    @Test
    void rhPeutAjusterHeuresSurFicheTransmiseEtRefuseAutreRole() {
        FichePresence ficheTransmise = new FichePresence();
        ficheTransmise.setIdFiche(22L);
        ficheTransmise.setIdFerme(3L);
        LocalDate date = LocalDate.of(2026, 4, 16);
        ficheTransmise.setDateFiche(date);
        ficheTransmise.setStatut("TRANSMISE");

        Presence existante = new Presence();
        existante.setIdPresence(77L);
        existante.setIdFiche(22L);
        existante.setIdOuvrier(201L);
        existante.setDatePresence(date);
        existante.setStatutPresence("PRESENT");
        existante.setHeuresTravaillees(new BigDecimal("7"));

        List<Presence> updated = new ArrayList<>();
        PresenceDAO pdao = stub(PresenceDAO.class, (m, a) -> switch (m.getName()) {
            case "findByOuvrierAndDateForUpdate", "findByOuvrierAndDate" -> Optional.of(existante);
            case "update" -> {
                updated.add((Presence) a[0]);
                yield null;
            }
            default -> null;
        });
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m, a) -> switch (m.getName()) {
            case "findById", "findByIdForUpdate" -> Optional.of(ficheTransmise);
            default -> null;
        });
        JournalActionService journal = new JournalActionService(stub(JournalActionDAO.class, (m, a) -> null));

        PresenceService service = new PresenceService(
                pdao, fdao, new PresenceValidator(),
                PointageEtNotificationsEnhancementsTest::params7h,
                null, noOpTransactionManager(), journal);

        Presence ajuste = new Presence();
        ajuste.setIdFiche(22L);
        ajuste.setIdOuvrier(201L);
        ajuste.setDatePresence(date);
        ajuste.setStatutPresence("PRESENT");
        ajuste.setHeuresTravaillees(new BigDecimal("4.5"));
        ajuste.setObservation("Vérifié sur photo : parti à 12h");

        Utilisateur resp = new Utilisateur();
        resp.setIdUtilisateur(9L);
        resp.setRole(Role.RESPONSABLE);
        assertThrows(AuthorizationException.class,
                () -> service.enregistrerPointageRH(22L, List.of(ajuste), resp));

        Utilisateur rh = new Utilisateur();
        rh.setIdUtilisateur(10L);
        rh.setRole(Role.RH);
        service.enregistrerPointageRH(22L, List.of(ajuste), rh);

        assertEquals(1, updated.size());
        assertEquals(77L, updated.get(0).getIdPresence());
        assertEquals(new BigDecimal("4.5"), updated.get(0).getHeuresTravaillees());
        assertFalse(updated.get(0).isHoraireComplet());
    }

    @Test
    void notificationsInterUtilisateursListeEnvoiEtLecture() {
        Utilisateur u1 = new Utilisateur();
        u1.setIdUtilisateur(1L);
        u1.setNom("Alami");
        u1.setPrenom("Sara");
        u1.setRole(Role.RH);
        u1.setStatut("ACTIF");

        Utilisateur u2 = new Utilisateur();
        u2.setIdUtilisateur(2L);
        u2.setNom("Bennani");
        u2.setPrenom("Ahmed");
        u2.setRole(Role.RESPONSABLE);
        u2.setIdFerme(4L);
        u2.setStatut("ACTIF");

        Utilisateur u3 = new Utilisateur();
        u3.setIdUtilisateur(3L);
        u3.setNom("Inactif");
        u3.setPrenom("User");
        u3.setRole(Role.COMPTABLE);
        u3.setStatut("DESACTIVE");

        List<Notification> saved = new ArrayList<>();
        AtomicBoolean allReadCalled = new AtomicBoolean(false);
        NotificationDAO ndao = stub(NotificationDAO.class, (m, a) -> switch (m.getName()) {
            case "save" -> {
                Notification n = (Notification) a[0];
                n.setIdNotification((long) (saved.size() + 1));
                saved.add(n);
                yield n;
            }
            case "findByExpediteurId" -> saved.stream()
                    .filter(n -> a[0].equals(n.getIdExpediteur()))
                    .toList();
            case "markAllAsRead" -> {
                allReadCalled.set(true);
                yield null;
            }
            default -> List.of();
        });
        UtilisateurDAO udao = stub(UtilisateurDAO.class, (m, a) ->
                "findAll".equals(m.getName()) ? List.of(u1, u2, u3) : null);

        NotificationService service = new NotificationService(ndao, udao);

        List<DestinataireOption> options = service.listerDestinatairesDisponibles(1L);
        assertEquals(1, options.size());
        assertEquals(2L, options.get(0).idUtilisateur());
        assertEquals("Ahmed Bennani", options.get(0).nomComplet());
        assertEquals(4L, options.get(0).idFerme());

        List<Notification> envoyees = service.envoyerNotification(
                1L, List.of(2L, 2L), "Vérification heures", "Merci d'envoyer la photo de présence.", "urgent");
        assertEquals(1, envoyees.size());
        assertEquals(1L, envoyees.get(0).getIdExpediteur());
        assertEquals(2L, envoyees.get(0).getIdUtilisateur());
        assertEquals("URGENT", envoyees.get(0).getTypeNotification());
        assertFalse(envoyees.get(0).isLu());

        assertEquals(1, service.listerEnvoyeesParUtilisateur(1L).size());

        service.marquerToutesCommeLues(2L);
        assertTrue(allReadCalled.get());

        assertThrows(IllegalArgumentException.class,
                () -> service.envoyerNotification(1L, List.of(), "Titre", "Msg", "INFO"));
    }
}
