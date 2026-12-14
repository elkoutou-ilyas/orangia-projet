package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.OuvrierDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Ouvrier;
import com.orangia.model.TarifOuvrier;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.validation.OuvrierValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class OuvrierServiceTest {

    private FakeOuvrierDAO ouvrierDAO;
    private OuvrierService service;

    @BeforeEach
    void setUp() {
        ouvrierDAO = new FakeOuvrierDAO();
        service = new OuvrierService(
                ouvrierDAO,
                new FakeAffectationDAO(),
                new FakeTarifDAO(),
                new OuvrierValidator()
        );
    }

    @Test
    void creerOuvrierAvecDonneesValidesEtStatutParDefautActif() {
        Ouvrier ouvrier = ouvrierValide("OUV-001");

        Ouvrier cree = service.creerOuvrier(ouvrier);

        assertNotNull(cree.getIdOuvrier());
        assertEquals("OUV-001", cree.getCodeOuvrier());
        assertEquals("ACTIF", cree.getStatut());
        assertEquals(1, ouvrierDAO.findAll().size());
    }

    @Test
    void creerOuvrierRefuseUnCodeDejaUtilise() {
        service.creerOuvrier(ouvrierValide("OUV-001"));

        Ouvrier doublon = ouvrierValide("OUV-001");
        assertThrows(BusinessException.class, () -> service.creerOuvrier(doublon));
        assertEquals(1, ouvrierDAO.findAll().size());
    }

    @Test
    void creerOuvrierRefuseLesDonneesObligatoiresManquantes() {
        Ouvrier invalide = ouvrierValide(" ");

        assertThrows(BusinessException.class, () -> service.creerOuvrier(invalide));
        assertTrue(ouvrierDAO.findAll().isEmpty());
    }

    @Test
    void modifierOuvrierExistantMetAJourSesInformations() {
        Ouvrier initial = service.creerOuvrier(ouvrierValide("OUV-001"));
        initial.setNom("EL AMRANI");
        initial.setTelephone("0612345678");

        assertDoesNotThrow(() -> service.modifierOuvrier(initial));
        Ouvrier actualise = ouvrierDAO.findById(initial.getIdOuvrier()).orElseThrow();
        assertEquals("EL AMRANI", actualise.getNom());
        assertEquals("0612345678", actualise.getTelephone());
    }

    @Test
    void modifierOuvrierInexistantEstRefuse() {
        Ouvrier absent = ouvrierValide("OUV-404");
        absent.setIdOuvrier(404L);

        assertThrows(BusinessException.class, () -> service.modifierOuvrier(absent));
        assertTrue(ouvrierDAO.findAll().isEmpty());
    }

    @Test
    void consultationDesOuvriersAffectesExigeUnResponsableAvecFerme() {
        assertThrows(AuthorizationException.class,
                () -> service.listerAffectesActifsParFermeEtDate(null, LocalDate.now()));

        Utilisateur rh = new Utilisateur();
        rh.setRole(Role.RH);
        rh.setIdFerme(4L);
        assertThrows(AuthorizationException.class,
                () -> service.listerAffectesActifsParFermeEtDate(rh, LocalDate.now()));
    }

    private static Ouvrier ouvrierValide(String code) {
        Ouvrier o = new Ouvrier();
        o.setCodeOuvrier(code);
        o.setNom("EL AMRANI");
        o.setPrenom("YASSINE");
        o.setCin("AB123456");
        o.setDateEmbauche(LocalDate.of(2024, 1, 15));
        o.setPoste("Ouvrier agricole");
        o.setTypeContrat("JOURNALIER");
        o.setCategorieOuvrier("NORMAL");
        return o;
    }

    private static final class FakeOuvrierDAO implements OuvrierDAO {
        private final Map<Long, Ouvrier> data = new LinkedHashMap<>();
        private final AtomicLong sequence = new AtomicLong(1);

        @Override public Ouvrier save(Ouvrier o) {
            o.setIdOuvrier(sequence.getAndIncrement());
            data.put(o.getIdOuvrier(), copy(o));
            return o;
        }
        @Override public void update(Ouvrier o) { data.put(o.getIdOuvrier(), copy(o)); }
        @Override public Optional<Ouvrier> findById(Long id) { return Optional.ofNullable(data.get(id)).map(FakeOuvrierDAO::copy); }
        @Override public Optional<Ouvrier> findByCode(String code) {
            return data.values().stream().filter(o -> code != null && code.equals(o.getCodeOuvrier())).findFirst().map(FakeOuvrierDAO::copy);
        }
        @Override public List<Ouvrier> findAll() { return data.values().stream().map(FakeOuvrierDAO::copy).toList(); }
        @Override public List<Ouvrier> findByFermeId(Long idFerme) { return List.of(); }
        @Override public void updateStatut(Long id, String statut) { Ouvrier o = data.get(id); if (o != null) o.setStatut(statut); }

        private static Ouvrier copy(Ouvrier o) {
            return new Ouvrier(o.getIdOuvrier(), o.getCodeOuvrier(), o.getNom(), o.getPrenom(), o.getCin(),
                    o.getDateNaissance(), o.getPoste(), o.getTypeContrat(), o.getTelephone(), o.getAdresse(),
                    o.getDateEmbauche(), o.getCategorieOuvrier(), o.getStatut());
        }
    }

    private static final class FakeAffectationDAO implements AffectationOuvrierDAO {
        @Override public AffectationOuvrier save(AffectationOuvrier a) { return a; }
        @Override public void update(AffectationOuvrier a) { }
        @Override public Optional<AffectationOuvrier> findById(Long id) { return Optional.empty(); }
        @Override public List<AffectationOuvrier> findByOuvrierId(Long id) { return new ArrayList<>(); }
        @Override public List<AffectationOuvrier> findByFermeId(Long id) { return new ArrayList<>(); }
        @Override public Optional<AffectationOuvrier> findActiveByOuvrierAndDate(Long id, LocalDate date) { return Optional.empty(); }
        @Override public List<AffectationOuvrier> findAll() { return new ArrayList<>(); }
        @Override public List<AffectationOuvrier> findHistorique() { return new ArrayList<>(); }
    }

    private static final class FakeTarifDAO implements TarifOuvrierDAO {
        @Override public TarifOuvrier save(TarifOuvrier t) { return t; }
        @Override public void update(TarifOuvrier t) { }
        @Override public Optional<TarifOuvrier> findById(Long id) { return Optional.empty(); }
        @Override public List<TarifOuvrier> findByOuvrierId(Long id) { return new ArrayList<>(); }
        @Override public Optional<TarifOuvrier> findApplicableTarif(Long id, LocalDate date) { return Optional.empty(); }
        @Override public List<TarifOuvrier> findAll() { return new ArrayList<>(); }
    }
}
