package com.orangia.service;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Role;
import com.orangia.service.support.InMemoryDaos.FakeDemandeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.FERME_B;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sprint 4 - Membre 6 : création, acceptation, refus et annulation des demandes de dépense. */
class DemandeDepenseServiceTest {

    private FakeUtilisateurDAO users;
    private FakeDemandeDepenseDAO demandes;
    private FakeDepenseDAO depenses;
    private DemandeDepenseService service;

    private Long comptable;
    private Long responsableA;
    private Long responsableB;
    private Long rh;
    private Long admin;
    private Long responsableSansFerme;

    @BeforeEach
    void setUp() {
        users = new FakeUtilisateurDAO();
        demandes = new FakeDemandeDepenseDAO();
        depenses = new FakeDepenseDAO();
        service = new DemandeDepenseService(demandes, users);

        comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        responsableA = users.add(user(Role.RESPONSABLE, FERME_A, "ACTIF")).getIdUtilisateur();
        responsableB = users.add(user(Role.RESPONSABLE, FERME_B, "ACTIF")).getIdUtilisateur();
        rh = users.add(user(Role.RH, null, "ACTIF")).getIdUtilisateur();
        admin = users.add(user(Role.ADMINISTRATEUR, null, "ACTIF")).getIdUtilisateur();
        responsableSansFerme = users.add(user(Role.RESPONSABLE, null, "ACTIF")).getIdUtilisateur();
    }

    private static DemandeDepense nouvelleDemande() {
        DemandeDepense d = new DemandeDepense();
        d.setSujet("Réparation pompe");
        d.setCategorie("IRRIGATION");
        d.setMontantEstime(new BigDecimal("2500.00"));
        d.setJustification("Pompe principale en panne");
        return d;
    }

    // ---------------- Création ----------------

    @Test
    @DisplayName("Création : statut EN_ATTENTE, ferme du Responsable, référence générée")
    void creationDemande() {
        DemandeDepense d = nouvelleDemande();
        d.setIdFerme(FERME_B); // doit être ignoré

        DemandeDepense cree = service.createDemande(responsableA, d);

        assertNotNull(cree.getIdDemande());
        assertEquals("EN_ATTENTE", cree.getStatut());
        assertEquals(FERME_A, cree.getIdFerme());
        assertEquals(responsableA, cree.getCreePar());
        assertTrue(cree.getReference().startsWith("DD-"));
        assertEquals(LocalDate.now(), cree.getDateDemande());
        assertNull(cree.getTraiteePar());
        assertNull(cree.getDateDecision());
    }

