package com.orangia.service;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Client;
import com.orangia.model.Expedition;
import com.orangia.model.Role;
import com.orangia.service.support.InMemoryDaos.FakeClientDAO;
import com.orangia.service.support.InMemoryDaos.FakeExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.FERME_B;
import static com.orangia.service.support.TestData.client;
import static com.orangia.service.support.TestData.expedition;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sprint 4 - Membre 6 : création, modification, permissions et historique des clients. */
class ClientServiceTest {

    private FakeUtilisateurDAO users;
    private FakeClientDAO clients;
    private FakeExpeditionDAO expeditions;
    private ClientService service;

    private Long comptable;
    private Long responsableA;
    private Long responsableB;
    private Long rh;
    private Long admin;
    private Long comptableInactif;

    @BeforeEach
    void setUp() {
        users = new FakeUtilisateurDAO();
        clients = new FakeClientDAO();
        expeditions = new FakeExpeditionDAO();
        service = new ClientService(clients, expeditions, users);

        comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        responsableA = users.add(user(Role.RESPONSABLE, FERME_A, "ACTIF")).getIdUtilisateur();
        responsableB = users.add(user(Role.RESPONSABLE, FERME_B, "ACTIF")).getIdUtilisateur();
        rh = users.add(user(Role.RH, null, "ACTIF")).getIdUtilisateur();
        admin = users.add(user(Role.ADMINISTRATEUR, null, "ACTIF")).getIdUtilisateur();
        comptableInactif = users.add(user(Role.COMPTABLE, null, "INACTIF")).getIdUtilisateur();
    }

    // ---------------- Création ----------------

    @Test
    @DisplayName("Création d'un client : id généré et statut ACTIF par défaut")
    void creationClient() {
        Client cree = service.addClient(comptable, client("CLI-100", "Marjane Test"));

        assertNotNull(cree.getIdClient());
        assertEquals("ACTIF", cree.getStatut());
        assertEquals("CLI-100", cree.getCodeClient());
        assertEquals(1, clients.store.size());
    }

    @Test
    @DisplayName("Création avec un e-mail valide")
    void creationAvecEmailValide() {
        Client c = client("CLI-101", "Atlas Fruits");
        c.setEmail("contact@atlas.ma");
        assertEquals("contact@atlas.ma", service.addClient(comptable, c).getEmail());
    }

    @Test
    void creationSansNomRefusee() {
        assertThrows(BusinessException.class,
                () -> service.addClient(comptable, client("CLI-102", "  ")));
    }

    @Test
    void creationSansCodeRefusee() {
        assertThrows(BusinessException.class,
                () -> service.addClient(comptable, client(null, "Sans code")));
    }

    @Test
    void creationAvecEmailInvalideRefusee() {
        Client c = client("CLI-103", "Mauvais mail");
        c.setEmail("pas-un-email");
        assertThrows(BusinessException.class, () -> service.addClient(comptable, c));
    }

    @Test
    void creationAvecStatutInvalideRefusee() {
        Client c = client("CLI-104", "Statut bizarre");
        c.setStatut("SUSPENDU");
        assertThrows(BusinessException.class, () -> service.addClient(comptable, c));
    }

    @Test
    void creationClientNullRefusee() {
        assertThrows(BusinessException.class, () -> service.addClient(comptable, null));
    }

    @Test
    @DisplayName("Un Responsable peut créer un client")
    void responsablePeutCreer() {
        Client cree = service.addClient(responsableA, client("CLI-105", "Client ferme A"));
        assertNotNull(cree.getIdClient());
    }

    // ---------------- Modification ----------------

    @Test
    @DisplayName("Modification d'un client : coordonnées mises à jour et persistées")
    void modificationClient() {
        Client cree = service.addClient(comptable, client("CLI-110", "Ancien nom"));

        Client modif = client("CLI-110", "  Nouveau nom  ");
        modif.setTelephone("0528123456");
        modif.setEmail("nouveau@client.ma");
        modif.setVille("Agadir");
        Client resultat = service.updateClient(comptable, cree.getIdClient(), modif);

        assertEquals("Nouveau nom", resultat.getNomClient());
        assertEquals("0528123456", resultat.getTelephone());
        assertEquals("Agadir", resultat.getVille());

        Client enBase = clients.findById(cree.getIdClient()).orElseThrow();
        assertEquals("Nouveau nom", enBase.getNomClient());
        assertEquals("nouveau@client.ma", enBase.getEmail());
    }

    @Test
    void modificationClientInexistant() {
        assertThrows(BusinessException.class,
                () -> service.updateClient(comptable, 999L, client("X", "Y")));
    }

    @Test
    void modificationAvecNomVideRefusee() {
        Client cree = service.addClient(comptable, client("CLI-111", "Nom"));
        assertThrows(BusinessException.class,
                () -> service.updateClient(comptable, cree.getIdClient(), client("CLI-111", "")));
    }

    @Test
    @DisplayName("Le Comptable peut modifier le statut d'un client")
    void comptableModifieStatut() {
        Client cree = service.addClient(comptable, client("CLI-112", "Statut"));
        Client modif = client("CLI-112", "Statut");
        modif.setStatut("inactif");

        assertEquals("INACTIF", service.updateClient(comptable, cree.getIdClient(), modif).getStatut());
    }

    @Test
    @DisplayName("Statut invalide refusé à la modification")
    void statutInvalideRefuse() {
        Client cree = service.addClient(comptable, client("CLI-113", "Statut"));
        Client modif = client("CLI-113", "Statut");
        modif.setStatut("BLOQUE");
        assertThrows(BusinessException.class,
                () -> service.updateClient(comptable, cree.getIdClient(), modif));
    }

