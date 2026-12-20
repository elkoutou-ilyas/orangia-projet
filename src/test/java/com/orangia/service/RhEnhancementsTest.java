package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.OuvrierDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Ouvrier;
import com.orangia.model.Presence;
import com.orangia.model.Salaire;
import com.orangia.model.TarifOuvrier;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.util.PdfGenerator;
import com.orangia.validation.OuvrierValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RhEnhancementsTest {

    @Test
    void ouvrierValidatorAccepteVirementRibValideEtRefuseRibManquant() {
        OuvrierValidator validator = new OuvrierValidator();

        Ouvrier ok = new Ouvrier();
        ok.setCodeOuvrier("OUV-100");
        ok.setNom("BENALI");
        ok.setPrenom("Ali");
        ok.setCin("AA123456");
        ok.setPoste("Ouvrier agricole");
        ok.setCategorieOuvrier("CABRAN");
        ok.setDateEmbauche(LocalDate.now().minusDays(5));
        ok.setTypeRemuneration("MENSUEL");
        ok.setSalaireMensuelFixe(new BigDecimal("3000"));
        ok.setModePaiementDefaut("VIREMENT_RIB");
        ok.setRibBancaire("2308 1012 3456 7890 1234 5678");
        assertDoesNotThrow(() -> validator.validateForCreate(ok));
        assertEquals("230810123456789012345678", ok.getRibBancaire());
        assertEquals("2308 •••• 5678", ok.getRibMasque());

        Ouvrier sansRib = new Ouvrier();
        sansRib.setCodeOuvrier("OUV-101");
        sansRib.setNom("TAZI");
        sansRib.setPrenom("Omar");
        sansRib.setCin("BB987654");
        sansRib.setPoste("Ouvrier agricole");
        sansRib.setCategorieOuvrier("NORMAL");
        sansRib.setDateEmbauche(LocalDate.now().minusDays(2));
        sansRib.setTypeRemuneration("HORAIRE");
        sansRib.setModePaiementDefaut("VIREMENT_RIB");
        sansRib.setRibBancaire("");
        assertThrows(BusinessException.class, () -> validator.validateForCreate(sansRib));
    }

    @Test
    void salaireHoraireUtiliseTauxAdminEtHeuresPointees() {
        OuvrierDAO ouvrierDao = mock(OuvrierDAO.class);
        AffectationOuvrierDAO affDao = mock(AffectationOuvrierDAO.class);
        PresenceDAO presenceDao = mock(PresenceDAO.class);
        TarifOuvrierDAO tarifDao = mock(TarifOuvrierDAO.class);
        SalaireDAO salaireDao = mock(SalaireDAO.class);

        Ouvrier o = new Ouvrier();
        o.setIdOuvrier(7L);
        o.setCodeOuvrier("OUV-H1");
        o.setNom("KHALIL");
        o.setPrenom("Sara");
        o.setCin("CC111222");
        o.setPoste("Ouvrière");
        o.setCategorieOuvrier("NORMAL");
        o.setDateEmbauche(LocalDate.of(2026, 1, 1));
        o.setTypeRemuneration("HORAIRE");

        AffectationOuvrier aff = new AffectationOuvrier();
        aff.setIdOuvrier(7L);
        aff.setIdFerme(1L);
        aff.setDateDebut(LocalDate.of(2026, 1, 1));

        Presence p = new Presence();
        p.setIdFiche(10L);
        p.setIdOuvrier(7L);
        p.setDatePresence(LocalDate.of(2026, 3, 2));
        p.setStatutPresence("PRESENT");
        p.setHeuresTravaillees(new BigDecimal("7"));
        p.setHoraireComplet(true);

        when(ouvrierDao.findById(7L)).thenReturn(Optional.of(o));
        when(affDao.findByOuvrierId(7L)).thenReturn(List.of(aff));
        when(presenceDao.findValidatedByOuvrierId(7L)).thenReturn(List.of(p));
        when(tarifDao.findByOuvrierId(7L)).thenReturn(List.of());
        when(tarifDao.save(any(TarifOuvrier.class))).thenAnswer(inv -> {
            TarifOuvrier t = inv.getArgument(0);
            t.setIdTarif(99L);
            return t;
        });
        when(salaireDao.save(any(Salaire.class))).thenAnswer(inv -> inv.getArgument(0));

        ParametresTravailSnapshot snap = new ParametresTravailSnapshot(
                LocalTime.of(7, 30), LocalTime.of(14, 30),
                EnumSet.of(DayOfWeek.SUNDAY), new BigDecimal("800"), 2,
                new BigDecimal("13"), new BigDecimal("120"), new BigDecimal("7"));

        SalaireService service = new SalaireService(salaireDao, presenceDao, tarifDao, affDao, ouvrierDao, () -> snap, null);
        Salaire s = service.calculerSalairePeriode(7L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
        assertEquals(0, new BigDecimal("91.00").compareTo(s.getMontantBase()));
        assertEquals(0, BigDecimal.ZERO.compareTo(s.getMontantPrime()));
        assertEquals(0, new BigDecimal("91.00").compareTo(s.getMontantTotal()));
    }

    @Test
    void pdfDashboardColoreGenereUnFichierValide(@TempDir Path dir) throws Exception {
        Path pdf = dir.resolve("dashboard-rh-test.pdf");
        PdfGenerator.DashboardReportSpec spec = new PdfGenerator.DashboardReportSpec(
                "Tableau de bord RH",
                "Export de test complet",
                "ESPACE RH",
                "Toutes les fermes | 01/03/2026 → 31/03/2026",
                List.of(
                        new PdfGenerator.KpiCard("Taux présence", "94.2%", "Période active"),
                        new PdfGenerator.KpiCard("Masse salariale", "45 000 DH", "Calculée"),
                        new PdfGenerator.KpiCard("Primes Cabran", "3 200 DH", "4 éligibles"),
                        new PdfGenerator.KpiCard("Virements RIB", "75%", "33 750 DH")
                ),
                "Répartition par type", "18", "Ouvriers",
                List.of(
                        new PdfGenerator.ChartItem("Journalier", 10),
                        new PdfGenerator.ChartItem("Horaire", 5),
                        new PdfGenerator.ChartItem("Mensuel", 3)
                ),
                "Classement fermes",
                List.of(
                        new PdfGenerator.ChartItem("Ferme Agadir", 20000),
                        new PdfGenerator.ChartItem("Ferme Taroudant", 15000),
                        new PdfGenerator.ChartItem("Ferme Marrakech", 10000)
                ),
                "DH",
                "Tendance journalière", "Présents", "Absents",
                List.of(
                        new PdfGenerator.TrendPoint("01/03", 16, 2),
                        new PdfGenerator.TrendPoint("02/03", 17, 1),
                        new PdfGenerator.TrendPoint("03/03", 18, 0)
                ),
                "Détail salaires",
                List.of("Ouvrier", "Type", "Total", "Statut"),
                List.of(
                        List.of("AIT ALI", "Journalier", "2 400 DH", "✓ Virement RIB effectué"),
                        List.of("EL FASSI", "Mensuel", "3 800 DH", "✓ Payé")
                ),
                "TOTAL : 6 200 DH"
        );
        PdfGenerator.generateDashboardReport(pdf, spec);
        assertTrue(Files.exists(pdf));
        assertTrue(Files.size(pdf) > 5000, "Le PDF coloré avec graphiques doit être substantiel.");
    }
}
