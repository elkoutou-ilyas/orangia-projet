package com.orangia.service;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.PaiementExpedition;
import com.orangia.model.Role;
import com.orangia.service.support.InMemoryDaos.FakeExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakePaiementExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.assertMontant;
import static com.orangia.service.support.TestData.expedition;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sprint 4 - Membre 6 : paiements, remboursements, annulations financières et solde net. */
class PaiementExpeditionServiceTest {

    private FakeUtilisateurDAO users;
    private FakeExpeditionDAO expeditions;
    private FakePaiementExpeditionDAO paiements;
    private PaiementExpeditionService service;

    private Long comptable;
    private Long responsable;
    private Long rh;
    private Long admin;
    private Long expConfirmee; // montant dû : 1000.00
    private Long expEnAttente;

    @BeforeEach
    void setUp() {
        users = new FakeUtilisateurDAO();
        expeditions = new FakeExpeditionDAO();
        paiements = new FakePaiementExpeditionDAO();
        paiements.expeditionDAO = expeditions;
        service = new PaiementExpeditionService(paiements, expeditions, users);

        comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        responsable = users.add(user(Role.RESPONSABLE, FERME_A, "ACTIF")).getIdUtilisateur();
        rh = users.add(user(Role.RH, null, "ACTIF")).getIdUtilisateur();
        admin = users.add(user(Role.ADMINISTRATEUR, null, "ACTIF")).getIdUtilisateur();

        expConfirmee = expeditions.save(expedition(FERME_A, 1L, "CONFIRMEE", "1000.00")).getIdExpedition();
        expEnAttente = expeditions.save(expedition(FERME_A, 1L, "EN_ATTENTE", "1000.00")).getIdExpedition();
    }

    private PaiementExpedition payer(String montant) {
        return service.enregistrerPaiement(comptable, expConfirmee, new BigDecimal(montant),
                LocalDate.now(), "VIREMENT", null);
    }

    // ---------------- Paiement ----------------

    @Test
    @DisplayName("Enregistrement d'un paiement partiel")
    void paiementPartiel() {
        PaiementExpedition p = payer("400.00");

        assertNotNull(p.getIdPaiement());
        assertEquals("PAIEMENT", p.getTypeOperation());
        assertEquals(comptable, p.getEnregistrePar());
        assertTrue(p.getReference().startsWith("PAI-"));
        assertMontant("400.00", service.getSoldeNet(comptable, expConfirmee));
    }

    @Test
    @DisplayName("Paiements multiples jusqu'au montant dû exactement")
    void paiementsJusquAuMontantDu() {
        payer("400.00");
        payer("600.00");
        assertMontant("1000.00", service.getSoldeNet(comptable, expConfirmee));
        assertEquals(2, service.getOperationsByExpedition(comptable, expConfirmee).size());
    }

    @Test
    @DisplayName("RÈGLE MÉTIER : le total net ne dépasse jamais le montant dû")
    void depassementRefuse() {
        payer("600.00");
        assertThrows(BusinessException.class, () -> payer("400.01"));
        assertMontant("600.00", service.getSoldeNet(comptable, expConfirmee));
        assertEquals(1, paiements.store.size());

        payer("400.00");
        assertThrows(BusinessException.class, () -> payer("0.01"));
    }

