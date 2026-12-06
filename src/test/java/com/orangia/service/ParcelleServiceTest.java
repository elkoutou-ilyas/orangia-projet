package com.orangia.service;

import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.model.Ferme;
import com.orangia.model.Parcelle;
import com.orangia.model.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ParcelleServiceTest {

    private FermeServiceTest.InMemoryFermeDAO fermeDAO;
    private InMemoryParcelleDAO parcelleDAO;
    private ParcelleService parcelleService;
    private Ferme ferme1;
    private Ferme ferme2;

    @BeforeEach
    void setUp() {
        fermeDAO = new FermeServiceTest.InMemoryFermeDAO();
        parcelleDAO = new InMemoryParcelleDAO();
        parcelleService = new ParcelleService(fermeDAO, parcelleDAO);

        ferme1 = new Ferme();
        ferme1.setCodeFerme("FRM-1");
        ferme1.setNomFerme("Ferme 1");
        ferme1.setLocalisation("Agadir");
        ferme1.setSuperficie(new BigDecimal("100.00"));
        ferme1.setStatut("ACTIVE");
        fermeDAO.save(ferme1);

        ferme2 = new Ferme();
        ferme2.setCodeFerme("FRM-2");
        ferme2.setNomFerme("Ferme 2");
        ferme2.setLocalisation("Taroudant");
        ferme2.setSuperficie(new BigDecimal("60.00"));
        ferme2.setStatut("ACTIVE");
        fermeDAO.save(ferme2);
    }

    private Parcelle buildParcelle(Long id, Long idFerme, String code, String nom, BigDecimal sup, String statut) {
        Parcelle p = new Parcelle();
        p.setIdParcelle(id);
        p.setIdFerme(idFerme);
        p.setCodeParcelle(code);
        p.setNomParcelle(nom);
        p.setSuperficie(sup);
        p.setVarieteOrange("Navel");
        p.setNombreArbres(300);
        p.setAnneePlantation(2021);
        p.setStatut(statut);
        return p;
    }

    @Test
    void creerModifierDesactiverParcelle_doiventFonctionner() {
        Parcelle p = parcelleService.creerParcelle(
                buildParcelle(null, ferme1.getIdFerme(), "  PCL-1  ", "  Parcelle Nord  ", new BigDecimal("35.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        assertNotNull(p.getIdParcelle());
        assertEquals("PCL-1", p.getCodeParcelle());
        assertEquals("Parcelle Nord", p.getNomParcelle());

        p.setNomParcelle("Parcelle Nord Modifiée");
        parcelleService.modifierParcelle(p, Role.ADMINISTRATEUR);
        assertEquals("Parcelle Nord Modifiée", parcelleDAO.findById(p.getIdParcelle()).orElseThrow().getNomParcelle());

        assertTrue(parcelleService.desactiverParcelle(p.getIdParcelle(), Role.ADMINISTRATEUR));
        assertEquals("INACTIVE", parcelleDAO.findById(p.getIdParcelle()).orElseThrow().getStatut());
    }

    @Test
    void creerParcelle_codeDupliqueOuSuperficieDepassee_doitLeverIllegalStateException() {
        parcelleService.creerParcelle(
                buildParcelle(null, ferme1.getIdFerme(), "PCL-1", "P1", new BigDecimal("70.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );

        assertThrows(IllegalStateException.class, () -> parcelleService.creerParcelle(
                buildParcelle(null, ferme1.getIdFerme(), "pcl-1", "Doublon", new BigDecimal("10.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        ));

        assertThrows(IllegalStateException.class, () -> parcelleService.creerParcelle(
                buildParcelle(null, ferme1.getIdFerme(), "PCL-2", "Trop Grande", new BigDecimal("40.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        ));
    }

    @Test
    void consulterParcellesParFerme_filtreParFermeEtBloqueAutreFermePourResponsable() {
        parcelleService.creerParcelle(
                buildParcelle(null, ferme1.getIdFerme(), "P-F1", "Parcelle F1", new BigDecimal("20.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        parcelleService.creerParcelle(
                buildParcelle(null, ferme2.getIdFerme(), "P-F2", "Parcelle F2", new BigDecimal("20.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );

        List<Parcelle> parcellesF1 = parcelleService.consulterParcellesParFerme(
                ferme1.getIdFerme(), Role.RESPONSABLE, ferme1.getIdFerme()
        );
        assertEquals(1, parcellesF1.size());
        assertEquals("P-F1", parcellesF1.get(0).getCodeParcelle());

        assertThrows(SecurityException.class, () -> parcelleService.consulterParcellesParFerme(
                ferme2.getIdFerme(), Role.RESPONSABLE, ferme1.getIdFerme()
        ));
    }

    static class InMemoryParcelleDAO implements ParcelleDAO {
        private final Map<Long, Parcelle> store = new LinkedHashMap<>();
        private long seq = 1L;

        @Override
        public Optional<Parcelle> findById(Long idParcelle) {
            return Optional.ofNullable(store.get(idParcelle));
        }

        @Override
        public List<Parcelle> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public List<Parcelle> findByFermeId(Long idFerme) {
            return store.values().stream()
                    .filter(p -> Objects.equals(p.getIdFerme(), idFerme))
                    .toList();
        }

        @Override
        public Parcelle save(Parcelle parcelle) {
            if (parcelle.getIdParcelle() == null) {
                parcelle.setIdParcelle(seq++);
            }
            store.put(parcelle.getIdParcelle(), parcelle);
            return parcelle;
        }

        @Override
        public void update(Parcelle parcelle) {
            store.put(parcelle.getIdParcelle(), parcelle);
        }

        @Override
        public boolean deactivate(Long idParcelle) {
            Parcelle p = store.get(idParcelle);
            if (p == null) {
                return false;
            }
            p.setStatut("INACTIVE");
            return true;
        }
    }
}