package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Presence;
import com.orangia.model.Salaire;
import com.orangia.model.TarifOuvrier;
import com.orangia.validation.SalaireValidator;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class SalaireServiceTest {
    @Test void calculeSalaireAvecPresenceEtRetard() {
        LocalDate debut=LocalDate.of(2026,1,1), fin=LocalDate.of(2026,1,3);
        TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setMontant(new BigDecimal("100"));
        List<Presence> presences=List.of(presence(debut,"PRESENT",false,false), presence(debut.plusDays(1),"RETARD",false,false));
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->Optional.of(t));
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?presences:null);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        AffectationOuvrierDAO adao=affectationStub(1L, 10L);
        Salaire s=new SalaireService(sdao,pdao,tdao,adao,new SalaireValidator()).calculerSalairePeriode(1L,debut,fin);
        assertEquals(new BigDecimal("200.00"),s.getMontantTotal());
        assertEquals("CALCULE",s.getStatut());
    }
    @Test void absenceJustifieeEtAccepteeEstRemuneree() {
        LocalDate d=LocalDate.of(2026,1,5); TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setMontant(new BigDecimal("90"));
        Presence p=presence(d,"ABSENT",true,true);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(p):null);
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->Optional.of(t));
        AffectationOuvrierDAO adao=affectationStub(1L, 10L);
        Salaire s=new SalaireService(sdao,pdao,tdao,adao,new SalaireValidator()).calculerSalairePeriode(1L,d,d);
        assertEquals(new BigDecimal("90.00"),s.getMontantTotal());
    }
    @Test void refuseCalculSansTarifApplicable() {
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->null); PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->List.of());
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->Optional.empty());
        assertThrows(BusinessException.class,()->new SalaireService(sdao,pdao,tdao,new SalaireValidator())
                .calculerSalairePeriode(1L,LocalDate.now(),LocalDate.now()));
    }
    private static AffectationOuvrierDAO affectationStub(Long idOuvrier, Long idFerme) {
        AffectationOuvrier aff=new AffectationOuvrier();
        aff.setIdOuvrier(idOuvrier); aff.setIdFerme(idFerme); aff.setDateDebut(LocalDate.of(2025,1,1));
        return stub(AffectationOuvrierDAO.class,(m,a)->"findByOuvrierId".equals(m.getName())?List.of(aff):List.of());
    }
    private static Presence presence(LocalDate d,String statut,boolean justifiee,boolean acceptee) { Presence p=new Presence(); p.setDatePresence(d); p.setStatutPresence(statut); p.setAbsenceJustifiee(justifiee); p.setJustificationAcceptee(acceptee); return p; }
}
