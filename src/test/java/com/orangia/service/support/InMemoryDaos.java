package com.orangia.service.support;

import com.orangia.dao.interfaces.ClientDAO;
import com.orangia.dao.interfaces.DemandeDepenseDAO;
import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.dao.interfaces.DocumentDAO;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.PaiementExpeditionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Client;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Depense;
import com.orangia.model.Document;
import com.orangia.model.Expedition;
import com.orangia.model.FichePresence;
import com.orangia.model.PaiementExpedition;
import com.orangia.model.Utilisateur;

import java.sql.SQLException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * DAO en mémoire (thread-safe) pour tester les Services sans base de données.
 * Les tests unitaires de Service n'ont ainsi besoin d'aucun PostgreSQL.
 */
public final class InMemoryDaos {

    private InMemoryDaos() {
    }

    /** Stockage générique : id auto-incrémenté, accès synchronisé. */
    public static class Store<T> {
        private final Map<Long, T> data = new LinkedHashMap<>();
        private final AtomicLong seq = new AtomicLong(0);
        private final Function<T, Long> getId;
        private final BiConsumer<T, Long> setId;

        public Store(Function<T, Long> getId, BiConsumer<T, Long> setId) {
            this.getId = getId;
            this.setId = setId;
        }

        public synchronized T add(T item) {
            if (getId.apply(item) == null) {
                setId.accept(item, seq.incrementAndGet());
            } else {
                seq.accumulateAndGet(getId.apply(item), Math::max);
            }
            data.put(getId.apply(item), item);
            return item;
        }

        public synchronized void replace(T item) {
            data.put(getId.apply(item), item);
        }

        public synchronized Optional<T> get(Long id) {
            return Optional.ofNullable(data.get(id));
        }

        public synchronized List<T> all() {
            return new ArrayList<>(data.values());
        }

        public synchronized List<T> filter(Predicate<T> p) {
            List<T> out = new ArrayList<>();
            for (T t : data.values()) {
                if (p.test(t)) {
                    out.add(t);
                }
            }
            return out;
        }

        public synchronized int size() {
            return data.size();
        }
    }

    // ------------------------------------------------------------------
    public static class FakeUtilisateurDAO implements UtilisateurDAO {
        public final Store<Utilisateur> store =
                new Store<>(Utilisateur::getIdUtilisateur, Utilisateur::setIdUtilisateur);

        public Utilisateur add(Utilisateur u) {
            return store.add(u);
        }

        @Override public Optional<Utilisateur> findById(Long id) throws SQLException { return store.get(id); }
        @Override public Optional<Utilisateur> findByIdentifiant(String identifiant) throws SQLException {
            return store.filter(u -> Objects.equals(u.getIdentifiant(), identifiant)).stream().findFirst();
        }
        @Override public List<Utilisateur> findAll() throws SQLException { return store.all(); }
        @Override public Utilisateur save(Utilisateur u) throws SQLException { return store.add(u); }
        @Override public void update(Utilisateur u) throws SQLException { store.replace(u); }
        @Override public void deactivate(Long id) throws SQLException {
            store.get(id).ifPresent(u -> u.setStatut("INACTIF"));
        }
        @Override public void activate(Long id) throws SQLException {
            store.get(id).ifPresent(u -> u.setStatut("ACTIF"));
        }
        @Override public void updatePasswordHash(Long id, String h) throws SQLException { }
        @Override public void updateCodeAccesHash(Long id, String h) throws SQLException { }
        @Override public Optional<Utilisateur> findResponsableActifByFermeId(Long idFerme) throws SQLException {
            return store.filter(u -> Objects.equals(u.getIdFerme(), idFerme)).stream().findFirst();
        }
        @Override public void assignFerme(Long id, Long idFerme) throws SQLException {
            store.get(id).ifPresent(u -> u.setIdFerme(idFerme));
        }
        @Override public void updateDerniereConnexion(Long id, OffsetDateTime d) throws SQLException { }
    }

