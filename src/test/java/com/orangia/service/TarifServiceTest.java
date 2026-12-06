package com.orangia.service;

import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.model.Role;
import com.orangia.model.TarifOuvrier;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class TarifServiceTest {
    @Test void creerTarifJournalierPourRH() {
        TarifOuvrierDAO dao = stub(TarifOuvrierDAO.class, (m,a) -> switch(m.getName()) {
            case "findApplicableTarif" -> Optional.empty(); case "save" -> a[0]; default -> null;
        });
        TarifOuvrier t = tarif("JOURNALIER", "150");
        assertSame(t, new TarifService(dao).creerTarif(t, Role.RH));
    }
    @Test void refuseModeRemunerationInvalide() {
        TarifOuvrierDAO dao = stub(TarifOuvrierDAO.class, (m,a) -> Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> new TarifService(dao).creerTarif(tarif("HEBDOMADAIRE","100"), Role.RH));
    }
    @Test void fermeAncienTarifLaVeilleDuNouveau() {
        TarifOuvrier ancien = tarif("JOURNALIER", "120"); ancien.setDateDebut(LocalDate.of(2026,1,1));
        TarifOuvrier nouveau = tarif("JOURNALIER", "150"); nouveau.setDateDebut(LocalDate.of(2026,2,1));
        TarifOuvrierDAO dao = stub(TarifOuvrierDAO.class, (m,a) -> switch(m.getName()) {
            case "findApplicableTarif" -> Optional.of(ancien); case "save" -> a[0]; default -> null;
        });
        new TarifService(dao).creerTarif(nouveau, Role.RH);
        assertEquals(LocalDate.of(2026,1,31), ancien.getDateFin());
    }
    @Test void consultationTarifApplicableAutoriseeRHEtAdminPasResponsable() {
        TarifOuvrier t = tarif("JOURNALIER","150");
        TarifOuvrierDAO dao = stub(TarifOuvrierDAO.class, (m,a) -> Optional.of(t));
        TarifService service = new TarifService(dao);
        assertTrue(service.consulterTarifApplicable(1L, LocalDate.now(), Role.RH).isPresent());
        assertThrows(SecurityException.class, () -> service.consulterTarifApplicable(1L, LocalDate.now(), Role.RESPONSABLE));
    }
    private static TarifOuvrier tarif(String mode, String montant) {
        TarifOuvrier t = new TarifOuvrier(); t.setIdOuvrier(1L); t.setModeRemuneration(mode);
        t.setMontant(new BigDecimal(montant)); t.setDateDebut(LocalDate.of(2026,1,1)); return t;
    }
}