    @Test
    @DisplayName("Le Responsable ne peut pas modifier le statut d'un client de sa ferme")
    void responsableNeModifiePasLeStatut() {
        Client cree = service.addClient(comptable, client("CLI-114", "Client A"));
        expeditions.save(expedition(FERME_A, cree.getIdClient(), "CONFIRMEE", "500"));

        Client modif = client("CLI-114", "Client A renommé");
        modif.setStatut("INACTIF");
        Client resultat = service.updateClient(responsableA, cree.getIdClient(), modif);

        assertEquals("Client A renommé", resultat.getNomClient());
        assertEquals("ACTIF", resultat.getStatut());
    }

    @Test
    @DisplayName("Un Responsable ne peut pas modifier un client d'une autre ferme")
    void responsableHorsPerimetre() {
        Client cree = service.addClient(comptable, client("CLI-115", "Client B"));
        expeditions.save(expedition(FERME_B, cree.getIdClient(), "CONFIRMEE", "500"));

        assertThrows(AuthorizationException.class,
                () -> service.updateClient(responsableA, cree.getIdClient(), client("CLI-115", "Piraté")));
    }

    // ---------------- Désactivation / conservation ----------------

    @Test
    @DisplayName("Désactivation : le client est conservé (pas de suppression physique)")
    void desactivationConserveLeClient() {
        Client cree = service.addClient(comptable, client("CLI-120", "A garder"));
        expeditions.save(expedition(FERME_A, cree.getIdClient(), "CONFIRMEE", "100"));

        service.deactivateClient(comptable, cree.getIdClient());

        Client enBase = clients.findById(cree.getIdClient()).orElseThrow();
        assertEquals("INACTIF", enBase.getStatut());
        assertEquals(1, clients.store.size());
        assertEquals(1, expeditions.findByClientId(cree.getIdClient()).size());
    }

    // ---------------- Consultation ----------------

    @Test
    void rechercheParNom() {
        service.addClient(comptable, client("CLI-130", "Marjane Agadir"));
        service.addClient(comptable, client("CLI-131", "Carrefour"));

        List<Client> trouves = service.searchClients(comptable, "marjane");
        assertEquals(1, trouves.size());
        assertEquals("CLI-130", trouves.get(0).getCodeClient());
    }

    @Test
    void rechercheSansCritereRefusee() {
        assertThrows(BusinessException.class, () -> service.searchClients(comptable, " "));
    }

    @Test
    @DisplayName("Un Responsable ne voit que les clients de sa ferme")
    void responsableVoitSeulementSesClients() {
        Client cA = service.addClient(comptable, client("CLI-140", "Client A"));
        Client cB = service.addClient(comptable, client("CLI-141", "Client B"));
        expeditions.save(expedition(FERME_A, cA.getIdClient(), "CONFIRMEE", "100"));
        expeditions.save(expedition(FERME_B, cB.getIdClient(), "CONFIRMEE", "100"));

        List<Client> visibles = service.getAllClients(responsableA);
        assertEquals(1, visibles.size());
        assertEquals("CLI-140", visibles.get(0).getCodeClient());
        assertTrue(service.getClientById(responsableA, cB.getIdClient()).isEmpty());
        assertEquals(2, service.getAllClients(comptable).size());
    }

    // ---------------- Historique et séparation financière ----------------

    @Test
    @DisplayName("Historique : le Comptable voit les montants, le Responsable et l'Admin non")
    void historiqueSeparationFinanciere() {
        Client c = service.addClient(comptable, client("CLI-150", "Historique"));
        expeditions.save(expedition(FERME_A, c.getIdClient(), "CONFIRMEE", "500"));
        expeditions.save(expedition(FERME_B, c.getIdClient(), "CONFIRMEE", "300"));

        List<Expedition> pourComptable = service.getClientOperationHistory(comptable, c.getIdClient());
        assertEquals(2, pourComptable.size());
        assertNotNull(pourComptable.get(0).getMontantTotal());

        List<Expedition> pourResponsable = service.getClientOperationHistory(responsableA, c.getIdClient());
        assertEquals(1, pourResponsable.size());
        assertEquals(FERME_A, pourResponsable.get(0).getIdFerme());
        assertNull(pourResponsable.get(0).getMontantTotal());
        assertNull(pourResponsable.get(0).getPrixUnitaire());
        assertNull(pourResponsable.get(0).getQuantiteFacturee());

        List<Expedition> pourAdmin = service.getClientOperationHistory(admin, c.getIdClient());
        assertEquals(2, pourAdmin.size());
        assertNull(pourAdmin.get(0).getMontantTotal());
    }

    // ---------------- Authentification / autorisation ----------------

    @Test
    void rhNeGerePasLesClients() {
        assertThrows(AuthorizationException.class,
                () -> service.addClient(rh, client("CLI-160", "Interdit")));
        assertThrows(AuthorizationException.class, () -> service.getAllClients(rh));
    }

    @Test
    void adminEnLectureSeule() {
        assertThrows(AuthorizationException.class,
                () -> service.addClient(admin, client("CLI-161", "Interdit")));
        assertNotNull(service.getAllClients(admin));
    }

    @Test
    void utilisateurNonAuthentifie() {
        assertThrows(AuthenticationException.class,
                () -> service.addClient(null, client("CLI-162", "Anonyme")));
        assertThrows(AuthenticationException.class,
                () -> service.addClient(0L, client("CLI-162", "Anonyme")));
    }

    @Test
    void utilisateurInconnu() {
        assertThrows(AuthenticationException.class,
                () -> service.addClient(9999L, client("CLI-163", "Fantôme")));
    }

    @Test
    void compteDesactiveRefuse() {
        assertThrows(AuthenticationException.class,
                () -> service.addClient(comptableInactif, client("CLI-164", "Compte off")));
    }
}