    // ------------------------------------------------------------------
    public static class FakeClientDAO implements ClientDAO {
        public final Store<Client> store = new Store<>(Client::getIdClient, Client::setIdClient);

        @Override public Optional<Client> findById(Long id) { return store.get(id); }
        @Override public List<Client> findAll() { return store.all(); }
        @Override public List<Client> findByNom(String nom) {
            return store.filter(c -> c.getNomClient().toLowerCase().contains(nom.toLowerCase()));
        }
        @Override public List<Client> findByStatut(String statut) {
            return store.filter(c -> Objects.equals(c.getStatut(), statut));
        }
        @Override public Client save(Client c) { return store.add(c); }
        @Override public void update(Client c) { store.replace(c); }
        @Override public void deactivate(Long id) { store.get(id).ifPresent(c -> c.setStatut("INACTIF")); }
    }

    // ------------------------------------------------------------------
    public static class FakeExpeditionDAO implements ExpeditionDAO {
        public final Store<Expedition> store =
                new Store<>(Expedition::getIdExpedition, Expedition::setIdExpedition);

        @Override public Optional<Expedition> findById(Long id) { return store.get(id); }
        @Override public List<Expedition> findAll() { return store.all(); }
        @Override public List<Expedition> findByFermeId(Long idFerme) {
            return store.filter(e -> Objects.equals(e.getIdFerme(), idFerme));
        }
        @Override public List<Expedition> findByClientId(Long idClient) {
            return store.filter(e -> Objects.equals(e.getIdClient(), idClient));
        }
        @Override public List<Expedition> findByStatus(String statut) {
            return store.filter(e -> Objects.equals(e.getStatut(), statut));
        }
        @Override public List<Expedition> findPendingConfirmation() { return findByStatus("EN_ATTENTE"); }
        @Override public Expedition save(Expedition e) { return store.add(e); }
        @Override public void update(Expedition e) { store.replace(e); }
        @Override public void cancel(Long id) { store.get(id).ifPresent(e -> e.setStatut("ANNULEE")); }
        @Override public List<Expedition> findVersionsByExpeditionId(Long id) { return new ArrayList<>(); }
    }

    // ------------------------------------------------------------------
    public static class FakeDemandeDepenseDAO implements DemandeDepenseDAO {
        public final Store<DemandeDepense> store =
                new Store<>(DemandeDepense::getIdDemande, DemandeDepense::setIdDemande);

        @Override public Optional<DemandeDepense> findById(Long id) { return store.get(id); }
        @Override public List<DemandeDepense> findAll() { return store.all(); }
        @Override public List<DemandeDepense> findByFermeId(Long idFerme) {
            return store.filter(d -> Objects.equals(d.getIdFerme(), idFerme));
        }
        @Override public List<DemandeDepense> findByStatut(String statut) {
            return store.filter(d -> Objects.equals(d.getStatut(), statut));
        }
        @Override public List<DemandeDepense> findPending() { return findByStatut("EN_ATTENTE"); }
        @Override public DemandeDepense save(DemandeDepense d) { return store.add(d); }
        @Override public void update(DemandeDepense d) { store.replace(d); }
    }

    // ------------------------------------------------------------------
    public static class FakeDepenseDAO implements DepenseDAO {
        public final Store<Depense> store = new Store<>(Depense::getIdDepense, Depense::setIdDepense);

        @Override public Optional<Depense> findById(Long id) { return store.get(id); }
        @Override public List<Depense> findAll() { return store.all(); }
        @Override public List<Depense> findByFermeId(Long idFerme) {
            return store.filter(d -> Objects.equals(d.getIdFerme(), idFerme));
        }
        @Override public List<Depense> findByPeriod(LocalDate debut, LocalDate fin) {
            return store.filter(d -> !d.getDateDepense().isBefore(debut) && !d.getDateDepense().isAfter(fin));
        }
        @Override public List<Depense> findByDemandeId(Long idDemande) {
            return store.filter(d -> Objects.equals(d.getIdDemande(), idDemande));
        }
        @Override public Depense save(Depense d) { return store.add(d); }
        @Override public void update(Depense d) { store.replace(d); }
    }

