
package com.orangia.service;

import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.StockDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StockServiceTest {

    private StockDAO stockDAO;
    private FermeDAO fermeDAO;
    private StockService service;

    private Utilisateur responsable;
    private Ferme ferme;

    @BeforeEach
    void setUp() {

        stockDAO = mock(StockDAO.class);
        fermeDAO = mock(FermeDAO.class);

        service = new StockService(stockDAO, fermeDAO);

        responsable = mock(Utilisateur.class);

        when(responsable.getIdUtilisateur()).thenReturn(1L);
        when(responsable.getRole()).thenReturn(Role.RESPONSABLE);
        when(responsable.getIdFerme()).thenReturn(10L);
        when(responsable.getStatut()).thenReturn("ACTIF");

        ferme = mock(Ferme.class);

        when(ferme.getStatut()).thenReturn("ACTIVE");

        when(fermeDAO.findById(10L))
                .thenReturn(Optional.of(ferme));
    }

    // 1. Consultation du stock disponible
    @Test
    void testConsulterStockDisponible() {

        BigDecimal stock = new BigDecimal("500");

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.of(stock));

        BigDecimal resultat = service.consulterStockDisponible(10L, responsable);

        assertEquals(0, stock.compareTo(resultat));

        verify(stockDAO).findStockByFermeId(10L);
    }

    // 2. Stock introuvable
    @Test
    void testStockIntrouvable() {

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.empty());

        assertThrows(
                BusinessException.class,
                () -> service.consulterStockDisponible(10L, responsable));
    }

    // 3. Ferme introuvable
    @Test
    void testFermeIntrouvable() {

        when(fermeDAO.findById(99L))
                .thenReturn(Optional.empty());

        assertThrows(
                BusinessException.class,
                () -> service.consulterStockDisponible(99L, responsable));
    }

    // 4. Ferme inactive
    @Test
    void testRefuserFermeInactive() {

        when(ferme.getStatut()).thenReturn("INACTIVE");

        assertThrows(
                BusinessException.class,
                () -> service.consulterStockDisponible(10L, responsable));
    }

    // 5. Responsable accès à une autre ferme
    @Test
    void testRefuserAccesAutreFerme() {

        when(fermeDAO.findById(20L))
                .thenReturn(Optional.of(ferme));

        assertThrows(
                AuthorizationException.class,
                () -> service.consulterStockDisponible(20L, responsable));

        verify(stockDAO, never()).findStockByFermeId(20L);
    }

    // 6. Identifiant ferme obligatoire
    @Test
    void testRefuserIdFermeNull() {

        assertThrows(
                BusinessException.class,
                () -> service.consulterStockDisponible(null, responsable));
    }

    // 7. Quantité disponible
    @Test
    void testVerifierDisponibilitePositive() {

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.of(new BigDecimal("500")));

        boolean resultat = service.verifierDisponibilite(
                10L,
                new BigDecimal("200"),
                responsable);

        assertTrue(resultat);
    }

    // 8. Quantité insuffisante
    @Test
    void testVerifierDisponibiliteInsuffisante() {

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.of(new BigDecimal("100")));

        boolean resultat = service.verifierDisponibilite(
                10L,
                new BigDecimal("200"),
                responsable);

        assertFalse(resultat);
    }

    // 9. Quantité égale au stock disponible
    @Test
    void testVerifierDisponibiliteExacte() {

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.of(new BigDecimal("100")));

        boolean resultat = service.verifierDisponibilite(
                10L,
                new BigDecimal("100"),
                responsable);

        assertTrue(resultat);
    }

    // 10. Refuser quantité nulle
    @Test
    void testRefuserQuantiteNulle() {

        assertThrows(
                BusinessException.class,
                () -> service.verifierDisponibilite(
                        10L,
                        BigDecimal.ZERO,
                        responsable));

        verifyNoInteractions(stockDAO);
    }

    // 11. Refuser quantité négative
    @Test
    void testRefuserQuantiteNegative() {

        assertThrows(
                BusinessException.class,
                () -> service.verifierDisponibilite(
                        10L,
                        new BigDecimal("-10"),
                        responsable));
    }

    // 12. Refuser quantité null
    @Test
    void testRefuserQuantiteNull() {

        assertThrows(
                BusinessException.class,
                () -> service.verifierDisponibilite(
                        10L,
                        null,
                        responsable));
    }

    // 13. Exiger stock suffisant
    @Test
    void testExigerStockSuffisant() {

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.of(new BigDecimal("500")));

        assertDoesNotThrow(
                () -> service.exigerStockSuffisant(
                        10L,
                        new BigDecimal("300"),
                        responsable));
    }

    // 14. Exiger stock insuffisant
    @Test
    void testExigerStockInsuffisant() {

        when(stockDAO.findStockByFermeId(10L))
                .thenReturn(Optional.of(new BigDecimal("100")));

        assertThrows(
                BusinessException.class,
                () -> service.exigerStockSuffisant(
                        10L,
                        new BigDecimal("200"),
                        responsable));
    }

    // 15. Administrateur consulte tous les stocks
    @Test
    void testAdministrateurConsulterTousLesStocks() {

        Utilisateur admin = mock(Utilisateur.class);

        when(admin.getIdUtilisateur()).thenReturn(2L);
        when(admin.getRole()).thenReturn(Role.ADMINISTRATEUR);
        when(admin.getStatut()).thenReturn("ACTIF");

        Map<Long, BigDecimal> stocks = new LinkedHashMap<>();
        stocks.put(10L, new BigDecimal("500"));
        stocks.put(20L, new BigDecimal("300"));

        when(stockDAO.findAllStock()).thenReturn(stocks);

        Map<Long, BigDecimal> resultat = service.consulterTousLesStocks(admin);

        assertEquals(2, resultat.size());
        assertEquals(0,
                new BigDecimal("500").compareTo(resultat.get(10L)));
    }

    // 16. Responsable ne consulte pas tous les stocks
    @Test
    void testResponsableRefuserTousLesStocks() {

        assertThrows(
                AuthorizationException.class,
                () -> service.consulterTousLesStocks(responsable));
    }

    // 17. Comptable consulte tous les stocks
    @Test
    void testComptableConsulterTousLesStocks() {

        Utilisateur comptable = mock(Utilisateur.class);

        when(comptable.getIdUtilisateur()).thenReturn(3L);
        when(comptable.getRole()).thenReturn(Role.COMPTABLE);
        when(comptable.getStatut()).thenReturn("ACTIF");

        when(stockDAO.findAllStock())
                .thenReturn(new LinkedHashMap<>());

        assertNotNull(
                service.consulterTousLesStocks(comptable));
    }

    // 18. Utilisateur inactif
    @Test
    void testRefuserUtilisateurInactif() {

        when(responsable.getStatut()).thenReturn("INACTIF");

        assertThrows(
                AuthorizationException.class,
                () -> service.consulterStockDisponible(10L, responsable));
    }

    // 19. Utilisateur null
    @Test
    void testRefuserUtilisateurNull() {

        assertThrows(
                AuthorizationException.class,
                () -> service.consulterStockDisponible(10L, null));
    }

    // 20. Liste des stocks non modifiable
    @Test
    void testTousLesStocksNonModifiables() {

        Utilisateur admin = mock(Utilisateur.class);

        when(admin.getIdUtilisateur()).thenReturn(2L);
        when(admin.getRole()).thenReturn(Role.ADMINISTRATEUR);
        when(admin.getStatut()).thenReturn("ACTIF");

        Map<Long, BigDecimal> stocks = new LinkedHashMap<>();
        stocks.put(10L, new BigDecimal("500"));

        when(stockDAO.findAllStock()).thenReturn(stocks);

        Map<Long, BigDecimal> resultat = service.consulterTousLesStocks(admin);

        assertThrows(
                UnsupportedOperationException.class,
                () -> resultat.put(20L, new BigDecimal("100")));
    }
}
