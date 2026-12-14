package com.orangia.service;

import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.dao.interfaces.DemandeDepenseDAO;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.PaiementExpeditionDAO;
import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.dao.interfaces.StockDAO;
import com.orangia.dao.interfaces.ClientDAO;
import com.orangia.model.Client;
import com.orangia.model.DemandeDepense;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Depense;
import com.orangia.model.Expedition;
import com.orangia.model.Recolte;
import com.orangia.model.PaiementExpedition;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Préparation des données de rapports. La génération PDF est déléguée à
 * PdfGenerator (Membre 6).
 */
public class RapportService {
    private static final String ENREGISTREE = "ENREGISTREE";
    private static final String CONFIRMEE = "CONFIRMEE";

    private final RecolteDAO recolteDAO;
    private final ExpeditionDAO expeditionDAO;
    private final DepenseDAO depenseDAO;
    private final DemandeDepenseDAO demandeDAO;
    private final PaiementExpeditionDAO paiementDAO;
    private final StockDAO stockDAO;
    private final FermeDAO fermeDAO;
    private final ClientDAO clientDAO;
    private final BiFunction<LocalDate, LocalDate, Map<Long, BigDecimal>> coutsSalariaux;
    private final Supplier<List<Ferme>> chargerFermes;

    public RapportService(RecolteDAO recolteDAO, ExpeditionDAO expeditionDAO, DepenseDAO depenseDAO) {
        this(recolteDAO, expeditionDAO, depenseDAO, null, null, null, null, null, null);
    }

    public RapportService(RecolteDAO recolteDAO, ExpeditionDAO expeditionDAO, DepenseDAO depenseDAO,
                         DemandeDepenseDAO demandeDAO, PaiementExpeditionDAO paiementDAO,
                         StockDAO stockDAO, FermeDAO fermeDAO, ClientDAO clientDAO,
                         BiFunction<LocalDate, LocalDate, Map<Long, BigDecimal>> coutsSalariaux) {
        this(recolteDAO, expeditionDAO, depenseDAO, demandeDAO, paiementDAO, stockDAO,
                fermeDAO, clientDAO, coutsSalariaux, null);
    }

    public RapportService(RecolteDAO recolteDAO, ExpeditionDAO expeditionDAO, DepenseDAO depenseDAO,
                         DemandeDepenseDAO demandeDAO, PaiementExpeditionDAO paiementDAO,
                         StockDAO stockDAO, FermeDAO fermeDAO, ClientDAO clientDAO,
                         BiFunction<LocalDate, LocalDate, Map<Long, BigDecimal>> coutsSalariaux,
                         Supplier<List<Ferme>> chargerFermes) {
        this.recolteDAO = Objects.requireNonNull(recolteDAO, "recolteDAO obligatoire");
        this.expeditionDAO = Objects.requireNonNull(expeditionDAO, "expeditionDAO obligatoire");
        this.depenseDAO = Objects.requireNonNull(depenseDAO, "depenseDAO obligatoire");
        this.demandeDAO = demandeDAO;
        this.paiementDAO = paiementDAO;
        this.stockDAO = stockDAO;
        this.fermeDAO = fermeDAO;
        this.clientDAO = clientDAO;
        this.coutsSalariaux = coutsSalariaux;
        this.chargerFermes = chargerFermes;
    }

    public enum TypeRapport { GLOBAL, VENTES, PAIEMENTS, DEPENSES, DEMANDES, STOCK_RECOLTES }

    public record FiltresRapport(Long idFerme, Long idClient, String categorie, String statut) { }

    public record RapportDetail(LocalDate dateDebut, LocalDate dateFin, TypeRapport type,
                                List<String> colonnes, List<List<String>> lignes,
                                Map<String, String> synthese) {
        public RapportDetail {
            colonnes = List.copyOf(colonnes);
            lignes = lignes.stream().map(List::copyOf).toList();
            synthese = Map.copyOf(synthese);
        }
    }

    private static final List<String> COLONNES_DETAIL = List.of(
            "Type", "Date", "Ferme", "Client", "Référence", "Catégorie", "Statut",
            "Quantité (kg)", "Montant (DH)", "Payé net (DH)", "Reste (DH)", "Détails");