    @Test
    void creationMontantInvalide() {
        DemandeDepense zero = nouvelleDemande();
        zero.setMontantEstime(BigDecimal.ZERO);
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, zero));

        DemandeDepense negatif = nouvelleDemande();
        negatif.setMontantEstime(new BigDecimal("-5"));
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, negatif));

        DemandeDepense absent = nouvelleDemande();
        absent.setMontantEstime(null);
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, absent));
    }

    @Test
    void creationChampsObligatoires() {
        DemandeDepense sansSujet = nouvelleDemande();
        sansSujet.setSujet(" ");
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, sansSujet));

        DemandeDepense sansCategorie = nouvelleDemande();
        sansCategorie.setCategorie(null);
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, sansCategorie));

        DemandeDepense sansJustification = nouvelleDemande();
        sansJustification.setJustification("");
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, sansJustification));
    }

    @Test
    void creationReferenceTropLongue() {
        DemandeDepense d = nouvelleDemande();
        d.setReference("R".repeat(41));
        assertThrows(BusinessException.class, () -> service.createDemande(responsableA, d));
    }

    @Test
    @DisplayName("Seul un Responsable (avec ferme) crée une demande")
    void creationReserveeAuResponsable() {
        assertThrows(AuthorizationException.class, () -> service.createDemande(comptable, nouvelleDemande()));
        assertThrows(AuthorizationException.class, () -> service.createDemande(rh, nouvelleDemande()));
        assertThrows(AuthorizationException.class, () -> service.createDemande(admin, nouvelleDemande()));
        assertThrows(AuthorizationException.class,
                () -> service.createDemande(responsableSansFerme, nouvelleDemande()));
        assertThrows(AuthenticationException.class, () -> service.createDemande(null, nouvelleDemande()));
    }

    // ---------------- Acceptation / refus ----------------

    @Test
    @DisplayName("Acceptation : statut ACCEPTEE, décideur et date enregistrés")
    void acceptation() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());

        DemandeDepense acceptee = service.acceptDemande(comptable, cree.getIdDemande(), "OK pour budget");

        assertEquals("ACCEPTEE", acceptee.getStatut());
        assertEquals(comptable, acceptee.getTraiteePar());
        assertEquals(LocalDate.now(), acceptee.getDateDecision());
        assertEquals("OK pour budget", acceptee.getCommentaireComptable());
        assertEquals("ACCEPTEE", demandes.findById(cree.getIdDemande()).orElseThrow().getStatut());
    }

    @Test
    void acceptationSansCommentaireUtiliseLeDefaut() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());
        assertEquals("Demande acceptée.",
                service.acceptDemande(comptable, cree.getIdDemande(), null).getCommentaireComptable());
    }

    @Test
    @DisplayName("RÈGLE MÉTIER : une demande acceptée ne crée PAS automatiquement une dépense")
    void acceptationNeCreePasDeDepense() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());

        service.acceptDemande(comptable, cree.getIdDemande(), "OK");

        assertEquals(0, depenses.store.size());
        assertTrue(depenses.findByDemandeId(cree.getIdDemande()).isEmpty());
    }

    @Test
    @DisplayName("Refus : le motif est obligatoire")
    void refusExigeUnMotif() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());

        assertThrows(BusinessException.class, () -> service.refuseDemande(comptable, cree.getIdDemande(), " "));
        assertEquals("EN_ATTENTE", demandes.findById(cree.getIdDemande()).orElseThrow().getStatut());

        DemandeDepense refusee = service.refuseDemande(comptable, cree.getIdDemande(), "Budget épuisé");
        assertEquals("REFUSEE", refusee.getStatut());
        assertEquals("Budget épuisé", refusee.getCommentaireComptable());
        assertEquals(comptable, refusee.getTraiteePar());
    }

    @Test
    @DisplayName("Une demande déjà traitée ne peut plus être acceptée/refusée")
    void doubleDecisionRefusee() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());
        service.acceptDemande(comptable, cree.getIdDemande(), "OK");

        assertThrows(BusinessException.class, () -> service.acceptDemande(comptable, cree.getIdDemande(), "bis"));
        assertThrows(BusinessException.class, () -> service.refuseDemande(comptable, cree.getIdDemande(), "non"));
    }

    @Test
    void demandeInexistante() {
        assertThrows(BusinessException.class, () -> service.acceptDemande(comptable, 999L, "OK"));
        assertThrows(BusinessException.class, () -> service.acceptDemande(comptable, null, "OK"));
    }

    @Test
    @DisplayName("Seul le Comptable décide (Responsable, RH, Admin refusés)")
    void decisionReserveeAuComptable() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());
        Long id = cree.getIdDemande();

        assertThrows(AuthorizationException.class, () -> service.acceptDemande(responsableA, id, "x"));
        assertThrows(AuthorizationException.class, () -> service.acceptDemande(rh, id, "x"));
        assertThrows(AuthorizationException.class, () -> service.acceptDemande(admin, id, "x"));
        assertThrows(AuthorizationException.class, () -> service.refuseDemande(responsableA, id, "x"));
        assertEquals("EN_ATTENTE", demandes.findById(id).orElseThrow().getStatut());
    }

    @Test
    @DisplayName("Historique conservé : aucune suppression après décision")
    void historiqueConserve() {
        DemandeDepense a = service.createDemande(responsableA, nouvelleDemande());
        DemandeDepense b = service.createDemande(responsableA, nouvelleDemande());
        service.acceptDemande(comptable, a.getIdDemande(), "OK");
        service.refuseDemande(comptable, b.getIdDemande(), "Non");

        assertEquals(2, demandes.store.size());
        assertEquals(0, service.getPendingDemandes(comptable).size());
    }

    // ---------------- Annulation ----------------

    @Test
    void annulationParLeCreateur() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());
        DemandeDepense annulee = service.cancelDemande(responsableA, cree.getIdDemande());
        assertEquals("ANNULEE", annulee.getStatut());
        assertEquals(1, demandes.store.size());
    }

    @Test
    @DisplayName("Un Responsable d'une autre ferme ne peut pas annuler la demande")
    void annulationParUnAutreResponsable() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());
        assertThrows(AuthorizationException.class, () -> service.cancelDemande(responsableB, cree.getIdDemande()));
        assertEquals("EN_ATTENTE", demandes.findById(cree.getIdDemande()).orElseThrow().getStatut());
    }

    @Test
    void annulationDUneDemandeDejaTraiteeRefusee() {
        DemandeDepense cree = service.createDemande(responsableA, nouvelleDemande());
        service.acceptDemande(comptable, cree.getIdDemande(), "OK");
        assertThrows(BusinessException.class, () -> service.cancelDemande(responsableA, cree.getIdDemande()));
    }

    // ---------------- Consultation ----------------

    @Test
    @DisplayName("Un Responsable ne voit que les demandes de sa ferme ; le Comptable voit tout")
    void perimetreDeConsultation() {
        service.createDemande(responsableA, nouvelleDemande());
        service.createDemande(responsableB, nouvelleDemande());

        List<DemandeDepense> vuesParA = service.getDemandes(responsableA);
        assertEquals(1, vuesParA.size());
        assertEquals(FERME_A, vuesParA.get(0).getIdFerme());
        assertEquals(2, service.getDemandes(comptable).size());
        assertEquals(2, service.getDemandes(admin).size());
        assertEquals(1, service.getPendingDemandes(responsableB).size());
    }

    @Test
    void responsableNeConsultePasUneAutreFerme() {
        assertThrows(AuthorizationException.class, () -> service.getDemandesByFerme(responsableA, FERME_B));
        assertEquals(0, service.getDemandesByFerme(responsableA, FERME_A).size());
    }

    @Test
    void getDemandeByIdHorsPerimetreInvisible() {
        DemandeDepense cree = service.createDemande(responsableB, nouvelleDemande());
        assertTrue(service.getDemandeById(responsableA, cree.getIdDemande()).isEmpty());
        assertTrue(service.getDemandeById(comptable, cree.getIdDemande()).isPresent());
    }

    @Test
    void rhSansAccesAuModule() {
        assertThrows(AuthorizationException.class, () -> service.getDemandes(rh));
        assertThrows(AuthorizationException.class, () -> service.getPendingDemandes(rh));
    }
}
