package com.orangia.service;

import com.orangia.dao.interfaces.*;
import com.orangia.model.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RapportServiceTest {

    @Test
    void rapportGlobalAssembleOperationsAvecFiltresEtCoutsRHAgreges() {
        LocalDate debut = LocalDate.of(2026, 6, 1);
        LocalDate fin = LocalDate.of(2026, 6, 30);
        RecolteDAO recoltes = mock(RecolteDAO.class);
        ExpeditionDAO expeditions = mock(ExpeditionDAO.class);
        DepenseDAO depenses = mock(DepenseDAO.class);
        DemandeDepenseDAO demandes = mock(DemandeDepenseDAO.class);
        PaiementExpeditionDAO paiements = mock(PaiementExpeditionDAO.class);
        StockDAO stock = mock(StockDAO.class);
        FermeDAO fermes = mock(FermeDAO.class);
        ClientDAO clients = mock(ClientDAO.class);

        Parcelle parcelle = new Parcelle();
        parcelle.setIdFerme(10L);
        Recolte recolte = new Recolte();
        recolte.setReference("REC-1"); recolte.setDateRecolte(debut.plusDays(1));
        recolte.setQuantiteKg(new BigDecimal("100")); recolte.setStatut("ENREGISTREE");
        recolte.setParcelle(parcelle);
        when(recoltes.findByPeriod(debut, fin)).thenReturn(List.of(recolte));

        Expedition expedition = new Expedition();
        expedition.setIdExpedition(100L); expedition.setIdFerme(10L); expedition.setIdClient(20L);
        expedition.setReference("EXP-1"); expedition.setDateExpedition(debut.plusDays(2));
        expedition.setQuantiteKg(new BigDecimal("80")); expedition.setMontantTotal(new BigDecimal("500"));
        expedition.setStatut("CONFIRMEE");
        when(expeditions.findAll()).thenReturn(List.of(expedition));

        PaiementExpedition paiement = new PaiementExpedition();
        paiement.setIdExpedition(100L); paiement.setReference("PAY-1"); paiement.setTypeOperation("PAIEMENT");
        paiement.setDatePaiement(debut.plusDays(3)); paiement.setMontantPaye(new BigDecimal("200"));
        when(paiements.findAll()).thenReturn(List.of(paiement));

        Depense depense = new Depense();
        depense.setIdFerme(10L); depense.setReference("DEP-1"); depense.setCategorie("CARBURANT");
        depense.setMontant(new BigDecimal("80")); depense.setDateDepense(debut.plusDays(4));
        depense.setStatut("ENREGISTREE");
        when(depenses.findByPeriod(debut, fin)).thenReturn(List.of(depense));

        DemandeDepense demande = new DemandeDepense();
        demande.setIdFerme(10L); demande.setReference("DEM-1"); demande.setCategorie("MATERIEL");
        demande.setSujet("Pompe"); demande.setMontantEstime(new BigDecimal("150"));
        demande.setDateDemande(debut.plusDays(5)); demande.setStatut("EN_ATTENTE");
        when(demandes.findAll()).thenReturn(List.of(demande));

        Ferme ferme = new Ferme(); ferme.setIdFerme(10L); ferme.setNomFerme("Ferme Agadir");
        Client client = new Client(); client.setIdClient(20L); client.setNomClient("Client Atlas");
        when(fermes.findAll()).thenReturn(List.of(ferme));
        when(clients.findAll()).thenReturn(List.of(client));
        when(stock.findAllStock()).thenReturn(Map.of(10L, new BigDecimal("620")));

        RapportService service = new RapportService(recoltes, expeditions, depenses, demandes,
                paiements, stock, fermes, clients, (from, to) -> Map.of(10L, new BigDecimal("3000")));
        Utilisateur comptable = new Utilisateur(); comptable.setIdUtilisateur(7L); comptable.setRole(Role.COMPTABLE);

        RapportService.RapportDetail result = service.genererRapportDetail(debut, fin,
                RapportService.TypeRapport.GLOBAL, new RapportService.FiltresRapport(null, null, null, null), comptable);

        assertEquals("100", result.synthese().get("Récoltes (kg)"));
        assertEquals("500", result.synthese().get("Ventes confirmées (DH)"));
        assertEquals("200", result.synthese().get("Paiements reçus pendant la période (DH)"));
        assertEquals("300", result.synthese().get("Reste à encaisser sur les expéditions de la période (DH)"));
        assertEquals("80", result.synthese().get("Dépenses réelles (DH)"));
        assertEquals("150", result.synthese().get("Demandes estimées (DH)"));
        assertEquals("1", result.synthese().get("Demandes en attente"));
        assertEquals("3000", result.synthese().get("Coûts salariaux agrégés RH (DH)"));
        assertTrue(result.lignes().stream().anyMatch(row -> row.contains("Client Atlas")));
        assertTrue(result.lignes().stream().anyMatch(row -> row.contains("Ferme Agadir")));
    }

    @Test
    void rapportRefuseUnUtilisateurQuiNestNiComptableNiAdmin() {
        RapportService service = new RapportService(mock(RecolteDAO.class), mock(ExpeditionDAO.class), mock(DepenseDAO.class));
        Utilisateur responsable = new Utilisateur(); responsable.setIdUtilisateur(1L); responsable.setRole(Role.RESPONSABLE);
        assertThrows(com.orangia.exception.AuthorizationException.class, () -> service.genererRapportDetail(
                LocalDate.now(), LocalDate.now(), RapportService.TypeRapport.GLOBAL, null, responsable));
    }
}
