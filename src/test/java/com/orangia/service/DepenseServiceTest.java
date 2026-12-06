package com.orangia.service;

import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Depense;
import com.orangia.model.Role;
import com.orangia.service.support.InMemoryDaos.FakeDemandeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.FERME_B;
import static com.orangia.service.support.TestData.assertMontant;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sprint 4 - Membre 6 : enregistrement des dépenses réelles, calculs et consultation par période. */
class DepenseServiceTest {

    private FakeUtilisateurDAO users;
    private FakeDepenseDAO depenses;
    private FakeDemandeDepenseDAO demandes;
    private DepenseService service;

    private Long comptable;
    private Long responsable;
    private Long rh;
    private Long admin;

    @BeforeEach
    void setUp() {
        users = new FakeUtilisateurDAO();
        depenses = new FakeDepenseDAO();
        demandes = new FakeDemandeDepenseDAO();
        service = new DepenseService(depenses, demandes, users);

        comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        responsable = users.add(user(Role.RESPONSABLE, FERME_A, "ACTIF")).getIdUtilisateur();
        rh = users.add(user(Role.RH, null, "ACTIF")).getIdUtilisateur();
        admin = users.add(user(Role.ADMINISTRATEUR, null, "ACTIF")).getIdUtilisateur();
    }

    private static Depense nouvelleDepense(Long idFerme, String montant) {
        Depense d = new Depense();
        d.setIdFerme(idFerme);
        d.setCategorie("carburant");
        d.setMontant(new BigDecimal(montant));
        d.setDateDepense(LocalDate.now());
        d.setModePaiement("ESPECES");
        return d;
    }

    private DemandeDepense demande(Long idFerme, String statut) {
        DemandeDepense d = new DemandeDepense();
        d.setIdFerme(idFerme);
        d.setReference("DD-" + System.nanoTime());
        d.setStatut(statut);
        return demandes.save(d);
    }

    // ---------------- Enregistrement ----------------

