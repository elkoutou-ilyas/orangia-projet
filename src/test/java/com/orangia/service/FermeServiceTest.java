package com.orangia.service;

import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.OffsetDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class FermeServiceTest {

    private InMemoryFermeDAO fermeDAO;
    private InMemoryUtilisateurDAO utilisateurDAO;
    private FermeService fermeService;

    @BeforeEach
    void setUp() {
        fermeDAO = new InMemoryFermeDAO();
        utilisateurDAO = new InMemoryUtilisateurDAO();
        Connection conn = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAutoCommit" -> true;
                    case "isClosed" -> false;
                    default -> null;
                }
        );
        fermeService = new FermeService(conn, fermeDAO, utilisateurDAO);
    }

    private Ferme buildFerme(Long id, String code, String nom, String loc, BigDecimal sup, String statut) {
        Ferme f = new Ferme();
        f.setIdFerme(id);
        f.setCodeFerme(code);
        f.setNomFerme(nom);
        f.setLocalisation(loc);
        f.setSuperficie(sup);
        f.setStatut(statut);
        return f;
    }

    @Test
    void creerFerme_valideParAdmin_doitEnregistrerEtTrimChamps() {
        Ferme created = fermeService.creerFerme(
                buildFerme(null, "  FRM-100  ", "  Ferme Atlas  ", "  Agadir  ", new BigDecimal("60.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        assertNotNull(created.getIdFerme());
        assertEquals("FRM-100", created.getCodeFerme());
        assertEquals("Ferme Atlas", created.getNomFerme());
        assertEquals("Agadir", created.getLocalisation());
    }

    @Test
    void creerFerme_codeExisteDeja_doitLeverIllegalStateException() {
        fermeService.creerFerme(
                buildFerme(null, "FRM-100", "Ferme 1", "Agadir", new BigDecimal("40.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        assertThrows(IllegalStateException.class, () -> fermeService.creerFerme(
                buildFerme(null, "frm-100", "Ferme 2", "Taroudant", new BigDecimal("30.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        ));
    }

    @Test
    void creerFerme_roleNonAdmin_doitLeverSecurityException() {
        assertThrows(SecurityException.class, () -> fermeService.creerFerme(
                buildFerme(null, "FRM-101", "Ferme Interdite", "Agadir", new BigDecimal("20.00"), "ACTIVE"),
                Role.RESPONSABLE
        ));
    }

    @Test
    void modifierFerme_existante_doitMettreAJour() {
        Ferme saved = fermeService.creerFerme(
                buildFerme(null, "FRM-200", "Avant Modif", "Agadir", new BigDecimal("50.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        Ferme mod = buildFerme(saved.getIdFerme(), "FRM-200", "Après Modif", "Aourir", new BigDecimal("55.00"), "ACTIVE");
        Ferme updated = fermeService.modifierFerme(mod, Role.ADMINISTRATEUR);
        assertEquals("Après Modif", updated.getNomFerme());
        assertEquals("Aourir", updated.getLocalisation());
        assertEquals(new BigDecimal("55.00"), updated.getSuperficie());
    }

    @Test
    void desactiverFerme_existante_doitPasserStatutInactive() {
        Ferme saved = fermeService.creerFerme(
                buildFerme(null, "FRM-300", "Ferme à Désactiver", "Agadir", new BigDecimal("25.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        assertTrue(fermeService.desactiverFerme(saved.getIdFerme(), Role.ADMINISTRATEUR));
        assertEquals("INACTIVE", fermeDAO.findById(saved.getIdFerme()).orElseThrow().getStatut());
    }

    @Test
    void attribuerResponsablePrincipal_unSeulResponsableActifParFerme() {
        Ferme ferme = fermeService.creerFerme(
                buildFerme(null, "FRM-400", "Ferme Resp", "Agadir", new BigDecimal("70.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );

        Utilisateur resp1 = new Utilisateur();
        resp1.setIdUtilisateur(10L);
        resp1.setRole(Role.RESPONSABLE);
        resp1.setStatut("ACTIF");
        utilisateurDAO.saveUser(resp1);

        Utilisateur resp2 = new Utilisateur();
        resp2.setIdUtilisateur(20L);
        resp2.setRole(Role.RESPONSABLE);
        resp2.setStatut("ACTIF");
        utilisateurDAO.saveUser(resp2);

        fermeService.attribuerResponsablePrincipal(ferme.getIdFerme(), 10L, Role.ADMINISTRATEUR);
        assertEquals(10L, utilisateurDAO.findResponsableActifByFermeId(ferme.getIdFerme()).orElseThrow().getIdUtilisateur());

        fermeService.attribuerResponsablePrincipal(ferme.getIdFerme(), 20L, Role.ADMINISTRATEUR);
        assertEquals(20L, utilisateurDAO.findResponsableActifByFermeId(ferme.getIdFerme()).orElseThrow().getIdUtilisateur());
        assertNull(utilisateurDAO.findById(10L).orElseThrow().getIdFerme());
    }

    @Test
    void consulterFermes_responsableNeConsulteQueSaFerme() {
        Ferme f1 = fermeService.creerFerme(
                buildFerme(null, "FRM-501", "Ferme 1", "Agadir", new BigDecimal("30.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );
        fermeService.creerFerme(
                buildFerme(null, "FRM-502", "Ferme 2", "Taroudant", new BigDecimal("40.00"), "ACTIVE"),
                Role.ADMINISTRATEUR
        );

        List<Ferme> visibles = fermeService.consulterFermes(Role.RESPONSABLE, f1.getIdFerme());
        assertEquals(1, visibles.size());
        assertEquals(f1.getIdFerme(), visibles.get(0).getIdFerme());
    }

    static class InMemoryFermeDAO implements FermeDAO {
        private final Map<Long, Ferme> store = new LinkedHashMap<>();
        private long seq = 1L;

        @Override
        public Optional<Ferme> findById(Long idFerme) {
            return Optional.ofNullable(store.get(idFerme));
        }

        @Override
        public List<Ferme> findAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public Ferme save(Ferme ferme) {
            if (ferme.getIdFerme() == null) {
                ferme.setIdFerme(seq++);
            }
            store.put(ferme.getIdFerme(), ferme);
            return ferme;
        }

        @Override
        public Ferme update(Ferme ferme) {
            store.put(ferme.getIdFerme(), ferme);
            return ferme;
        }

        @Override
        public boolean deactivate(Long idFerme) {
            Ferme f = store.get(idFerme);
            if (f == null) {
                return false;
            }
            f.setStatut("INACTIVE");
            return true;
        }
    }

    static class InMemoryUtilisateurDAO implements UtilisateurDAO {
        private final Map<Long, Utilisateur> users = new LinkedHashMap<>();

        public Utilisateur saveUser(Utilisateur u) {
            users.put(u.getIdUtilisateur(), u);
            return u;
        }

        @Override
        public Optional<Utilisateur> findById(Long idUtilisateur) {
            return Optional.ofNullable(users.get(idUtilisateur));
        }

        @Override
        public Optional<Utilisateur> findByIdentifiant(String identifiant) {
            return users.values().stream()
                    .filter(u -> Objects.equals(u.getIdentifiant(), identifiant))
                    .findFirst();
        }

        @Override
        public List<Utilisateur> findAll() {
            return new ArrayList<>(users.values());
        }

        @Override
        public Utilisateur save(Utilisateur utilisateur) {
            return saveUser(utilisateur);
        }

        @Override
        public Utilisateur save(Utilisateur utilisateur, Connection connexion) {
            return saveUser(utilisateur);
        }

        @Override
        public void update(Utilisateur utilisateur) {
            if (utilisateur != null && utilisateur.getIdUtilisateur() != null) {
                users.put(utilisateur.getIdUtilisateur(), utilisateur);
            }
        }

        @Override
        public void update(Utilisateur utilisateur, Connection connexion) {
            update(utilisateur);
        }

        @Override
        public void deactivate(Long idUtilisateur) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setStatut("DESACTIVE");
            }
        }

        @Override
        public void deactivate(Long idUtilisateur, Connection connexion) {
            deactivate(idUtilisateur);
        }

        @Override
        public void activate(Long idUtilisateur) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setStatut("ACTIF");
            }
        }

        @Override
        public void activate(Long idUtilisateur, Connection connexion) {
            activate(idUtilisateur);
        }

        @Override
        public void updateStatut(Long idUtilisateur, String statut, Connection connexion) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setStatut(statut);
            }
        }

        @Override
        public void updatePasswordHash(Long idUtilisateur, String motDePasseHash) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setMotDePasseHash(motDePasseHash);
            }
        }

        @Override
        public void updatePasswordHash(Long idUtilisateur, String motDePasseHash, Connection connexion) {
            updatePasswordHash(idUtilisateur, motDePasseHash);
        }

        @Override
        public void updateCodeAccesHash(Long idUtilisateur, String codeAccesHash) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setCodeAccesHash(codeAccesHash);
            }
        }

        @Override
        public void updateCodeAccesHash(Long idUtilisateur, String codeAccesHash, Connection connexion) {
            updateCodeAccesHash(idUtilisateur, codeAccesHash);
        }

        @Override
        public Optional<Utilisateur> findResponsableActifByFermeId(Long idFerme) {
            return users.values().stream()
                    .filter(u -> u.getRole() == Role.RESPONSABLE
                            && "ACTIF".equals(u.getStatut())
                            && Objects.equals(u.getIdFerme(), idFerme))
                    .findFirst();
        }

        @Override
        public void assignFerme(Long idUtilisateur, Long idFerme) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setIdFerme(idFerme);
            }
        }

        @Override
        public void updateDerniereConnexion(Long idUtilisateur, OffsetDateTime derniereConnexion) {
            Utilisateur u = users.get(idUtilisateur);
            if (u != null) {
                u.setDerniereConnexion(derniereConnexion);
            }
        }

        @Override
        public void updateDerniereConnexion(Long idUtilisateur, OffsetDateTime derniereConnexion, Connection connexion) {
            updateDerniereConnexion(idUtilisateur, derniereConnexion);
        }
    }
}