    @Test
    void paiementSurExpeditionNonConfirmeeRefuse() {
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, expEnAttente, new BigDecimal("10"), LocalDate.now(), "ESPECES", null));
    }

    @Test
    void paiementSurExpeditionInexistanteRefuse() {
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, 999L, new BigDecimal("10"), LocalDate.now(), "ESPECES", null));
    }

    @Test
    void montantEtChampsInvalides() {
        assertThrows(BusinessException.class, () -> payer("0"));
        assertThrows(BusinessException.class, () -> payer("-50"));
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, expConfirmee, null, LocalDate.now(), "ESPECES", null));
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, expConfirmee, new BigDecimal("10"), LocalDate.now(), " ", null));
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, expConfirmee, new BigDecimal("10"), LocalDate.now().plusDays(1), "ESPECES", null));
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, null, new BigDecimal("10"), LocalDate.now(), "ESPECES", null));
        assertEquals(0, paiements.store.size());
    }

    @Test
    void referenceFournieConservee() {
        PaiementExpedition p = service.enregistrerPaiement(comptable, expConfirmee,
                new BigDecimal("10"), LocalDate.now(), "CHEQUE", "  CHQ-8841  ");
        assertEquals("CHQ-8841", p.getReference());
    }

    @Test
    void referenceTropLongueRefusee() {
        assertThrows(BusinessException.class, () -> service.enregistrerPaiement(
                comptable, expConfirmee, new BigDecimal("10"), LocalDate.now(), "CHEQUE", "R".repeat(101)));
    }

    // ---------------- Remboursements et annulations ----------------

    @Test
    @DisplayName("Remboursement enregistré comme opération DISTINCTE ; le paiement historique n'est pas modifié")
    void remboursementEstUneOperationDistincte() {
        PaiementExpedition original = payer("600.00");

        PaiementExpedition remb = service.rembourser(comptable, expConfirmee, new BigDecimal("200.00"),
                LocalDate.now(), "VIREMENT", null);

        assertEquals("REMBOURSEMENT", remb.getTypeOperation());
        assertTrue(!remb.getIdPaiement().equals(original.getIdPaiement()));
        assertTrue(remb.getReference().startsWith("RMB-"));

        PaiementExpedition apres = paiements.findById(original.getIdPaiement()).orElseThrow();
        assertEquals("PAIEMENT", apres.getTypeOperation());
        assertMontant("600.00", apres.getMontantPaye());

        assertEquals(2, paiements.store.size());
        assertMontant("400.00", service.getSoldeNet(comptable, expConfirmee));
    }

    @Test
    void remboursementSuperieurAuSoldeRefuse() {
        payer("300.00");
        assertThrows(BusinessException.class, () -> service.rembourser(comptable, expConfirmee,
                new BigDecimal("300.01"), LocalDate.now(), "VIREMENT", null));
        assertEquals(1, paiements.store.size());
    }

    @Test
    void remboursementSansPaiementRefuse() {
        assertThrows(BusinessException.class, () -> service.rembourser(comptable, expConfirmee,
                new BigDecimal("1"), LocalDate.now(), "VIREMENT", null));
    }

    @Test
    @DisplayName("Annulation financière : opération ANNULATION_FINANCIERE, historique intact")
    void annulationFinanciere() {
        payer("1000.00");

        PaiementExpedition annulation = service.traiterAnnulationFinanciere(comptable, expConfirmee,
                new BigDecimal("1000.00"), LocalDate.now(), "VIREMENT", null);

        assertEquals("ANNULATION_FINANCIERE", annulation.getTypeOperation());
        assertTrue(annulation.getReference().startsWith("ANF-"));
        assertMontant("0", service.getSoldeNet(comptable, expConfirmee));
        assertEquals(2, paiements.store.size());
    }

    @Test
    void annulationFinanciereSuperieureAuSoldeRefusee() {
        payer("100.00");
        assertThrows(BusinessException.class, () -> service.traiterAnnulationFinanciere(comptable, expConfirmee,
                new BigDecimal("100.01"), LocalDate.now(), "VIREMENT", null));
    }

    @Test
    @DisplayName("Après un remboursement, un nouveau paiement reste borné par le montant dû (solde NET)")
    void repaiementApresRemboursement() {
        payer("1000.00");
        service.rembourser(comptable, expConfirmee, new BigDecimal("300.00"), LocalDate.now(), "VIREMENT", null);

        payer("300.00");
        assertMontant("1000.00", service.getSoldeNet(comptable, expConfirmee));
        assertThrows(BusinessException.class, () -> payer("0.01"));
    }

    // ---------------- Historique financier ----------------

    @Test
    @DisplayName("Consultation de l'historique financier d'une expédition")
    void historiqueFinancier() {
        payer("500.00");
        payer("200.00");
        service.rembourser(comptable, expConfirmee, new BigDecimal("100.00"), LocalDate.now(), "ESPECES", null);

        List<PaiementExpedition> historique = service.getOperationsByExpedition(comptable, expConfirmee);
        assertEquals(3, historique.size());
        assertEquals("PAIEMENT", historique.get(0).getTypeOperation());
        assertEquals("REMBOURSEMENT", historique.get(2).getTypeOperation());
        assertEquals(3, service.getAllOperations(comptable).size());
        assertEquals(3, service.getAllOperations(admin).size());
        assertTrue(service.getOperationById(comptable, historique.get(0).getIdPaiement()).isPresent());
    }

    @Test
    void historiqueDUneExpeditionInexistante() {
        assertThrows(BusinessException.class, () -> service.getOperationsByExpedition(comptable, 999L));
    }

    // ---------------- Permissions ----------------

    @Test
    @DisplayName("Seul le Comptable enregistre ; Admin en lecture seule ; Responsable et RH sans accès")
    void permissions() {
        BigDecimal dix = new BigDecimal("10");
        assertThrows(AuthorizationException.class, () -> service.enregistrerPaiement(
                responsable, expConfirmee, dix, LocalDate.now(), "ESPECES", null));
        assertThrows(AuthorizationException.class, () -> service.enregistrerPaiement(
                rh, expConfirmee, dix, LocalDate.now(), "ESPECES", null));
        assertThrows(AuthorizationException.class, () -> service.enregistrerPaiement(
                admin, expConfirmee, dix, LocalDate.now(), "ESPECES", null));
        assertThrows(AuthorizationException.class, () -> service.rembourser(
                admin, expConfirmee, dix, LocalDate.now(), "ESPECES", null));
        assertThrows(AuthorizationException.class, () -> service.getAllOperations(responsable));
        assertThrows(AuthorizationException.class, () -> service.getSoldeNet(rh, expConfirmee));
        assertEquals(0, paiements.store.size());
    }

    @Test
    void utilisateurNonAuthentifie() {
        assertThrows(AuthenticationException.class, () -> service.enregistrerPaiement(
                null, expConfirmee, new BigDecimal("10"), LocalDate.now(), "ESPECES", null));
        assertThrows(AuthenticationException.class, () -> service.getAllOperations(404L));
    }
}
