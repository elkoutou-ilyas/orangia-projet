package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.DemandeCorrectionDAO;
import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.OuvrierDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.DemandeCorrection;
import com.orangia.model.FichePresence;
import com.orangia.model.Ouvrier;
import com.orangia.model.Presence;
import com.orangia.model.Role;
import com.orangia.model.Salaire;
import com.orangia.model.TarifOuvrier;
import com.orangia.model.Utilisateur;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.validation.PresenceValidator;
import com.orangia.validation.SalaireValidator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static com.orangia.service.RHTestSupport.stub;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests des règles métier RH (bonus Cabran, Naïb, jours de repos,
 * verrouillage fiche transmise et contrôle rôle Responsable sur correction).
 */
class RHRequirementsPendingTest {

    @Test
    void regleBonusCabranDeuxAbsencesPuisTrois() {
        LocalDate debut = LocalDate.of(2026, 3, 2); // Lundi
        LocalDate fin = LocalDate.of(2026, 3, 6);
        Ouvrier cabran = ouvrier(1L, "CABRAN");

        List<Presence> deuxAbsences = List.of(
                presence(debut, "PRESENT"),
                presence(debut.plusDays(1), "ABSENT"),
                presence(debut.plusDays(2), "ABSENT")
        );
        Salaire avecPrime = creerSalaireService(cabran, deuxAbsences)
                .calculerSalairePeriode(1L, debut, fin);
        assertEquals(new BigDecimal("800.00"), avecPrime.getMontantPrime());

        List<Presence> troisAbsences = List.of(
                presence(debut, "PRESENT"),
                presence(debut.plusDays(1), "ABSENT"),
                presence(debut.plusDays(2), "ABSENT"),
                presence(debut.plusDays(3), "ABSENT")
        );
        Salaire sansPrime = creerSalaireService(cabran, troisAbsences)
                .calculerSalairePeriode(1L, debut, fin);
        assertEquals(new BigDecimal("0.00"), sansPrime.getMontantPrime());
    }

    @Test
    void regleRemunerationSpecifiqueNaib() {
        LocalDate d = LocalDate.of(2026, 3, 2);
        Ouvrier naib = ouvrier(2L, "NAIB");
        List<Presence> presences = List.of(presence(d, "PRESENT"));

        Salaire salaire = creerSalaireService(naib, presences)
                .calculerSalairePeriode(2L, d, d);
        assertEquals(new BigDecimal("0.00"), salaire.getMontantPrime());
        assertEquals(new BigDecimal("100.00"), salaire.getMontantBase());
    }

    @Test
    void dimancheEtJourReposNeComptentPasCommeAbsenceInjustifiee() {
        LocalDate samedi = LocalDate.of(2026, 3, 7);
        LocalDate dimanche = LocalDate.of(2026, 3, 8);
        Ouvrier cabran = ouvrier(3L, "CABRAN");

        // 2 absences injustifiées en semaine + 1 absence le dimanche (jour de repos) -> prime conservée
        List<Presence> presences = List.of(
                presence(LocalDate.of(2026, 3, 2), "ABSENT"),
                presence(LocalDate.of(2026, 3, 3), "ABSENT"),
                presence(samedi, "PRESENT"),
                presence(dimanche, "ABSENT")
        );
        Salaire salaire = creerSalaireService(cabran, presences)
                .calculerSalairePeriode(3L, LocalDate.of(2026, 3, 2), dimanche);
        assertEquals(new BigDecimal("800.00"), salaire.getMontantPrime());
    }

    @Test
    void ficheTransmiseEstVerrouilleePourResponsable() {
        FichePresence ficheTransmise = new FichePresence();
        ficheTransmise.setIdFiche(10L);
        ficheTransmise.setStatut("TRANSMISE");

        FichePresenceDAO ficheDAO = stub(FichePresenceDAO.class,
                (m, a) -> "findById".equals(m.getName()) ? Optional.of(ficheTransmise) : null);
        PresenceDAO presenceDAO = stub(PresenceDAO.class, (m, a) -> Optional.empty());
        PresenceService service = new PresenceService(presenceDAO, ficheDAO, new PresenceValidator());

        Presence p = presence(LocalDate.of(2026, 3, 2), "PRESENT");
        p.setIdOuvrier(1L);
        p.setIdFiche(10L);

        assertThrows(BusinessException.class, () -> service.enregistrerPresence(p));
    }