    /**
     * Rapport multi-opérations, filtrable par ferme, client, catégorie et statut.
     * Les droits sont revérifiés dans le Service pour chaque génération.
     */
    public RapportDetail genererRapportDetail(LocalDate debut, LocalDate fin, TypeRapport type,
                                               FiltresRapport filtres, Utilisateur acteur) {
        exigerRole(acteur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        if (debut == null || fin == null || fin.isBefore(debut) || type == null)
            throw new BusinessException("Période ou type de rapport invalide.");
        FiltresRapport f = filtres == null ? new FiltresRapport(null, null, null, null) : filtres;
        Map<Long, String> nomsFermes = chargerNomsFermes();
        Map<Long, String> nomsClients = chargerNomsClients();
        List<List<String>> lignes = new ArrayList<>();
        Map<String, String> synthese = new LinkedHashMap<>();

        List<Recolte> recoltes = recolteDAO.findByPeriod(debut, fin).stream()
                .filter(r -> ENREGISTREE.equals(r.getStatut()))
                .filter(r -> f.idFerme() == null || r.getParcelle() != null
                        && f.idFerme().equals(r.getParcelle().getIdFerme()))
                .toList();
        List<Expedition> toutesExpeditions = expeditionDAO.findAll();
        Map<Long, Expedition> expeditionsParId = new HashMap<>();
        toutesExpeditions.forEach(e -> expeditionsParId.put(e.getIdExpedition(), e));
        List<Expedition> expeditions = toutesExpeditions.stream()
                .filter(e -> e.getDateExpedition() != null && between(e.getDateExpedition(), debut, fin))
                .filter(e -> f.idFerme() == null || f.idFerme().equals(e.getIdFerme()))
                .filter(e -> f.idClient() == null || f.idClient().equals(e.getIdClient()))
                .filter(e -> correspond(f.statut(), e.getStatut()))
                .toList();
        List<Depense> depenses = depenseDAO.findByPeriod(debut, fin).stream()
                .filter(d -> f.idFerme() == null || f.idFerme().equals(d.getIdFerme()))
                .filter(d -> correspond(f.categorie(), d.getCategorie()))
                .filter(d -> correspond(f.statut(), d.getStatut()))
                .toList();
        List<DemandeDepense> demandes = demandeDAO == null ? List.of() : demandeDAO.findAll().stream()
                .filter(d -> d.getDateDemande() != null && between(d.getDateDemande(), debut, fin))
                .filter(d -> f.idFerme() == null || f.idFerme().equals(d.getIdFerme()))
                .filter(d -> correspond(f.categorie(), d.getCategorie()))
                .filter(d -> correspond(f.statut(), d.getStatut()))
                .toList();
        List<PaiementExpedition> operations = paiementDAO == null ? List.of() : paiementDAO.findAll().stream()
                .filter(p -> p.getDatePaiement() != null && between(p.getDatePaiement(), debut, fin))
                .filter(p -> expeditionsParId.containsKey(p.getIdExpedition()))
                .filter(p -> f.idFerme() == null || f.idFerme().equals(
                        expeditionsParId.get(p.getIdExpedition()).getIdFerme()))
                .filter(p -> f.idClient() == null || f.idClient().equals(
                        expeditionsParId.get(p.getIdExpedition()).getIdClient()))
                .filter(p -> correspond(f.statut(), p.getTypeOperation()))
                .toList();

        BigDecimal totalRecoltes = BigDecimal.ZERO;
        BigDecimal totalVentes = BigDecimal.ZERO;
        BigDecimal totalDepenses = BigDecimal.ZERO;
        BigDecimal totalDemande = BigDecimal.ZERO;
        BigDecimal totalEncaisse = BigDecimal.ZERO;
        BigDecimal totalRestant = BigDecimal.ZERO;
        Map<Long, BigDecimal> payeNetParExpedition = new HashMap<>();
        if (paiementDAO != null) {
            for (PaiementExpedition p : paiementDAO.findAll()) {
                if (p.getIdExpedition() == null || p.getMontantPaye() == null) continue;
                BigDecimal montant = p.getMontantPaye();
                if ("REMBOURSEMENT".equals(p.getTypeOperation())
                        || "ANNULATION_FINANCIERE".equals(p.getTypeOperation())) montant = montant.negate();
                payeNetParExpedition.merge(p.getIdExpedition(), montant, BigDecimal::add);
            }
        }
        for (Recolte r : recoltes) {
            totalRecoltes = totalRecoltes.add(valeur(r.getQuantiteKg()));
            if (inclure(type, TypeRapport.STOCK_RECOLTES)) lignes.add(ligne("Récolte", r.getDateRecolte(),
                    r.getParcelle() == null ? null : r.getParcelle().getIdFerme(), null, r.getReference(), null,
                    r.getStatut(), r.getQuantiteKg(), null, null, null, r.getObservation(), nomsFermes, nomsClients));
        }
        for (Expedition e : expeditions) {
            BigDecimal encaisse = payeNetParExpedition.getOrDefault(e.getIdExpedition(), BigDecimal.ZERO);
            BigDecimal total = e.getMontantTotal();
            BigDecimal restant = total == null ? null : total.subtract(encaisse).max(BigDecimal.ZERO);
            if (CONFIRMEE.equals(e.getStatut())) {
                totalVentes = totalVentes.add(valeur(total));
                totalRestant = totalRestant.add(valeur(restant));
            }
            if (inclure(type, TypeRapport.VENTES) || inclure(type, TypeRapport.PAIEMENTS))
                lignes.add(ligne("Expédition", e.getDateExpedition(), e.getIdFerme(), e.getIdClient(),
                        e.getReference(), null, e.getStatut(), e.getQuantiteKg(), total, encaisse,
                        restant, "Quantité facturée : " + valeurTexte(e.getQuantiteFacturee())
                                + " ; prix unitaire : " + valeurTexte(e.getPrixUnitaire()), nomsFermes, nomsClients));
        }
        for (PaiementExpedition p : operations) {
            Expedition parent = expeditionsParId.get(p.getIdExpedition());
            if (parent == null || !CONFIRMEE.equals(parent.getStatut())) continue;
            BigDecimal montantOperation = valeur(p.getMontantPaye());
            totalEncaisse = totalEncaisse.add("PAIEMENT".equals(p.getTypeOperation())
                    ? montantOperation : montantOperation.negate());
            if (inclure(type, TypeRapport.PAIEMENTS)) lignes.add(ligne("Opération financière", p.getDatePaiement(),
                    parent.getIdFerme(), parent.getIdClient(), p.getReference(), p.getModePaiement(),
                    p.getTypeOperation(), null, null, p.getMontantPaye(), null,
                    "Expédition " + parent.getReference() + (p.getObservation() == null ? "" : " ; " + p.getObservation()),
                    nomsFermes, nomsClients));
        }
        for (Depense d : depenses) {
            if ("ENREGISTREE".equals(d.getStatut())) totalDepenses = totalDepenses.add(valeur(d.getMontant()));
            if (inclure(type, TypeRapport.DEPENSES)) lignes.add(ligne("Dépense réelle", d.getDateDepense(),
                    d.getIdFerme(), null, d.getReference(), d.getCategorie(), d.getStatut(), null,
                    d.getMontant(), null, null, d.getDescription(), nomsFermes, nomsClients));
        }
        for (DemandeDepense d : demandes) {
            totalDemande = totalDemande.add(valeur(d.getMontantEstime()));
            if (inclure(type, TypeRapport.DEMANDES)) lignes.add(ligne("Demande de dépense", d.getDateDemande(),
                    d.getIdFerme(), null, d.getReference(), d.getCategorie(), d.getStatut(), null,
                    d.getMontantEstime(), null, null, d.getSujet(), nomsFermes, nomsClients));
        }
        if (type == TypeRapport.STOCK_RECOLTES || type == TypeRapport.GLOBAL) {
            Map<Long, BigDecimal> stocks = stockDAO == null ? Map.of() : stockDAO.findAllStock();
            for (Map.Entry<Long, BigDecimal> entree : stocks.entrySet()) {
                Long idFerme = entree.getKey();
                if (f.idFerme() == null || f.idFerme().equals(idFerme)) lignes.add(ligne("Stock actuel", fin,
                        idFerme, null, "", "", "DISPONIBLE", entree.getValue(), null, null, null,
                        "Stock calculé par le système ; valeur au jour du rapport.", nomsFermes, nomsClients));
            }
        }
        if (f.categorie() != null && !f.categorie().isBlank()) {
            lignes = lignes.stream().filter(l -> f.categorie().equalsIgnoreCase(l.get(5))).toList();
        }
        lignes = lignes.stream().sorted((a, b) -> b.get(1).compareTo(a.get(1))).toList();
        synthese.put("Récoltes (kg)", totalRecoltes.toPlainString());
        synthese.put("Ventes confirmées (DH)", totalVentes.toPlainString());
        synthese.put("Paiements reçus pendant la période (DH)", totalEncaisse.toPlainString());
        synthese.put("Reste à encaisser sur les expéditions de la période (DH)", totalRestant.toPlainString());
        synthese.put("Dépenses réelles (DH)", totalDepenses.toPlainString());
        synthese.put("Demandes estimées (DH)", totalDemande.toPlainString());
        synthese.put("Demandes en attente", String.valueOf(demandes.stream()
                .filter(d -> "EN_ATTENTE".equals(d.getStatut())).count()));
        if (coutsSalariaux != null) {
            Map<Long, BigDecimal> couts = coutsSalariaux.apply(debut, fin);
            BigDecimal masse = couts.values().stream().map(RapportService::valeur).reduce(BigDecimal.ZERO, BigDecimal::add);
            synthese.put("Coûts salariaux agrégés RH (DH)", masse.toPlainString());
        }
        return new RapportDetail(debut, fin, type, COLONNES_DETAIL, lignes, synthese);
    }

    private boolean inclure(TypeRapport selection, TypeRapport operation) {
        return selection == TypeRapport.GLOBAL || selection == operation;
    }

    private static boolean between(LocalDate date, LocalDate debut, LocalDate fin) {
        return !date.isBefore(debut) && !date.isAfter(fin);
    }

    private static boolean correspond(String filtre, String valeur) {
        return filtre == null || filtre.isBlank() || "TOUS".equalsIgnoreCase(filtre)
                || valeur != null && valeur.toLowerCase(Locale.ROOT).contains(filtre.toLowerCase(Locale.ROOT));
    }

    private static BigDecimal valeur(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private static String valeurTexte(BigDecimal value) { return value == null ? "—" : value.toPlainString(); }

    private Map<Long, String> chargerNomsFermes() {
        if (fermeDAO == null && chargerFermes == null) return Map.of();
        Map<Long, String> result = new HashMap<>();
        List<Ferme> fermes = chargerFermes == null ? fermeDAO.findAll() : chargerFermes.get();
        for (Ferme ferme : fermes) result.put(ferme.getIdFerme(), ferme.getNomFerme());
        return result;
    }

    private Map<Long, String> chargerNomsClients() {
        if (clientDAO == null) return Map.of();
        Map<Long, String> result = new HashMap<>();
        for (Client client : clientDAO.findAll()) result.put(client.getIdClient(), client.getNomClient());
        return result;
    }

    private List<String> ligne(String type, LocalDate date, Long idFerme, Long idClient,
            String reference, String categorie, String statut, BigDecimal quantite, BigDecimal montant,
            BigDecimal paye, BigDecimal reste, String details, Map<Long, String> fermes,
            Map<Long, String> clients) {
        return List.of(type, date == null ? "" : date.toString(), fermes.getOrDefault(idFerme, idFerme == null ? "" : "Ferme #" + idFerme),
                clients.getOrDefault(idClient, idClient == null ? "" : "Client #" + idClient),
                nullToEmpty(reference), nullToEmpty(categorie), nullToEmpty(statut), valeurTexte(quantite),
                valeurTexte(montant), valeurTexte(paye), valeurTexte(reste), nullToEmpty(details));
    }

    private static String nullToEmpty(String value) { return value == null ? "" : value; }

    /**
     * Rapport d'activité financier/opérationnel sur une période, réservé au
     * Comptable/Admin.
     */
    public RapportActivite genererRapportActivite(LocalDate debut, LocalDate fin, Utilisateur acteur) {
        exigerRole(acteur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        if (debut == null || fin == null || fin.isBefore(debut))
            throw new BusinessException("Période du rapport invalide.");

        List<Recolte> recoltes = recolteDAO.findByPeriod(debut, fin).stream()
                .filter(r -> ENREGISTREE.equals(r.getStatut())).toList();
        List<Expedition> expeditions = expeditionDAO.findAll().stream()
                .filter(e -> CONFIRMEE.equals(e.getStatut()))
                .filter(e -> e.getDateExpedition() != null
                        && !e.getDateExpedition().isBefore(debut) && !e.getDateExpedition().isAfter(fin))
                .toList();
        List<Depense> depenses = depenseDAO.findByPeriod(debut, fin).stream()
                .filter(d -> ENREGISTREE.equals(d.getStatut())).toList();

        BigDecimal totalRecolteKg = recoltes.stream().map(Recolte::getQuantiteKg)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalExpedieKg = expeditions.stream().map(Expedition::getQuantiteKg)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal chiffreAffaires = expeditions.stream().map(Expedition::getMontantTotal)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalDepenses = depenses.stream().map(Depense::getMontant)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

        return new RapportActivite(debut, fin, recoltes.size(), totalRecolteKg,
                expeditions.size(), totalExpedieKg, chiffreAffaires,
                depenses.size(), totalDepenses, chiffreAffaires.subtract(totalDepenses));
    }

    private void exigerRole(Utilisateur u, Role... roles) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() == null)
            throw new AuthorizationException("Utilisateur non authentifié.");
        for (Role role : roles)
            if (u.getRole() == role)
                return;
        throw new AuthorizationException("Vous n'êtes pas autorisé à générer ce rapport.");
    }

    /** Objet de résultat simple, prêt à être affiché ou transmis à PdfGenerator. */
    public static final class RapportActivite {
        private final LocalDate dateDebut;
        private final LocalDate dateFin;
        private final int nombreRecoltes;
        private final BigDecimal totalRecolteKg;
        private final int nombreExpeditionsConfirmees;
        private final BigDecimal totalExpedieKg;
        private final BigDecimal chiffreAffaires;
        private final int nombreDepenses;
        private final BigDecimal totalDepenses;
        private final BigDecimal resultatBrut;

        public RapportActivite(LocalDate dateDebut, LocalDate dateFin, int nombreRecoltes,
                BigDecimal totalRecolteKg, int nombreExpeditionsConfirmees,
                BigDecimal totalExpedieKg, BigDecimal chiffreAffaires,
                int nombreDepenses, BigDecimal totalDepenses, BigDecimal resultatBrut) {
            this.dateDebut = dateDebut;
            this.dateFin = dateFin;
            this.nombreRecoltes = nombreRecoltes;
            this.totalRecolteKg = totalRecolteKg;
            this.nombreExpeditionsConfirmees = nombreExpeditionsConfirmees;
            this.totalExpedieKg = totalExpedieKg;
            this.chiffreAffaires = chiffreAffaires;
            this.nombreDepenses = nombreDepenses;
            this.totalDepenses = totalDepenses;
            this.resultatBrut = resultatBrut;
        }

        public LocalDate getDateDebut() {
            return dateDebut;
        }

        public LocalDate getDateFin() {
            return dateFin;
        }

        public int getNombreRecoltes() {
            return nombreRecoltes;
        }

        public BigDecimal getTotalRecolteKg() {
            return totalRecolteKg;
        }

        public int getNombreExpeditionsConfirmees() {
            return nombreExpeditionsConfirmees;
        }

        public BigDecimal getTotalExpedieKg() {
            return totalExpedieKg;
        }

        public BigDecimal getChiffreAffaires() {
            return chiffreAffaires;
        }

        public int getNombreDepenses() {
            return nombreDepenses;
        }

        public BigDecimal getTotalDepenses() {
            return totalDepenses;
        }

        public BigDecimal getResultatBrut() {
            return resultatBrut;
        }
    }
}
