package com.orangia.service;

import com.orangia.dao.interfaces.DashboardDAO;
import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.NotificationDAO;
import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.dao.interfaces.StockDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.Depense;
import com.orangia.model.Expedition;
import com.orangia.model.Notification;
import com.orangia.model.Parcelle;
import com.orangia.model.Recolte;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.service.RapportService.RapportActivite;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.orangia.service.RHTestSupport.stub;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Sprint 4 - Membre 6 : tests Comptabilité sur RapportService, DashboardService,
 * NotificationService et accès lecture seule RecolteService / StockService.
 */
class ComptabiliteModulesEnAttenteTest {

    @Test
    void rapportsEtIndicateursFinanciers() {
        LocalDate debut = LocalDate.of(2026, 4, 1);
        LocalDate fin = LocalDate.of(2026, 4, 30);

        Recolte r = new Recolte();
        r.setStatut("ENREGISTREE");
        r.setQuantiteKg(new BigDecimal("1000"));

        Expedition e = new Expedition();
        e.setStatut("CONFIRMEE");
        e.setDateExpedition(LocalDate.of(2026, 4, 15));
        e.setQuantiteKg(new BigDecimal("500"));
        e.setMontantTotal(new BigDecimal("5000.00"));

        Depense d = new Depense();
        d.setStatut("ENREGISTREE");
        d.setMontant(new BigDecimal("1200.00"));

        RecolteDAO rdao = stub(RecolteDAO.class, (m, a) -> "findByPeriod".equals(m.getName()) ? List.of(r) : List.of());
        ExpeditionDAO edao = stub(ExpeditionDAO.class, (m, a) -> "findAll".equals(m.getName()) ? List.of(e) : List.of());
        DepenseDAO ddao = stub(DepenseDAO.class, (m, a) -> "findByPeriod".equals(m.getName()) ? List.of(d) : List.of());

        RapportService service = new RapportService(rdao, edao, ddao);
        RapportActivite rapport = service.genererRapportActivite(debut, fin, acteur(1L, Role.COMPTABLE));

        assertEquals(new BigDecimal("5000.00"), rapport.getChiffreAffaires());
        assertEquals(new BigDecimal("1200.00"), rapport.getTotalDepenses());
        assertEquals(new BigDecimal("3800.00"), rapport.getResultatBrut());
    }

    @Test
    void dashboardComptable() {
        Map<String, Object> kpis = Map.of("chiffreAffaires", new BigDecimal("12000.00"), "depenses", new BigDecimal("3000.00"));
        DashboardDAO dao = stub(DashboardDAO.class, (m, a) -> "findComptableDashboard".equals(m.getName()) ? kpis : Map.of());
        DashboardService service = new DashboardService(dao);

        Map<String, Object> result = service.obtenirDashboardComptable(acteur(1L, Role.COMPTABLE));
        assertEquals(new BigDecimal("12000.00"), result.get("chiffreAffaires"));
        assertThrows(AuthorizationException.class,
                () -> service.obtenirDashboardComptable(acteur(2L, Role.RESPONSABLE)));
    }

    @Test
    void comptableNePeutPasModifierUneRecolte() {
        RecolteDAO rdao = stub(RecolteDAO.class, (m, a) -> Optional.empty());
        ParcelleDAO pdao = stub(ParcelleDAO.class, (m, a) -> Optional.empty());
        RecolteService service = new RecolteService(rdao, pdao);

        Recolte r = new Recolte();
        r.setIdRecolte(1L);
        r.setDateRecolte(LocalDate.of(2026, 4, 10));
        r.setQuantiteKg(new BigDecimal("200"));
        Parcelle p = new Parcelle();
        p.setIdParcelle(1L);
        r.setParcelle(p);

        assertThrows(AuthorizationException.class, () -> service.modifier(r, acteur(1L, Role.COMPTABLE)));
    }

    @Test
    void comptableConsulteRecoltesEtStockEnLectureSeule() {
        RecolteDAO rdao = stub(RecolteDAO.class, (m, a) -> "findAll".equals(m.getName()) ? List.of(new Recolte()) : List.of());
        ParcelleDAO pdao = stub(ParcelleDAO.class, (m, a) -> Optional.empty());
        RecolteService recolteService = new RecolteService(rdao, pdao);

        StockDAO sdao = stub(StockDAO.class, (m, a) -> "findAllStock".equals(m.getName())
                ? Map.of(1L, new BigDecimal("750.00")) : Optional.empty());
        FermeDAO fdao = stub(FermeDAO.class, (m, a) -> Optional.empty());
        StockService stockService = new StockService(sdao, fdao);

        Utilisateur comptable = acteur(1L, Role.COMPTABLE);
        assertEquals(1, recolteService.listerToutes(comptable).size());
        assertEquals(new BigDecimal("750.00"), stockService.consulterTousLesStocks(comptable).get(1L));
    }

    @Test
    void notificationsDecisionDemandeDepense() {
        NotificationDAO ndao = stub(NotificationDAO.class, (m, a) -> "save".equals(m.getName()) ? a[0] : List.of());
        NotificationService service = new NotificationService(ndao);

        Notification notif = service.creerNotification(
                15L,
                "Décision demande de dépense",
                "Votre demande de dépense a été acceptée.",
                "INFO"
        );
        assertEquals(15L, notif.getIdUtilisateur());
        assertFalse(notif.isLu());
        assertEquals("INFO", notif.getTypeNotification());
    }

    private static Utilisateur acteur(Long id, Role role) {
        Utilisateur u = new Utilisateur();
        u.setIdUtilisateur(id);
        u.setRole(role);
        u.setStatut("ACTIF");
        return u;
    }
}
