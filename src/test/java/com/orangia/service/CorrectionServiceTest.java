package com.orangia.service;

import com.orangia.dao.interfaces.DemandeCorrectionDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeCorrection;
import com.orangia.model.Presence;
import com.orangia.model.FichePresence;
import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.database.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import static org.mockito.Mockito.*;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class CorrectionServiceTest {
    private static Utilisateur rh() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(9L);
        utilisateur.setRole(Role.RH);
        return utilisateur;
    }
    private static Utilisateur responsable() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(12L);
        utilisateur.setRole(Role.RESPONSABLE);
        return utilisateur;
    }

    @Test void responsablePeutSoumettreUneDemandeAssocieeAUnePresence() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> m.getName().equals("save") ? a[0] : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        DemandeCorrection d = demande();
        DemandeCorrection saved = new CorrectionService(ddao,pdao).soumettreDemande(d, responsable());
        assertEquals("EN_ATTENTE", saved.getStatut());
    }
    @Test void uneDemandeEnAttenteExistanteBloqueUneNouvelleDemande() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> {
            if (m.getName().equals("hasPendingForPresence")) return true;
            fail("Une demande en doublon ne doit pas être enregistrée."); return null;
        });
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        assertThrows(BusinessException.class, () -> new CorrectionService(ddao,pdao)
                .soumettreDemande(demande(), responsable()));
    }
    @Test void uneDemandeDejaTraiteeNeBloquePasUneNouvelleDemande() {
        DemandeCorrection traitee = demande();
        traitee.setIdDemandeCorrection(3L);
        traitee.setStatut("REFUSEE");
        AtomicBoolean saveCalled = new AtomicBoolean();
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> {
            if (m.getName().equals("hasPendingForPresence")) return false;
            if (m.getName().equals("findByPresenceId")) return List.of(traitee);
            if (m.getName().equals("save")) { saveCalled.set(true); return a[0]; }
            return null;
        });
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        DemandeCorrection nouvelle = demande();
        nouvelle.setStatut("REFUSEE");

        DemandeCorrection saved = new CorrectionService(ddao,pdao).soumettreDemande(nouvelle, responsable());

        assertEquals("EN_ATTENTE", saved.getStatut());
        assertTrue(saveCalled.get());
    }
    @Test void deuxSoumissionsConcurrentesNePeuventCreerQuUneDemandeEnAttente() throws Exception {
        CountDownLatch verificationsTerminees = new CountDownLatch(2);
        AtomicBoolean pending = new AtomicBoolean();
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> {
            if (m.getName().equals("hasPendingForPresence")) {
                verificationsTerminees.countDown();
                try {
                    if (!verificationsTerminees.await(3, TimeUnit.SECONDS))
                        throw new AssertionError("Les deux requêtes doivent atteindre le contrôle de doublon.");
                } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
                return false;
            }
            if (m.getName().equals("save")) {
                if (!pending.compareAndSet(false, true))
                    throw new IllegalStateException("Contrainte unique des demandes en attente violée.");
                return a[0];
            }
            return null;
        });
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        CorrectionService service = new CorrectionService(ddao, pdao);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> soumettreSansPropager(service));
            var second = pool.submit(() -> soumettreSansPropager(service));
            assertEquals(1, (first.get(5, TimeUnit.SECONDS) ? 1 : 0) + (second.get(5, TimeUnit.SECONDS) ? 1 : 0));
        } finally {
            pool.shutdownNow();
        }
    }
    @Test void refuseDemandeSansMotif() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        DemandeCorrection d = demande(); d.setMotif(" ");
        assertThrows(BusinessException.class, () -> new CorrectionService(ddao,pdao).soumettreDemande(d));
    }
    @Test void responsableNePeutDemanderCorrectionPourUneAutreFerme() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> fail("Aucune demande ne doit être enregistrée."));
        Presence presence = new Presence(); presence.setIdFiche(5L);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(presence));
        FichePresence fiche = new FichePresence(); fiche.setIdFerme(7L);
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m,a) -> Optional.of(fiche));
        Utilisateur responsable = responsable(); responsable.setIdFerme(2L);
        assertThrows(AuthorizationException.class, () -> new CorrectionService(ddao,pdao,fdao)
                .soumettreDemande(demande(), responsable));
    }
    @Test void approuveDemandeEnAttente() {
        DemandeCorrection d = demande(); d.setIdDemandeCorrection(7L); d.setStatut("EN_ATTENTE");
        d.setStatutPresenceInitial("ABSENT");
        Presence presence = new Presence(); presence.setIdPresence(4L); presence.setIdFiche(5L);
        presence.setIdOuvrier(6L); presence.setDatePresence(java.time.LocalDate.now()); presence.setStatutPresence("ABSENT");
        CorrectionHarness harness = correctionTransactionnelle(d, presence, stub(JournalActionDAO.class, (m,a) -> null));
        harness.service().approuverDemande(7L,rh(),"Justificatif accepté");
        assertEquals("PRESENT", harness.presenceModifiee().get().getStatutPresence());
        assertEquals("ACCEPTEE", harness.demandeModifiee().get().getStatut());
        assertEquals(9L,harness.demandeModifiee().get().getTraiteePar());
    }
    @Test void rejetteDemandeEnAttente() {
        DemandeCorrection d = demande(); d.setIdDemandeCorrection(7L); d.setStatut("EN_ATTENTE");
        Presence presence = new Presence(); presence.setIdPresence(4L); presence.setIdFiche(5L);
        presence.setIdOuvrier(6L); presence.setDatePresence(java.time.LocalDate.now()); presence.setStatutPresence("ABSENT");
        CorrectionHarness harness = correctionTransactionnelle(d, presence, stub(JournalActionDAO.class, (m,a) -> null));
        harness.service().rejeterDemande(7L,rh(),"Refus motivé");
        assertEquals("ABSENT", presence.getStatutPresence());
        assertEquals("REFUSEE", harness.demandeModifiee().get().getStatut());
    }
    @Test void rollbackSiLaJournalisationEchouePendantApprobation() {
        DemandeCorrection d = demande(); d.setIdDemandeCorrection(7L); d.setStatut("EN_ATTENTE"); d.setStatutPresenceInitial("ABSENT");
        Presence presence = new Presence(); presence.setIdPresence(4L); presence.setIdFiche(5L);
        presence.setIdOuvrier(6L); presence.setDatePresence(java.time.LocalDate.now()); presence.setStatutPresence("ABSENT");
        JournalActionDAO journalDao = stub(JournalActionDAO.class, (m,a) -> {
            if (m.getName().equals("save")) throw new IllegalStateException("audit indisponible");
            return null;
        });
        Connection connection = mockConnection();
        CorrectionHarness harness = correctionTransactionnelle(d, presence, journalDao, connection);
        assertThrows(RuntimeException.class, () -> harness.service().approuverDemande(7L, rh(), ""));
        assertEquals("ABSENT", presence.getStatutPresence());
        assertEquals("EN_ATTENTE", d.getStatut());
        try { verify(connection).rollback(); }
        catch (SQLException e) { throw new AssertionError(e); }
    }
    private static DemandeCorrection demande() { DemandeCorrection d=new DemandeCorrection(); d.setIdPresence(4L); d.setDemandePar(12L); d.setMotif("Erreur de saisie"); d.setStatutPresenceDemande("PRESENT"); d.setDescription("Marquer la présence"); return d; }
    private static boolean soumettreSansPropager(CorrectionService service) {
        try { service.soumettreDemande(demande(), responsable()); return true; }
        catch (RuntimeException expectedForConcurrentDuplicate) { return false; }
    }

    private static CorrectionHarness correctionTransactionnelle(DemandeCorrection demande, Presence presence,
                                                                 JournalActionDAO journalDao) {
        return correctionTransactionnelle(demande, presence, journalDao, mockConnection());
    }
    private static CorrectionHarness correctionTransactionnelle(DemandeCorrection demande, Presence presence,
                                                                 JournalActionDAO journalDao, Connection connection) {
        AtomicReference<DemandeCorrection> demandeModifiee = new AtomicReference<>();
        AtomicReference<Presence> presenceModifiee = new AtomicReference<>();
        DemandeCorrectionDAO demandeDao = stub(DemandeCorrectionDAO.class, (m,a) -> {
            if (m.getName().equals("findByIdForUpdate")) return Optional.of(demande);
            if (m.getName().equals("update")) { demandeModifiee.set((DemandeCorrection) a[0]); return null; }
            return null;
        });
        PresenceDAO presenceDao = stub(PresenceDAO.class, (m,a) -> {
            if (m.getName().equals("findByIdForUpdate")) return Optional.of(presence);
            if (m.getName().equals("update")) { presenceModifiee.set((Presence) a[0]); return null; }
            return null;
        });
        FichePresence fiche = new FichePresence(); fiche.setIdFerme(2L);
        FichePresenceDAO ficheDao = stub(FichePresenceDAO.class, (m,a) ->
                m.getName().equals("findById") ? Optional.of(fiche) : null);
        CorrectionService service = new CorrectionService(demandeDao, presenceDao, ficheDao,
                new TransactionManager(() -> connection), new JournalActionService(journalDao));
        return new CorrectionHarness(service, demandeModifiee, presenceModifiee);
    }
    private record CorrectionHarness(CorrectionService service, AtomicReference<DemandeCorrection> demandeModifiee,
                                    AtomicReference<Presence> presenceModifiee) { }
    private static Connection mockConnection() {
        Connection connection = mock(Connection.class);
        try { when(connection.getAutoCommit()).thenReturn(true); }
        catch (SQLException e) { throw new AssertionError(e); }
        return connection;
    }
}

