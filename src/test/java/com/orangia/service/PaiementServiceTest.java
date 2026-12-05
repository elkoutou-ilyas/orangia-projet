package com.orangia.service;

import com.orangia.dao.interfaces.PaiementSalaireDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.model.*;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class PaiementServiceTest {
    @Test void enregistrePaiementPartielEtCalculeReste() {
        Salaire salaire=new Salaire(); salaire.setIdSalaire(4L); salaire.setMontantTotal(new BigDecimal("500"));
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("findById")?Optional.of(salaire):null);
        java.util.concurrent.atomic.AtomicReference<BigDecimal> totalPaye =
                new java.util.concurrent.atomic.AtomicReference<>(new BigDecimal("100"));
        PaiementSalaireDAO pdao=stub(PaiementSalaireDAO.class,(m,a)->switch(m.getName()) {
            case "getTotalPayeBySalaireId" -> totalPaye.get();
            case "save" -> { PaiementSalaire paiement=(PaiementSalaire)a[0]; totalPaye.updateAndGet(v -> v.add(paiement.getMontantPaye())); yield paiement; }
            default -> null;
        });
        PaiementService service=new PaiementService(connection(),sdao,pdao);
        PaiementSalaire p=new PaiementSalaire(); p.setIdSalaire(4L); p.setDatePaiement(LocalDate.now()); p.setMontantPaye(new BigDecimal("150"));
        assertSame(p,service.enregistrerPaiementSalaire(p,Role.RH));
        assertEquals(new BigDecimal("250"),service.calculerResteAPayer(4L,Role.RH));
    }
    @Test void refusePaiementSuperieurAuSolde() {
        Salaire salaire=new Salaire(); salaire.setIdSalaire(4L); salaire.setMontantTotal(new BigDecimal("200"));
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->Optional.of(salaire));
        PaiementSalaireDAO pdao=stub(PaiementSalaireDAO.class,(m,a)->new BigDecimal("150"));
        PaiementSalaire p=new PaiementSalaire(); p.setIdSalaire(4L); p.setDatePaiement(LocalDate.now()); p.setMontantPaye(new BigDecimal("100"));
        assertThrows(IllegalStateException.class,()->new PaiementService(connection(),sdao,pdao).enregistrerPaiementSalaire(p,Role.RH));
    }
    @Test void refusePaiementParResponsable() {
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->Optional.empty()); PaiementSalaireDAO pdao=stub(PaiementSalaireDAO.class,(m,a)->null);
        PaiementSalaire p=new PaiementSalaire(); p.setIdSalaire(4L); p.setDatePaiement(LocalDate.now()); p.setMontantPaye(BigDecimal.TEN);
        assertThrows(SecurityException.class,()->new PaiementService(connection(),sdao,pdao).enregistrerPaiementSalaire(p,Role.RESPONSABLE));
    }
    private static Connection connection() {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class<?>[]{Connection.class},(p,m,a)->switch(m.getName()) {
            case "getAutoCommit" -> true; case "isClosed" -> false; default -> null;
        });
    }
}

