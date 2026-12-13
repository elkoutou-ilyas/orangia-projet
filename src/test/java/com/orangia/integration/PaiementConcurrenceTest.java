package com.orangia.integration;

import com.orangia.exception.BusinessException;
import com.orangia.model.Role;
import com.orangia.service.PaiementExpeditionService;
import com.orangia.service.support.InMemoryDaos.FakeExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakePaiementExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.assertMontant;
import static com.orangia.service.support.TestData.expedition;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sprint 4 - Membre 6 - test de concurrence :
 * deux paiements (ou plus) simultanés sur la même expédition ne doivent jamais
 * faire dépasser le total net du montant dû.
 *
 * <p>Ce test vérifie la sérialisation du DAO en mémoire. Le DAO PostgreSQL applique
 * en plus un verrou de ligne transactionnel ; aucun serveur PostgreSQL de test
 * isolé n'est configuré pour exercer cette implémentation sans toucher aux données.</p>
 */
class PaiementConcurrenceTest {

    @Test
    @DisplayName("20 paiements simultanés de 100 sur une expédition de 1000 : exactement 10 acceptés (30 manches)")
    void paiementsSimultanesNeDepassentJamaisLeMontantDu() throws Exception {
        FakeUtilisateurDAO users = new FakeUtilisateurDAO();
        FakeExpeditionDAO expeditions = new FakeExpeditionDAO();
        FakePaiementExpeditionDAO paiements = new FakePaiementExpeditionDAO();
        paiements.expeditionDAO = expeditions;
        PaiementExpeditionService service = new PaiementExpeditionService(paiements, expeditions, users);
        Long comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();

        // Une race condition n'apparaît pas à chaque exécution : on répète le scénario.
        for (int manche = 0; manche < 30; manche++) {
            Long idExpedition = expeditions.save(expedition(FERME_A, 1L, "CONFIRMEE", "1000.00")).getIdExpedition();
            jouerUneManche(service, paiements, comptable, idExpedition);
        }
    }

    private void jouerUneManche(PaiementExpeditionService service, FakePaiementExpeditionDAO paiements,
                                Long comptable, Long idExpedition) throws Exception {
        final int tentatives = 20;
        ExecutorService pool = Executors.newFixedThreadPool(tentatives);
        CountDownLatch depart = new CountDownLatch(1);
        AtomicInteger acceptes = new AtomicInteger();
        AtomicInteger refuses = new AtomicInteger();

        List<Future<Void>> futures = new ArrayList<>();
        for (int i = 0; i < tentatives; i++) {
            Callable<Void> tache = () -> {
                depart.await();
                try {
                    service.enregistrerPaiement(comptable, idExpedition, new BigDecimal("100.00"),
                            LocalDate.now(), "VIREMENT", null);
                    acceptes.incrementAndGet();
                } catch (BusinessException e) {
                    refuses.incrementAndGet();
                }
                return null;
            };
            futures.add(pool.submit(tache));
        }

        depart.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(10, acceptes.get());
        assertEquals(10, refuses.get());
        assertEquals(10, paiements.findByExpeditionId(idExpedition).size());
        BigDecimal solde = service.getSoldeNet(comptable, idExpedition);
        assertMontant("1000.00", solde);
        assertTrue(solde.compareTo(new BigDecimal("1000.00")) <= 0);
    }

    @Test
    @DisplayName("Paiements simultanés sur des expéditions différentes : aucun blocage mutuel ni perte")
    void expeditionsDifferentesIndependantes() throws Exception {
        FakeUtilisateurDAO users = new FakeUtilisateurDAO();
        FakeExpeditionDAO expeditions = new FakeExpeditionDAO();
        FakePaiementExpeditionDAO paiements = new FakePaiementExpeditionDAO();
        paiements.expeditionDAO = expeditions;
        PaiementExpeditionService service = new PaiementExpeditionService(paiements, expeditions, users);

        Long comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        Long exp1 = expeditions.save(expedition(FERME_A, 1L, "CONFIRMEE", "500.00")).getIdExpedition();
        Long exp2 = expeditions.save(expedition(FERME_A, 1L, "CONFIRMEE", "500.00")).getIdExpedition();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<Void>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            final Long cible = (i % 2 == 0) ? exp1 : exp2;
            futures.add(pool.submit(() -> {
                service.enregistrerPaiement(comptable, cible, new BigDecimal("100.00"),
                        LocalDate.now(), "ESPECES", null);
                return null;
            }));
        }
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertMontant("500.00", service.getSoldeNet(comptable, exp1));
        assertMontant("500.00", service.getSoldeNet(comptable, exp2));
        assertEquals(10, paiements.store.size());
    }
}
