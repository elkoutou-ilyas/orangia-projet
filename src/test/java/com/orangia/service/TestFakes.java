package com.orangia.service;

import com.orangia.dao.interfaces.JournalActionDAO;
import com.orangia.dao.interfaces.ParametreSystemeDAO;
import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.model.JournalAction;
import com.orangia.model.ParametreSysteme;
import com.orangia.model.Role;
import com.orangia.model.TentativeConnexion;
import com.orangia.model.Utilisateur;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Doubles de test (Fake DAOs et horloge contrôlée) pour tester la couche Service
 * sans connexion à une base de données réelle.
 */
final class TestFakes {

    private TestFakes() {
    }

    static TransactionManager noOpTransactionManager() {
        return new TransactionManager(() -> {
            throw new AssertionError("Ne doit pas ouvrir de vraie connexion JDBC");
        }) {
            @Override
            public <T> T executeInTransaction(SqlFunction<T> work) {
                try {
                    return work.apply(null);
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
        };
    }

    static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant initial) {
            this.instant = initial;
        }

        void advanceSeconds(long seconds) {
            this.instant = this.instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    static final class FakeUtilisateurDAO implements UtilisateurDAO {
        private final Map<Long, Utilisateur> byId = new LinkedHashMap<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override
        public Optional<Utilisateur> findById(Long id) {
            return Optional.ofNullable(byId.get(id)).map(TestFakes::copyUser);
        }

        @Override
        public Optional<Utilisateur> findByIdentifiant(String identifiant) {
            return byId.values().stream()
                    .filter(u -> identifiant != null && identifiant.equals(u.getIdentifiant()))
                    .findFirst()
                    .map(TestFakes::copyUser);
        }

        @Override
        public List<Utilisateur> findAll() {
            return byId.values().stream().map(TestFakes::copyUser).toList();
        }

        @Override
        public Utilisateur save(Utilisateur u) {
            if (u.getIdUtilisateur() == null) {
                u.setIdUtilisateur(seq.getAndIncrement());
            }
            if (u.getDateCreation() == null) {
                u.setDateCreation(OffsetDateTime.now(ZoneOffset.UTC));
            }
            byId.put(u.getIdUtilisateur(), copyUser(u));
            return u;
        }

        @Override
        public void update(Utilisateur u) {
            byId.put(u.getIdUtilisateur(), copyUser(u));
        }

        @Override
        public void deactivate(Long id) {
            updateStatut(id, "DESACTIVE", null);
        }

        @Override
        public void activate(Long id) {
            updateStatut(id, "ACTIF", null);
        }

        @Override
        public void updateStatut(Long id, String statut, Connection conn) {
            Utilisateur u = byId.get(id);
            if (u != null) {
                u.setStatut(statut);
            }
        }

        @Override
        public void updatePasswordHash(Long id, String hash) {
            Utilisateur u = byId.get(id);
            if (u != null) {
                u.setMotDePasseHash(hash);
            }
        }

        @Override
        public void updateCodeAccesHash(Long id, String hash) {
            Utilisateur u = byId.get(id);
            if (u != null) {
                u.setCodeAccesHash(hash);
            }
        }

        @Override
        public Optional<Utilisateur> findResponsableActifByFermeId(Long idFerme) {
            return byId.values().stream()
                    .filter(u -> u.getRole() == Role.RESPONSABLE
                            && "ACTIF".equals(u.getStatut())
                            && idFerme != null && idFerme.equals(u.getIdFerme()))
                    .findFirst()
                    .map(TestFakes::copyUser);
        }

        @Override
        public void assignFerme(Long idUtilisateur, Long idFerme) {
            Utilisateur u = byId.get(idUtilisateur);
            if (u != null) {
                u.setIdFerme(idFerme);
            }
        }

        @Override
        public void updateDerniereConnexion(Long idUtilisateur, OffsetDateTime dt) {
            Utilisateur u = byId.get(idUtilisateur);
            if (u != null) {
                u.setDerniereConnexion(dt);
            }
        }
    }

    static final class FakeTentativeConnexionDAO implements TentativeConnexionDAO {
        final List<TentativeConnexion> entries = new ArrayList<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override
        public TentativeConnexion save(TentativeConnexion t) {
            t.setIdTentative(seq.getAndIncrement());
            entries.add(t);
            return t;
        }

        @Override
        public List<TentativeConnexion> findRecentByIdentifiant(String identifiant, OffsetDateTime depuis) {
            return entries.stream()
                    .filter(t -> identifiant.equals(t.getIdentifiant())
                            && !t.getDateTentative().isBefore(depuis))
                    .sorted(Comparator.comparing(TentativeConnexion::getDateTentative).reversed()
                            .thenComparing(TentativeConnexion::getIdTentative, Comparator.reverseOrder()))
                    .toList();
        }

        @Override
        public void recordDeblocage(String identifiant, OffsetDateTime dateDeblocage) {
            save(new TentativeConnexion(null, identifiant, null, "DEBLOCAGE_ADMIN", true,
                    "DEBLOCAGE_ADMIN", dateDeblocage));
        }
    }

    static final class FakeParametreSystemeDAO implements ParametreSystemeDAO {
        private final Map<String, ParametreSysteme> byCle = new LinkedHashMap<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override
        public Optional<ParametreSysteme> findByName(String nom) {
            return Optional.ofNullable(byCle.get(nom));
        }

        @Override
        public List<ParametreSysteme> findAll() {
            return new ArrayList<>(byCle.values());
        }

        @Override
        public ParametreSysteme save(ParametreSysteme p) {
            if (p.getIdParametre() == null) {
                p.setIdParametre(seq.getAndIncrement());
            }
            byCle.put(p.getCle(), p);
            return p;
        }

        @Override
        public void update(ParametreSysteme p) {
            byCle.put(p.getCle(), p);
        }
    }

    static final class FakeJournalActionDAO implements JournalActionDAO {
        final List<JournalAction> entries = new ArrayList<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override
        public JournalAction save(JournalAction j) {
            j.setIdAction(seq.getAndIncrement());
            entries.add(j);
            return j;
        }

        @Override
        public List<JournalAction> findAll() {
            return new ArrayList<>(entries);
        }

        @Override
        public List<JournalAction> findByUtilisateur(Long idUtilisateur) {
            return entries.stream()
                    .filter(j -> j.getUtilisateur() != null
                            && idUtilisateur.equals(j.getUtilisateur().getIdUtilisateur()))
                    .toList();
        }

        @Override
        public List<JournalAction> findByDateRange(OffsetDateTime debut, OffsetDateTime fin) {
            return search(null, null, null, null, null, debut, fin, Integer.MAX_VALUE);
        }

        @Override
        public List<JournalAction> search(Long idUtilisateur, String module, String typeOperation,
                                          Long idOperation, Long idFerme, OffsetDateTime debut,
                                          OffsetDateTime fin, int limit) {
            return entries.stream()
                    .filter(j -> idUtilisateur == null || (j.getUtilisateur() != null
                            && idUtilisateur.equals(j.getUtilisateur().getIdUtilisateur())))
                    .filter(j -> module == null || module.equals(j.getModule()))
                    .filter(j -> typeOperation == null || typeOperation.equals(j.getTypeOperation()))
                    .filter(j -> idOperation == null || idOperation.equals(j.getIdOperation()))
                    .filter(j -> idFerme == null || idFerme.equals(j.getIdFerme()))
                    .filter(j -> debut == null || !j.getDateAction().isBefore(debut))
                    .filter(j -> fin == null || j.getDateAction().isBefore(fin))
                    .limit(limit <= 0 ? 200 : limit)
                    .toList();
        }
    }

    private static Utilisateur copyUser(Utilisateur src) {
        return new Utilisateur(
                src.getIdUtilisateur(),
                src.getRole(),
                src.getIdFerme(),
                src.getIdentifiant(),
                src.getMotDePasseHash(),
                src.getCodeAccesHash(),
                src.getNom(),
                src.getPrenom(),
                src.getTelephone(),
                src.getEmail(),
                src.getStatut(),
                src.getDateCreation(),
                src.getDerniereConnexion()
        );
    }
}