    @Test
    @DisplayName("Enregistrement d'une dépense réelle")
    void enregistrementDepense() {
        Depense cree = service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "1200.50"));

        assertNotNull(cree.getIdDepense());
        assertEquals("ENREGISTREE", cree.getStatut());
        assertEquals("CARBURANT", cree.getCategorie());
        assertEquals(comptable, cree.getEnregistrePar());
        assertTrue(cree.getReference().startsWith("DP-"));
        assertMontant("1200.50", cree.getMontant());
        assertEquals(1, depenses.store.size());
    }

    @Test
    void montantInvalideRefuse() {
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "0")));
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "-10")));
        Depense sansMontant = nouvelleDepense(FERME_A, "1");
        sansMontant.setMontant(null);
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, sansMontant));
        assertEquals(0, depenses.store.size());
    }

    @Test
    void categorieInvalideRefusee() {
        Depense d = nouvelleDepense(FERME_A, "100");
        d.setCategorie("CADEAUX");
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, d));
    }

    @Test
    void toutesLesCategoriesAutoriseesAcceptees() {
        String[] categories = {"MAIN_OEUVRE", "MATERIEL", "CARBURANT", "ENTRETIEN",
                "IRRIGATION", "ENGRAIS", "ELECTRICITE", "AUTRES"};
        for (String categorie : categories) {
            Depense d = nouvelleDepense(FERME_A, "10");
            d.setCategorie(categorie);
            assertEquals(categorie, service.enregistrerDepense(comptable, d).getCategorie());
        }
    }

    @Test
    void fermeEtModePaiementObligatoires() {
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, nouvelleDepense(null, "100")));
        Depense sansMode = nouvelleDepense(FERME_A, "100");
        sansMode.setModePaiement(" ");
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, sansMode));
    }

    @Test
    void dateFutureRefusee() {
        Depense d = nouvelleDepense(FERME_A, "100");
        d.setDateDepense(LocalDate.now().plusDays(1));
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, d));
    }

    @Test
    void dateAbsenteRemplaceeParAujourdhui() {
        Depense d = nouvelleDepense(FERME_A, "100");
        d.setDateDepense(null);
        assertEquals(LocalDate.now(), service.enregistrerDepense(comptable, d).getDateDepense());
    }

    @Test
    void referenceTropLongueRefusee() {
        Depense d = nouvelleDepense(FERME_A, "100");
        d.setReference("X".repeat(41));
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, d));
    }

    // ---------------- Liaison avec une demande ----------------

    @Test
    @DisplayName("Liaison facultative avec une demande ACCEPTÉE de la même ferme")
    void liaisonAvecDemandeAcceptee() {
        DemandeDepense acceptee = demande(FERME_A, "ACCEPTEE");
        Depense d = nouvelleDepense(FERME_A, "800");
        d.setIdDemande(acceptee.getIdDemande());

        Depense cree = service.enregistrerDepense(comptable, d);

        assertEquals(acceptee.getIdDemande(), cree.getIdDemande());
        assertEquals(1, service.getDepensesByDemande(comptable, acceptee.getIdDemande()).size());
    }

    @Test
    void liaisonAvecDemandeNonAccepteeRefusee() {
        for (String statut : new String[]{"EN_ATTENTE", "REFUSEE", "ANNULEE"}) {
            DemandeDepense dem = demande(FERME_A, statut);
            Depense d = nouvelleDepense(FERME_A, "800");
            d.setIdDemande(dem.getIdDemande());
            assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, d),
                    "Liaison à une demande " + statut + " devrait être refusée");
        }
        assertEquals(0, depenses.store.size());
    }

    @Test
    void liaisonAvecDemandeDUneAutreFermeRefusee() {
        DemandeDepense autre = demande(FERME_B, "ACCEPTEE");
        Depense d = nouvelleDepense(FERME_A, "800");
        d.setIdDemande(autre.getIdDemande());
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, d));
    }

    @Test
    void liaisonAvecDemandeInexistanteRefusee() {
        Depense d = nouvelleDepense(FERME_A, "800");
        d.setIdDemande(12345L);
        assertThrows(BusinessException.class, () -> service.enregistrerDepense(comptable, d));
    }

    // ---------------- Consultation et calculs ----------------

    @Test
    @DisplayName("Consultation par période (bornes incluses) et par ferme")
    void consultationParPeriodeEtFerme() {
        LocalDate aujourdhui = LocalDate.now();
        Depense ancienne = nouvelleDepense(FERME_A, "100");
        ancienne.setDateDepense(aujourdhui.minusDays(40));
        service.enregistrerDepense(comptable, ancienne);
        Depense recenteA = nouvelleDepense(FERME_A, "200");
        recenteA.setDateDepense(aujourdhui.minusDays(2));
        service.enregistrerDepense(comptable, recenteA);
        Depense recenteB = nouvelleDepense(FERME_B, "300");
        recenteB.setDateDepense(aujourdhui);
        service.enregistrerDepense(comptable, recenteB);

        List<Depense> periode = service.getDepensesByPeriod(comptable, aujourdhui.minusDays(7), aujourdhui);
        assertEquals(2, periode.size());
        assertEquals(2, service.getDepensesByFerme(comptable, FERME_A).size());
        assertEquals(3, service.getAllDepenses(comptable).size());
        assertEquals(3, service.getAllDepenses(admin).size());
    }

    @Test
    @DisplayName("Calcul : le total des dépenses d'une période est exact (BigDecimal)")
    void totalDesDepensesDUnePeriode() {
        service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "0.10"));
        service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "0.20"));
        service.enregistrerDepense(comptable, nouvelleDepense(FERME_B, "1234.55"));

        BigDecimal total = BigDecimal.ZERO;
        for (Depense d : service.getDepensesByPeriod(comptable, LocalDate.now(), LocalDate.now())) {
            total = total.add(d.getMontant());
        }
        assertMontant("1234.85", total);
    }

    @Test
    void periodeInvalideRefusee() {
        LocalDate aujourdhui = LocalDate.now();
        assertThrows(BusinessException.class,
                () -> service.getDepensesByPeriod(comptable, aujourdhui, aujourdhui.minusDays(1)));
        assertThrows(BusinessException.class, () -> service.getDepensesByPeriod(comptable, null, aujourdhui));
    }

    // ---------------- Annulation ----------------

    @Test
    @DisplayName("Annulation : statut ANNULEE, montant historique inchangé, aucune suppression")
    void annulationConserveLHistorique() {
        Depense cree = service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "450.00"));

        Depense annulee = service.annulerDepense(comptable, cree.getIdDepense(), "Doublon");

        assertEquals("ANNULEE", annulee.getStatut());
        assertEquals("Doublon", annulee.getMotifAnnulation());
        assertMontant("450.00", annulee.getMontant());
        assertEquals(1, depenses.store.size());
        assertEquals("ANNULEE", depenses.findById(cree.getIdDepense()).orElseThrow().getStatut());
    }

    @Test
    void annulationSansMotifOuDoubleAnnulationRefusee() {
        Depense cree = service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "50"));
        assertThrows(BusinessException.class, () -> service.annulerDepense(comptable, cree.getIdDepense(), " "));

        service.annulerDepense(comptable, cree.getIdDepense(), "Erreur de saisie");
        assertThrows(BusinessException.class, () -> service.annulerDepense(comptable, cree.getIdDepense(), "Encore"));
        assertThrows(BusinessException.class, () -> service.annulerDepense(comptable, 999L, "Inexistante"));
    }

    // ---------------- Permissions ----------------

    @Test
    @DisplayName("Responsable et RH n'ont aucun accès financier ; l'Admin est en lecture seule")
    void permissions() {
        Depense d = nouvelleDepense(FERME_A, "100");
        assertThrows(AuthorizationException.class, () -> service.enregistrerDepense(responsable, d));
        assertThrows(AuthorizationException.class, () -> service.enregistrerDepense(rh, d));
        assertThrows(AuthorizationException.class, () -> service.enregistrerDepense(admin, d));

        Depense cree = service.enregistrerDepense(comptable, nouvelleDepense(FERME_A, "100"));
        assertThrows(AuthorizationException.class, () -> service.getAllDepenses(responsable));
        assertThrows(AuthorizationException.class, () -> service.getAllDepenses(rh));
        assertThrows(AuthorizationException.class, () -> service.annulerDepense(admin, cree.getIdDepense(), "x"));
        assertTrue(service.getDepenseById(admin, cree.getIdDepense()).isPresent());
    }

    @Test
    void utilisateurNonAuthentifie() {
        assertThrows(AuthenticationException.class,
                () -> service.enregistrerDepense(null, nouvelleDepense(FERME_A, "100")));
        assertThrows(AuthenticationException.class,
                () -> service.enregistrerDepense(9999L, nouvelleDepense(FERME_A, "100")));
    }
}
