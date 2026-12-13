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
        TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setModeRemuneration("JOURNALIER"); t.setMontant(new BigDecimal("100")); t.setDateDebut(LocalDate.of(2025,1,1));
        List<Presence> presences=List.of(presence(debut,"PRESENT",false,false), presence(debut.plusDays(1),"RETARD",false,false));
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(t):null);
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findValidatedByOuvrierId")?presences:null);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        AffectationOuvrierDAO adao=affectationStub(1L, 10L);
        Salaire s=new SalaireService(sdao,pdao,tdao,adao,new SalaireValidator()).calculerSalairePeriode(1L,debut,fin);
        assertEquals(new BigDecimal("200.00"),s.getMontantTotal());
        assertEquals("CALCULE",s.getStatut());
    }
    @Test void absenceJustifieeEtAccepteeEstRemuneree() {
        LocalDate d=LocalDate.of(2026,1,5); TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setModeRemuneration("JOURNALIER"); t.setMontant(new BigDecimal("90")); t.setDateDebut(LocalDate.of(2025,1,1));
        Presence p=presence(d,"ABSENT",true,true);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findValidatedByOuvrierId")?List.of(p):null);
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(t):null);
        AffectationOuvrierDAO adao=affectationStub(1L, 10L);
        Salaire s=new SalaireService(sdao,pdao,tdao,adao,new SalaireValidator()).calculerSalairePeriode(1L,d,d);
        assertEquals(new BigDecimal("0.00"),s.getMontantTotal());
    }
    @Test void refuseCalculSansTarifApplicable() {
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->null); PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->List.of());
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of():null);
        assertThrows(BusinessException.class,()->new SalaireService(sdao,pdao,tdao,new SalaireValidator())
                .calculerSalairePeriode(1L,LocalDate.now(),LocalDate.now()));
    }

    @Test void calculeLeSalaireHoraireDepuisLesHeuresValidees() {
        LocalDate d=LocalDate.of(2026,1,5);
        TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setModeRemuneration("HORAIRE"); t.setMontant(new BigDecimal("20")); t.setDateDebut(LocalDate.of(2025,1,1));
        Presence p=presence(d,"PRESENT",false,false);
        p.setHeureArrivee(java.time.LocalTime.of(8,0)); p.setHeureDepart(java.time.LocalTime.of(13,0));
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findValidatedByOuvrierId")?List.of(p):null);
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(t):null);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        Salaire salaire=new SalaireService(sdao,pdao,tdao,affectationStub(1L,10L),new SalaireValidator())
                .calculerSalairePeriode(1L,d,d);
        assertEquals(new BigDecimal("100.00"),salaire.getMontantBase());
    }

    @Test void conserveLeForfaitMensuelSansProrataAutomatique() {
        LocalDate d=LocalDate.of(2026,1,5);
        TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setModeRemuneration("MENSUEL"); t.setMontant(new BigDecimal("3000")); t.setDateDebut(LocalDate.of(2025,1,1));
        Presence p=presence(d,"ABSENT",false,false);
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findValidatedByOuvrierId")?List.of(p):null);
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(t):null);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        Salaire salaire=new SalaireService(sdao,pdao,tdao,affectationStub(1L,10L),new SalaireValidator())
                .calculerSalairePeriode(1L,d,d);
        assertEquals(new BigDecimal("3000.00"),salaire.getMontantBase());
    }

    @Test void appliqueLesTarifsJournaliersSelonLeurDateDEffet() {
        LocalDate debut=LocalDate.of(2026,1,1), fin=LocalDate.of(2026,1,3);
        TarifOuvrier ancien=new TarifOuvrier(); ancien.setIdTarif(1L); ancien.setModeRemuneration("JOURNALIER");
        ancien.setMontant(new BigDecimal("100")); ancien.setDateDebut(debut); ancien.setDateFin(debut.plusDays(1));
        TarifOuvrier nouveau=new TarifOuvrier(); nouveau.setIdTarif(2L); nouveau.setModeRemuneration("JOURNALIER");
        nouveau.setMontant(new BigDecimal("120")); nouveau.setDateDebut(debut.plusDays(2));
        Presence p1=presence(debut.plusDays(1),"PRESENT",false,false);
        Presence p2=presence(debut.plusDays(2),"PRESENT",false,false);
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->m.getName().equals("findValidatedByOuvrierId")?List.of(p1,p2):null);
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(ancien,nouveau):null);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        Salaire salaire=new SalaireService(sdao,pdao,tdao,affectationStub(1L,10L),new SalaireValidator())
                .calculerSalairePeriode(1L,debut,fin);
        assertEquals(new BigDecimal("220.00"),salaire.getMontantBase());
        assertTrue(salaire.getDetailCalcul().contains("\"id\":1"));
        assertTrue(salaire.getDetailCalcul().contains("\"id\":2"));
    }

    @Test void paieLeMontantMensuelFixePourChaqueMoisPartielSelectionne() {
        LocalDate debut=LocalDate.of(2026,1,15), fin=LocalDate.of(2026,2,10);
        TarifOuvrier t=new TarifOuvrier(); t.setIdTarif(2L); t.setModeRemuneration("MENSUEL");
        t.setMontant(new BigDecimal("3000")); t.setDateDebut(LocalDate.of(2025,1,1));
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->List.of());
        TarifOuvrierDAO tdao=stub(TarifOuvrierDAO.class,(m,a)->m.getName().equals("findByOuvrierId")?List.of(t):null);
        SalaireDAO sdao=stub(SalaireDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);
        Salaire salaire=new SalaireService(sdao,pdao,tdao,affectationStub(1L,10L),new SalaireValidator())
                .calculerSalairePeriode(1L,debut,fin);
        assertEquals(new BigDecimal("6000.00"),salaire.getMontantBase());
    }
    private static AffectationOuvrierDAO affectationStub(Long idOuvrier, Long idFerme) {
        AffectationOuvrier aff=new AffectationOuvrier();
        aff.setIdOuvrier(idOuvrier); aff.setIdFerme(idFerme); aff.setDateDebut(LocalDate.of(2025,1,1));
        return stub(AffectationOuvrierDAO.class,(m,a)->"findByOuvrierId".equals(m.getName())?List.of(aff):List.of());
    }
    private static Presence presence(LocalDate d,String statut,boolean justifiee,boolean acceptee) { Presence p=new Presence(); p.setDatePresence(d); p.setStatutPresence(statut); p.setAbsenceJustifiee(justifiee); p.setJustificationAcceptee(acceptee); return p; }
}
