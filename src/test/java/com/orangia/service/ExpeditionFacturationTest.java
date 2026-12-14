package com.orangia.service;

import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Expedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExpeditionFacturationTest {
    private final ExpeditionDAO dao=mock(ExpeditionDAO.class);
    private final StockService stock=mock(StockService.class);
    private final PaiementExpeditionService payments=mock(PaiementExpeditionService.class);
    private final ExpeditionService service=new ExpeditionService(dao,stock,payments);
    private final Utilisateur accountant=actor(Role.COMPTABLE);
    private final Expedition shipment=shipment();

    ExpeditionFacturationTest() {
        when(payments.executerVerrouille(anyLong(),any())).thenAnswer(i -> ((Supplier<?>)i.getArgument(1)).get());
        doAnswer(i -> { ((java.util.function.Consumer<ExpeditionDAO.FinancialState>)i.getArgument(1)).accept(new ExpeditionDAO.FinancialState(BigDecimal.ZERO,ExpeditionService.CONFIRMEE)); return null; })
                .when(dao).updateBillingAtomically(any(),any());
    }

    @Test void computesAndStoresTotalAtCurrencyPrecision() {
        when(dao.findById(4L)).thenReturn(Optional.of(shipment)); when(payments.getSoldeNet(8L,4L)).thenReturn(new BigDecimal("0.00"));
        service.definirFacturation(4L,new BigDecimal("1.25"),new BigDecimal("2.35"),accountant);
        assertEquals(new BigDecimal("2.94"),shipment.getMontantTotal());
        assertEquals(new BigDecimal("1.25"),shipment.getQuantiteFacturee());
        verify(dao).updateBillingAtomically(eq(shipment),any());
    }
    @Test void onlyAccountantCanSetInvoice() {
        Utilisateur manager=actor(Role.RESPONSABLE);
        assertThrows(AuthorizationException.class,()->service.definirFacturation(4L,BigDecimal.ONE,BigDecimal.ONE,manager));
        verifyNoInteractions(dao);
    }
    @Test void requiresConfirmedShipmentAndPositiveInputs() {
        when(dao.findById(4L)).thenReturn(Optional.of(shipment));
        shipment.setStatut(ExpeditionService.EN_ATTENTE_CONFIRMATION);
        assertThrows(BusinessException.class,()->service.definirFacturation(4L,BigDecimal.ONE,BigDecimal.ONE,accountant));
        shipment.setStatut(ExpeditionService.CONFIRMEE);
        assertThrows(BusinessException.class,()->service.definirFacturation(4L,BigDecimal.ZERO,BigDecimal.ONE,accountant));
        verify(dao,never()).updateBillingAtomically(any(),any());
    }
    @Test void invoiceCannotBeLowerThanNetPayments() {
        when(dao.findById(4L)).thenReturn(Optional.of(shipment)); when(payments.getSoldeNet(8L,4L)).thenReturn(new BigDecimal("20.00"));
        assertThrows(BusinessException.class,()->service.definirFacturation(4L,new BigDecimal("2"),new BigDecimal("5"),accountant));
        verify(dao,never()).updateBillingAtomically(any(),any());
    }
    private static Utilisateur actor(Role role){Utilisateur u=new Utilisateur();u.setIdUtilisateur(8L);u.setRole(role);return u;}
    private static Expedition shipment(){Expedition e=new Expedition();e.setIdExpedition(4L);e.setIdFerme(3L);e.setIdClient(9L);e.setReference("EXP-4");e.setDateExpedition(LocalDate.now());e.setQuantiteKg(BigDecimal.TEN);e.setStatut(ExpeditionService.CONFIRMEE);return e;}
}
