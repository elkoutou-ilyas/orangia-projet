
package com.orangia.service;

import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Expedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExpeditionServiceTest {

    private ExpeditionDAO expeditionDAO;
    private StockService stockService;
    private ExpeditionService service;

    private Utilisateur responsable;
    private Utilisateur comptable;

    private Expedition expedition;

    @BeforeEach
    void setUp() {
        expeditionDAO = mock(ExpeditionDAO.class);
        stockService = mock(StockService.class);

        service = new ExpeditionService(expeditionDAO, stockService);

        responsable = mock(Utilisateur.class);
        when(responsable.getIdUtilisateur()).thenReturn(1L);
        when(responsable.getIdFerme()).thenReturn(10L);
        when(responsable.getRole()).thenReturn(Role.RESPONSABLE);
        when(responsable.getStatut()).thenReturn("ACTIF");

        comptable = mock(Utilisateur.class);
        when(comptable.getIdUtilisateur()).thenReturn(2L);
        when(comptable.getRole()).thenReturn(Role.COMPTABLE);
        when(comptable.getStatut()).thenReturn("ACTIF");

        expedition = mock(Expedition.class);
        when(expedition.getIdExpedition()).thenReturn(100L);
        when(expedition.getIdFerme()).thenReturn(10L);
        when(expedition.getIdClient()).thenReturn(20L);
        when(expedition.getDateExpedition()).thenReturn(LocalDate.now());
        when(expedition.getQuantiteKg()).thenReturn(new BigDecimal("100"));
        when(expedition.getQuantiteFacturee()).thenReturn(null);
        when(expedition.getPrixUnitaire()).thenReturn(null);
        when(expedition.getMontantTotal()).thenReturn(null);
    }

    // 1. Création valide

    @Test
    void creerAvecDonneesValides() {
        when(expeditionDAO.save(expedition)).thenReturn(expedition);

        Expedition resultat = service.creer(expedition, responsable);

        assertNotNull(resultat);
        verify(expedition).setStatut(ExpeditionService.BROUILLON);
        verify(expedition).setCreePar(1L);
        verify(expeditionDAO).save(expedition);
    }

    // 2. Création avec une expedition null

    @Test
    void creerAvecExpeditionNull() {
        assertThrows(
                BusinessException.class,
                () -> service.creer(null, responsable));

        verify(expeditionDAO, never()).save(any());
    }

    // 3. Refus d'une ferme différente

    @Test
    void creerPourUneAutreFerme() {
        when(expedition.getIdFerme()).thenReturn(99L);

        assertThrows(
                AuthorizationException.class,
                () -> service.creer(expedition, responsable));

        verify(expeditionDAO, never()).save(any());
    }

    // 4. Quantité physique négative

    @Test
    void creerAvecQuantiteNegative() {
        when(expedition.getQuantiteKg()).thenReturn(new BigDecimal("-10"));

        assertThrows(
                BusinessException.class,
                () -> service.creer(expedition, responsable));

        verify(expeditionDAO, never()).save(any());
    }

    // 5. Quantité physique égale à zéro

    @Test
    void creerAvecQuantiteZero() {
        when(expedition.getQuantiteKg()).thenReturn(BigDecimal.ZERO);

        assertThrows(
                BusinessException.class,
                () -> service.creer(expedition, responsable));
    }

    // 6. Date passée

    @Test
    void creerAvecDateDansLePasse() {
        when(expedition.getDateExpedition())
                .thenReturn(LocalDate.now().minusDays(1));

        assertThrows(
                BusinessException.class,
                () -> service.creer(expedition, responsable));
    }

    // 7. Quantité facturée négative

    @Test
    void creerAvecQuantiteFactureeNegative() {
        when(expedition.getQuantiteFacturee())
                .thenReturn(new BigDecimal("-5"));

        assertThrows(
                BusinessException.class,
                () -> service.creer(expedition, responsable));
    }

    // 8. Prix unitaire négatif

    @Test
    void creerAvecPrixNegatif() {
        when(expedition.getPrixUnitaire())
                .thenReturn(new BigDecimal("-2"));

        assertThrows(
                BusinessException.class,
                () -> service.creer(expedition, responsable));
    }

    @Test
    void responsableNePeutPasCreerUneExpeditionAvecDesDonneesFinancieres() {
        when(expedition.getQuantiteFacturee()).thenReturn(new BigDecimal("100"));
        when(expedition.getPrixUnitaire()).thenReturn(new BigDecimal("5"));
        when(expedition.getMontantTotal()).thenReturn(new BigDecimal("500"));

        assertThrows(AuthorizationException.class, () -> service.creer(expedition, responsable));
        verify(expeditionDAO, never()).save(any());
    }

    @Test
    void responsableNeReçoitAucuneDonneeFinanciereDepuisSesLectures() {
        Expedition facturee = new Expedition();
        facturee.setIdExpedition(100L);
        facturee.setIdFerme(10L);
        facturee.setIdClient(20L);
        facturee.setReference("EXP-100");
        facturee.setDateExpedition(LocalDate.now());
        facturee.setQuantiteKg(new BigDecimal("100"));
        facturee.setQuantiteFacturee(new BigDecimal("90"));
        facturee.setPrixUnitaire(new BigDecimal("5"));
        facturee.setMontantTotal(new BigDecimal("450"));
        facturee.setStatut(ExpeditionService.CONFIRMEE);
        when(expeditionDAO.findByFermeId(10L)).thenReturn(List.of(facturee));
        when(expeditionDAO.findById(100L)).thenReturn(Optional.of(facturee));

        Expedition fromList = service.listerParFerme(10L, responsable).getFirst();
        Expedition fromDetail = service.obtenirParId(100L, responsable);

        for (Expedition visible : List.of(fromList, fromDetail)) {
            assertEquals(new BigDecimal("100"), visible.getQuantiteKg());
            assertNull(visible.getQuantiteFacturee());
            assertNull(visible.getPrixUnitaire());
            assertNull(visible.getMontantTotal());
        }
        // The object read from DAO stays intact; only the Responsable projection is redacted.
        assertEquals(new BigDecimal("450"), facturee.getMontantTotal());
    }

    // 9. Soumission d'une expedition

    @Test
    void soumettreExpeditionBrouillon() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.BROUILLON);

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        when(stockService.verifierDisponibilite(
                10L, new BigDecimal("100"), responsable)).thenReturn(true);

        service.soumettre(100L, responsable);

        verify(stockService).verifierDisponibilite(
                10L, new BigDecimal("100"), responsable);

        verify(expedition).setStatut(
                ExpeditionService.EN_ATTENTE_CONFIRMATION);

        verify(expeditionDAO).update(expedition);
    }

    // 10. Soumission d'une expedition inexistante

    @Test
    void soumettreExpeditionIntrouvable() {
        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.empty());

        assertThrows(
                BusinessException.class,
                () -> service.soumettre(100L, responsable));
    }

    // 11. Confirmation par le comptable

    @Test
    void confirmerExpeditionEnAttente() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.EN_ATTENTE_CONFIRMATION);

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        when(stockService.verifierDisponibilite(
                10L, new BigDecimal("100"), comptable)).thenReturn(true);

        service.confirmer(100L, comptable);

        verify(stockService).verifierDisponibilite(
                10L, new BigDecimal("100"), comptable);

        verify(expedition).setStatut(ExpeditionService.CONFIRMEE);
        verify(expedition).setConfirmePar(2L);
        verify(expeditionDAO).update(expedition);
    }

    // 12. Confirmation avec un mauvais statut

    @Test
    void confirmerExpeditionAvecMauvaisStatut() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.BROUILLON);

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        assertThrows(
                BusinessException.class,
                () -> service.confirmer(100L, comptable));

        verify(expeditionDAO, never()).update(any());
    }

    // 13. Refus sans motif

    @Test
    void refuserSansMotif() {
        assertThrows(
                BusinessException.class,
                () -> service.refuser(100L, "  ", comptable));
    }

    // 14. Refus avec motif

    @Test
    void refuserAvecMotif() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.EN_ATTENTE_CONFIRMATION);

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        service.refuser(100L, "Stock insuffisant", comptable);

        verify(expedition).setStatut(ExpeditionService.REFUSEE);
        verify(expedition).setMotifRefus("Stock insuffisant");
        verify(expeditionDAO).update(expedition);
    }

    // 15. Demande de révision

    @Test
    void demanderRevisionExpeditionConfirmee() {
        Expedition actuelle = mock(Expedition.class);

        when(actuelle.getStatut())
                .thenReturn(ExpeditionService.CONFIRMEE);
        when(actuelle.getIdFerme()).thenReturn(10L);
        when(actuelle.getCreePar()).thenReturn(1L);
        when(actuelle.getReference()).thenReturn("EXP-2026-001");

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(actuelle));

        service.demanderRevision(expedition, responsable);

        verify(expedition).setStatut(
                ExpeditionService.REVISION_EN_ATTENTE);
        verify(expedition).setIdFerme(10L);
        verify(expedition).setCreePar(1L);
        verify(expedition).setReference("EXP-2026-001");
        verify(expeditionDAO).update(expedition);
    }

    // 16. Demande d'annulation sans motif

    @Test
    void demanderAnnulationSansMotif() {
        assertThrows(
                BusinessException.class,
                () -> service.demanderAnnulation(100L, "", responsable));
    }

    // 17. Demande d'annulation valide

    @Test
    void demanderAnnulationValide() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.CONFIRMEE);

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        service.demanderAnnulation(
                100L, "Erreur dans la commande", responsable);

        verify(expedition).setStatut(
                ExpeditionService.ANNULATION_EN_ATTENTE);

        verify(expedition).setMotifAnnulation(
                "Erreur dans la commande");

        verify(expeditionDAO).update(expedition);
    }

    // 18. Confirmation de l'annulation

    @Test
    void confirmerAnnulationValide() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.ANNULATION_EN_ATTENTE);

        when(expedition.getMotifAnnulation())
                .thenReturn("Erreur dans la commande");

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        service.confirmerAnnulation(100L, comptable);

        verify(expedition).setAnnulePar(2L);
        verify(expedition).setDateAnnulation(any());
        verify(expeditionDAO).update(expedition);
        verify(expeditionDAO).cancel(100L);
    }

    // 19. Confirmation d'annulation sans motif enregistré

    @Test
    void confirmerAnnulationSansMotifEnregistre() {
        when(expedition.getStatut())
                .thenReturn(ExpeditionService.ANNULATION_EN_ATTENTE);

        when(expedition.getMotifAnnulation()).thenReturn(" ");

        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        assertThrows(
                BusinessException.class,
                () -> service.confirmerAnnulation(100L, comptable));

        verify(expeditionDAO, never()).cancel(100L);
    }

    // 20. Consultation par identifiant

    @Test
    void obtenirExpeditionParId() {
        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.of(expedition));

        Expedition resultat = service.obtenirParId(100L, comptable);

        assertNotNull(resultat);
        assertEquals(100L, resultat.getIdExpedition());
    }

    // 21. Consultation d'une expedition inexistante

    @Test
    void obtenirExpeditionIntrouvable() {
        when(expeditionDAO.findById(100L))
                .thenReturn(Optional.empty());

        assertThrows(
                BusinessException.class,
                () -> service.obtenirParId(100L, comptable));
    }

    // 22. Liste des expeditions en attente

    @Test
    void listerExpeditionsEnAttente() {
        when(expeditionDAO.findPendingConfirmation())
                .thenReturn(List.of(expedition));

        List<Expedition> resultat = service.listerEnAttente(comptable);

        assertEquals(1, resultat.size());
        verify(expeditionDAO).findPendingConfirmation();
    }

    // 23. Responsable non autorisé à confirmer

    @Test
    void responsableNePeutPasConfirmer() {
        assertThrows(
                AuthorizationException.class,
                () -> service.confirmer(100L, responsable));

        verify(expeditionDAO, never()).update(any());
    }
}
