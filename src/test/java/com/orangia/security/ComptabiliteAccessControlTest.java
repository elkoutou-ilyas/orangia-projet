package com.orangia.security;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Depense;
import com.orangia.model.Role;
import com.orangia.service.ClientService;
import com.orangia.service.DemandeDepenseService;
import com.orangia.service.DepenseService;
import com.orangia.service.PaiementExpeditionService;
import com.orangia.service.support.InMemoryDaos.FakeClientDAO;
import com.orangia.service.support.InMemoryDaos.FakeDemandeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakePaiementExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.client;
import static com.orangia.service.support.TestData.expedition;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Sprint 4 - Membre 6 - tests de sécurité d'accès (matrice rôles x opérations).
 *
 * <p>Principe : le Comptable seul écrit dans le périmètre financier ; l'Administrateur
 * supervise en lecture seule ; Responsable et RH n'ont aucun accès aux données financières ;
 * un compte désactivé ou inconnu est toujours rejeté.</p>
 */
class ComptabiliteAccessControlTest {

    private FakeUtilisateurDAO users;
    private ClientService clientService;
    private DemandeDepenseService demandeService;
    private DepenseService depenseService;
    private PaiementExpeditionService paiementService;

    private Long comptable;
    private Long responsable;
    private Long rh;
    private Long admin;
    private Long comptableInactif;
    private Long idExpedition;

    @BeforeEach
    void setUp() {
        users = new FakeUtilisateurDAO();
        FakeClientDAO clients = new FakeClientDAO();
        FakeExpeditionDAO expeditions = new FakeExpeditionDAO();
        FakeDemandeDepenseDAO demandes = new FakeDemandeDepenseDAO();
        FakeDepenseDAO depenses = new FakeDepenseDAO();
        FakePaiementExpeditionDAO paiements = new FakePaiementExpeditionDAO();
        paiements.expeditionDAO = expeditions;

        clientService = new ClientService(clients, expeditions, users);
        demandeService = new DemandeDepenseService(demandes, users);
        depenseService = new DepenseService(depenses, demandes, users);
        paiementService = new PaiementExpeditionService(paiements, expeditions, users);

        comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        responsable = users.add(user(Role.RESPONSABLE, FERME_A, "ACTIF")).getIdUtilisateur();
        rh = users.add(user(Role.RH, null, "ACTIF")).getIdUtilisateur();
        admin = users.add(user(Role.ADMINISTRATEUR, null, "ACTIF")).getIdUtilisateur();
        comptableInactif = users.add(user(Role.COMPTABLE, null, "INACTIF")).getIdUtilisateur();

        idExpedition = expeditions.save(expedition(FERME_A, 1L, "CONFIRMEE", "1000")).getIdExpedition();
    }

    private static Depense depense() {
        Depense d = new Depense();
        d.setIdFerme(FERME_A);
        d.setCategorie("MATERIEL");
        d.setMontant(new BigDecimal("10"));
        d.setModePaiement("ESPECES");
        return d;
    }

    private static DemandeDepense demande() {
        DemandeDepense d = new DemandeDepense();
        d.setSujet("Sujet");
        d.setCategorie("MATERIEL");
        d.setMontantEstime(new BigDecimal("10"));
        d.setJustification("Justif");
        return d;
    }

    @Test
    @DisplayName("Opérations d'ÉCRITURE financière interdites à Responsable, RH et Administrateur")
    void ecritureFinanciereReserveeAuComptable() {
        for (Long intrus : new Long[]{responsable, rh, admin}) {
            assertThrows(AuthorizationException.class, () -> depenseService.enregistrerDepense(intrus, depense()));
            assertThrows(AuthorizationException.class, () -> depenseService.annulerDepense(intrus, 1L, "motif"));
            assertThrows(AuthorizationException.class, () -> paiementService.enregistrerPaiement(
                    intrus, idExpedition, BigDecimal.TEN, LocalDate.now(), "ESPECES", null));
            assertThrows(AuthorizationException.class, () -> paiementService.rembourser(
                    intrus, idExpedition, BigDecimal.TEN, LocalDate.now(), "ESPECES", null));
            assertThrows(AuthorizationException.class, () -> paiementService.traiterAnnulationFinanciere(
                    intrus, idExpedition, BigDecimal.TEN, LocalDate.now(), "ESPECES", null));
            assertThrows(AuthorizationException.class, () -> demandeService.acceptDemande(intrus, 1L, "x"));
            assertThrows(AuthorizationException.class, () -> demandeService.refuseDemande(intrus, 1L, "x"));
        }
    }

    @Test
    @DisplayName("LECTURE financière interdite au Responsable et à RH")
    void lectureFinanciereInterditeAuResponsableEtRH() {
        for (Long intrus : new Long[]{responsable, rh}) {
            assertThrows(AuthorizationException.class, () -> depenseService.getAllDepenses(intrus));
            assertThrows(AuthorizationException.class, () -> depenseService.getDepenseById(intrus, 1L));
            assertThrows(AuthorizationException.class, () -> depenseService.getDepensesByFerme(intrus, FERME_A));
            assertThrows(AuthorizationException.class, () -> paiementService.getAllOperations(intrus));
            assertThrows(AuthorizationException.class, () -> paiementService.getSoldeNet(intrus, idExpedition));
            assertThrows(AuthorizationException.class,
                    () -> paiementService.getOperationsByExpedition(intrus, idExpedition));
        }
    }

    @Test
    @DisplayName("L'Administrateur lit mais n'écrit jamais dans le périmètre comptable")
    void administrateurEnLectureSeule() {
        depenseService.getAllDepenses(admin);
        paiementService.getAllOperations(admin);
        demandeService.getDemandes(admin);
        clientService.getAllClients(admin);

        assertThrows(AuthorizationException.class, () -> clientService.addClient(admin, client("C", "N")));
        assertThrows(AuthorizationException.class, () -> demandeService.createDemande(admin, demande()));
    }

    @Test
    @DisplayName("RH n'a accès ni aux clients ni aux demandes de dépense")
    void rhSansAccesComptable() {
        assertThrows(AuthorizationException.class, () -> clientService.getAllClients(rh));
        assertThrows(AuthorizationException.class, () -> clientService.addClient(rh, client("C", "N")));
        assertThrows(AuthorizationException.class, () -> demandeService.getDemandes(rh));
        assertThrows(AuthorizationException.class, () -> demandeService.createDemande(rh, demande()));
    }

    @Test
    @DisplayName("Le Comptable ne crée pas de demande de dépense (réservé au Responsable)")
    void comptableNeCreePasDeDemande() {
        assertThrows(AuthorizationException.class, () -> demandeService.createDemande(comptable, demande()));
    }

    @Test
    @DisplayName("Compte désactivé, inconnu ou non authentifié : toujours rejeté")
    void authentificationObligatoire() {
        Long[] invalides = {comptableInactif, 99999L, 0L, -1L, null};
        for (Long id : invalides) {
            assertThrows(AuthenticationException.class, () -> depenseService.getAllDepenses(id));
            assertThrows(AuthenticationException.class, () -> paiementService.getAllOperations(id));
            assertThrows(AuthenticationException.class, () -> clientService.getAllClients(id));
            assertThrows(AuthenticationException.class, () -> demandeService.getDemandes(id));
            assertThrows(AuthenticationException.class, () -> depenseService.enregistrerDepense(id, depense()));
        }
    }
}