    @Test
    void demandeCorrectionSoumiseAvecRoleResponsable() {
        Presence p = presence(LocalDate.of(2026, 3, 2), "ABSENT");
        p.setIdPresence(5L);
        PresenceDAO presenceDAO = stub(PresenceDAO.class,
                (m, a) -> "findById".equals(m.getName()) ? Optional.of(p) : Optional.empty());
        DemandeCorrectionDAO demandeDAO = stub(DemandeCorrectionDAO.class,
                (m, a) -> "save".equals(m.getName()) ? a[0] : null);
        CorrectionService service = new CorrectionService(demandeDAO, presenceDAO);

        DemandeCorrection demande = new DemandeCorrection();
        demande.setIdPresence(5L);
        demande.setMotif("Erreur de pointage");
        demande.setDescription("Correction du statut de présence");
        demande.setStatutPresenceDemande("PRESENT");

        Utilisateur comptable = new Utilisateur();
        comptable.setIdUtilisateur(20L);
        comptable.setRole(Role.COMPTABLE);
        assertThrows(AuthorizationException.class, () -> service.soumettreDemande(demande, comptable));

        Utilisateur responsable = new Utilisateur();
        responsable.setIdUtilisateur(21L);
        responsable.setRole(Role.RESPONSABLE);
        DemandeCorrection saved = service.soumettreDemande(demande, responsable);
        assertEquals(21L, saved.getDemandePar());
        assertEquals("EN_ATTENTE", saved.getStatut());
    }

    private static SalaireService creerSalaireService(Ouvrier ouvrier, List<Presence> presences) {
        TarifOuvrier tarif = new TarifOuvrier();
        tarif.setIdTarif(1L);
        tarif.setModeRemuneration("JOURNALIER");
        tarif.setMontant(new BigDecimal("100"));
        tarif.setDateDebut(LocalDate.of(2026, 1, 1));

        AffectationOuvrier aff = new AffectationOuvrier();
        aff.setIdFerme(1L);
        aff.setIdOuvrier(ouvrier.getIdOuvrier());
        aff.setDateDebut(LocalDate.of(2026, 1, 1));

        ParametresTravailSnapshot params = new ParametresTravailSnapshot(
                LocalTime.of(7, 30),
                LocalTime.of(14, 30),
                EnumSet.of(DayOfWeek.SUNDAY),
                new BigDecimal("800"),
                2
        );

        SalaireDAO sdao = stub(SalaireDAO.class, (m, a) -> "save".equals(m.getName()) ? a[0] : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m, a) -> "findValidatedByOuvrierId".equals(m.getName()) ? presences : null);
        TarifOuvrierDAO tdao = stub(TarifOuvrierDAO.class,
                (m, a) -> "findByOuvrierId".equals(m.getName()) ? List.of(tarif) : null);
        AffectationOuvrierDAO adao = stub(AffectationOuvrierDAO.class, (m, a) -> List.of(aff));
        OuvrierDAO odao = stub(OuvrierDAO.class, (m, a) -> "findById".equals(m.getName()) ? Optional.of(ouvrier) : Optional.empty());

        return new SalaireService(sdao, pdao, tdao, adao, odao, () -> params, new SalaireValidator());
    }

    private static Ouvrier ouvrier(Long id, String categorie) {
        Ouvrier o = new Ouvrier();
        o.setIdOuvrier(id);
        o.setCategorieOuvrier(categorie);
        return o;
    }

    private static Presence presence(LocalDate date, String statut) {
        Presence p = new Presence();
        p.setDatePresence(date);
        p.setStatutPresence(statut);
        return p;
    }
}
