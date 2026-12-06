package com.orangia.service;

import com.orangia.dao.interfaces.PaiementSalaireDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.model.Role;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class RapportRHServiceTest {
    @Test void comptableObtientUniquementCoutsAgregesParFerme() {
        Map<Long,BigDecimal> couts=Map.of(2L,new BigDecimal("1250.00"),3L,new BigDecimal("900.00"));
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("findCoutAgregeParPeriode")?couts:null);
        PaiementSalaireDAO pdao=stub(PaiementSalaireDAO.class,(m,a)->null);
        Map<Long,BigDecimal> result=new RapportRHService(sdao,pdao).genererCoutsSalariauxAgregesParFerme(
                LocalDate.of(2026,1,1),LocalDate.of(2026,1,31),Role.COMPTABLE);
        assertEquals(couts,result); assertFalse(result.containsKey(100L));
    }
    @Test void refuseCoutsAgregesPourResponsable() {
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->Map.of()); PaiementSalaireDAO pdao=stub(PaiementSalaireDAO.class,(m,a)->null);
        assertThrows(SecurityException.class,()->new RapportRHService(sdao,pdao)
                .genererCoutsSalariauxAgregesParFerme(LocalDate.now(),LocalDate.now(),Role.RESPONSABLE));
    }
    @Test void refusePeriodeInversee() {
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->List.of()); PaiementSalaireDAO pdao=stub(PaiementSalaireDAO.class,(m,a)->List.of());
        assertThrows(IllegalArgumentException.class,()->new RapportRHService(sdao,pdao)
                .genererRapportSalairesPeriode(LocalDate.now(),LocalDate.now().minusDays(1),Role.RH));
    }
}