    // ------------------------------------------------------------------
    public static class FakePaiementExpeditionDAO implements PaiementExpeditionDAO {
        public final Store<PaiementExpedition> store =
                new Store<>(PaiementExpedition::getIdPaiement, PaiementExpedition::setIdPaiement);
        public FakeExpeditionDAO expeditionDAO;

        @Override public Optional<PaiementExpedition> findById(Long id) { return store.get(id); }
        @Override public List<PaiementExpedition> findAll() { return store.all(); }
        @Override public List<PaiementExpedition> findByExpeditionId(Long idExpedition) {
            return store.filter(p -> Objects.equals(p.getIdExpedition(), idExpedition));
        }
        @Override public PaiementExpedition save(PaiementExpedition p) { return store.add(p); }
        @Override public synchronized PaiementExpedition saveAtomically(PaiementExpedition p, java.util.function.Consumer<PaiementExpeditionDAO.FinancialState> validator) {
            Expedition shipment = expeditionDAO == null ? null : expeditionDAO.findById(p.getIdExpedition()).orElse(null);
            BigDecimal net = findByExpeditionId(p.getIdExpedition()).stream().map(op -> {
                BigDecimal value=op.getMontantPaye();
                return "REMBOURSEMENT".equals(op.getTypeOperation()) || "ANNULATION_FINANCIERE".equals(op.getTypeOperation()) ? value.negate() : value;
            }).reduce(BigDecimal.ZERO,BigDecimal::add);
            validator.accept(shipment == null ? null : new PaiementExpeditionDAO.FinancialState(shipment.getMontantTotal(),net,shipment.getStatut()));
            return save(p);
        }
    }

    // ------------------------------------------------------------------
    public static class FakeDocumentDAO implements DocumentDAO {
        public final Store<Document> store = new Store<>(Document::getIdDocument, Document::setIdDocument);
        /** Simule une panne de la base pour tester le nettoyage du fichier déjà copié. */
        public boolean failOnSave = false;

        @Override public Optional<Document> findById(Long id) { return store.get(id); }
        @Override public List<Document> findAll() { return store.all(); }
        @Override public List<Document> findByType(String type) {
            return store.filter(d -> Objects.equals(d.getTypeDocument(), type));
        }
        @Override public List<Document> findByEntite(String typeOperation, Long idOperation) {
            return store.filter(d -> Objects.equals(d.getTypeOperation(), typeOperation)
                    && Objects.equals(d.getIdOperation(), idOperation));
        }
        @Override public Document save(Document d) {
            if (failOnSave) {
                throw new DatabaseException("Panne simulée", new SQLException("boom"));
            }
            return store.add(d);
        }
        @Override public void update(Document d) { store.replace(d); }
    }

    // ------------------------------------------------------------------
    public static class FakeFichePresenceDAO implements FichePresenceDAO {
        @Override public FichePresence save(FichePresence f) { return f; }
        @Override public void update(FichePresence f) { }
        @Override public void update(FichePresence f, java.sql.Connection connection) { }
        @Override public Optional<FichePresence> findById(Long id) { return Optional.empty(); }
        @Override public Optional<FichePresence> findByIdForUpdate(Long id, java.sql.Connection connection) { return Optional.empty(); }
        @Override public Optional<FichePresence> findByFermeAndDate(Long idFerme, LocalDate d) {
            return Optional.empty();
        }
        @Override public Optional<FichePresence> findFicheActiveByFermeAndDate(Long idFerme, LocalDate d) {
            return Optional.empty();
        }
        @Override public List<FichePresence> findByFermeId(Long idFerme) { return new ArrayList<>(); }
        @Override public List<FichePresence> findAll() { return new ArrayList<>(); }
        @Override public void updateStatut(Long id, String statut) { }
    }
}
