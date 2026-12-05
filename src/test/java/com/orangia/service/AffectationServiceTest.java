package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Role;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class AffectationServiceTest {
    @Test void affecterOuvrierParRHEnregistreAffectation() {
        List<AffectationOuvrier> saved = new ArrayList<>();
        AffectationOuvrierDAO dao = stub(AffectationOuvrierDAO.class, (m,a) -> switch (m.getName()) {
            case "findActiveByOuvrierAndDate" -> Optional.empty();
            case "save" -> { saved.add((AffectationOuvrier)a[0]); yield a[0]; }
            default -> null;
        });
        AffectationOuvrier a = affectation(10L, 2L, LocalDate.of(2026,1,1));
        AffectationOuvrier result = new AffectationService(dao).affecterOuvrier(a, Role.RH);
        assertSame(a, result); assertEquals(1, saved.size());
    }

    @Test void refuserAffectationPourRoleNonRH() {
        AffectationOuvrierDAO dao = stub(AffectationOuvrierDAO.class, (m,a) -> Optional.empty());
        assertThrows(SecurityException.class, () -> new AffectationService(dao)
                .affecterOuvrier(affectation(10L,2L,LocalDate.now()), Role.RESPONSABLE));
    }

    @Test void transfertFermeAncienneAffectationEtConserveHistorique() {
        AffectationOuvrier ancienne = affectation(10L, 2L, LocalDate.of(2026,1,1));
        List<AffectationOuvrier> historique = new ArrayList<>(List.of(ancienne));
        AffectationOuvrierDAO dao = stub(AffectationOuvrierDAO.class, (m,a) -> switch (m.getName()) {
            case "findActiveByOuvrierAndDate" -> Optional.of(ancienne);
            case "update" -> { yield null; }
            case "save" -> { historique.add((AffectationOuvrier)a[0]); yield a[0]; }
            default -> null;
        });
        AffectationOuvrier nouvelle = new AffectationService(dao).transfererOuvrier(
                10L, 3L, LocalDate.of(2026,2,1), "Mutation", 7L, Role.RH);
        assertEquals(LocalDate.of(2026,1,31), ancienne.getDateFin());
        assertEquals(3L, nouvelle.getIdFerme());
        assertEquals(2, historique.size());
    }

    @Test void historiqueReserveRHouAdmin() {
        AffectationOuvrierDAO dao = stub(AffectationOuvrierDAO.class, (m,a) ->
                m.getName().equals("findByOuvrierId") ? List.of() : null);
        AffectationService service = new AffectationService(dao);
        assertDoesNotThrow(() -> service.consulterHistoriqueOuvrier(10L, Role.RH));
        assertThrows(SecurityException.class, () -> service.consulterHistoriqueOuvrier(10L, Role.COMPTABLE));
    }

    private static AffectationOuvrier affectation(Long ouvrier, Long ferme, LocalDate debut) {
        AffectationOuvrier a = new AffectationOuvrier(); a.setIdOuvrier(ouvrier); a.setIdFerme(ferme); a.setDateDebut(debut); return a;
    }
}