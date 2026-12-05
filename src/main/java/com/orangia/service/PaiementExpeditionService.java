package com.orangia.service;

import com.orangia.dao.impl.ExpeditionDAOImpl;
import com.orangia.dao.impl.PaiementExpeditionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.PaiementExpeditionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Expedition;
import com.orangia.model.PaiementExpedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Règles métier des opérations financières liées aux expéditions.
 *
 * <p>Seul le Comptable enregistre paiements, remboursements et annulations
 * financières. L'Administrateur dispose d'une supervision en lecture seule.
 * Responsable et RH n'accèdent à aucune donnée financière.</p>
 *
 * <p>Les opérations historiques ne sont jamais modifiées ni supprimées : une
 * correction est toujours enregistrée comme une opération distincte avec son
 * propre {@code typeOperation}. Le solde net est calculé comme
 * PAIEMENT − REMBOURSEMENT − ANNULATION_FINANCIERE.</p>
 *
 * <p>Verrouillage : les DAO actuels ouvrent chacun leur propre connexion et ne
 * permettent pas de transaction JDBC partagée au niveau Service. Un verrou par
 * expédition est donc appliqué ici pour sérialiser le contrôle de solde dans
 * l'instance JVM courante. Une transaction PostgreSQL réelle nécessite une
 * évolution de {@code BaseDAO}/DAO (connexion partagée et {@code FOR UPDATE}),
 * qui n'est pas réalisée dans ce livrable limité aux Services.</p>
 */
public class PaiementExpeditionService {

    private static final String STATUT_ACTIF = "ACTIF";
    private static final String STATUT_CONFIRMEE = "CONFIRMEE";
    private static final String TYPE_PAIEMENT = "PAIEMENT";
    private static final String TYPE_REMBOURSEMENT = "REMBOURSEMENT";
    private static final String TYPE_ANNULATION = "ANNULATION_FINANCIERE";
    private static final DateTimeFormatter DATE_COMPACTE =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT);

    private static final ConcurrentHashMap<Long, Object> VERROUS =
            new ConcurrentHashMap<>();

    private final PaiementExpeditionDAO paiementDAO;
    private final ExpeditionDAO expeditionDAO;
    private final UtilisateurDAO utilisateurDAO;

    public PaiementExpeditionService() {
        this(new PaiementExpeditionDAOImpl(), new ExpeditionDAOImpl(),
                new UtilisateurDAOImpl());
    }

    public PaiementExpeditionService(PaiementExpeditionDAO paiementDAO,
                                     ExpeditionDAO expeditionDAO,
                                     UtilisateurDAO utilisateurDAO) {
        this.paiementDAO = Objects.requireNonNull(paiementDAO, "paiementDAO");
        this.expeditionDAO = Objects.requireNonNull(expeditionDAO, "expeditionDAO");
        this.utilisateurDAO = Objects.requireNonNull(utilisateurDAO, "utilisateurDAO");
    }

    /**
     * Enregistre un paiement partiel ou total sur une expédition confirmée.
     * Le solde net ne peut jamais dépasser le montant dû.
     */
    public PaiementExpedition enregistrerPaiement(
            Long idUtilisateur, Long idExpedition, BigDecimal montant,
            LocalDate datePaiement, String modePaiement, String reference) {
        return enregistrerPaiement(idUtilisateur, idExpedition, montant,
                datePaiement, modePaiement, reference, null);
    }

    /**
     * Variante avec observation libre conservée dans
     * {@code PAIEMENT_EXPEDITION.observation}.
     */
    public PaiementExpedition enregistrerPaiement(
            Long idUtilisateur, Long idExpedition, BigDecimal montant,
            LocalDate datePaiement, String modePaiement, String reference,
            String observation) {
        Utilisateur acteur = requireComptable(idUtilisateur);
        requireId(idExpedition, "Identifiant expédition");
        validateMontant(montant);
        String mode = requireText(modePaiement, "Mode de paiement");
        LocalDate date = validateDate(datePaiement);

        synchronized (verrou(idExpedition)) {
            Expedition expedition = findExpeditionOrThrow(idExpedition);
            if (!STATUT_CONFIRMEE.equals(expedition.getStatut())) {
                throw new BusinessException(
                        "Le paiement n'est autorisé que sur une expédition confirmée.");
            }
            BigDecimal du = expedition.getMontantTotal();
            if (du == null || du.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("Montant dû de l'expédition invalide.");
            }
            BigDecimal soldeApres = calculerSoldeNet(idExpedition).add(montant);
            if (soldeApres.compareTo(du) > 0) {
                throw new BusinessException(
                        "Le total net des paiements ne peut pas dépasser le montant dû.");
            }
            return paiementDAO.save(nouvelleOperation(
                    idExpedition, TYPE_PAIEMENT, montant, date, mode,
                    reference, acteur.getIdUtilisateur(), "PAI", observation));
        }
    }

    /**
     * Enregistre un remboursement comme opération distincte. Le montant remboursé
     * ne peut pas dépasser le solde net positif existant.
     */
    public PaiementExpedition rembourser(
            Long idUtilisateur, Long idExpedition, BigDecimal montant,
            LocalDate datePaiement, String modePaiement, String reference) {
        return rembourser(idUtilisateur, idExpedition, montant,
                datePaiement, modePaiement, reference, null);
    }

    public PaiementExpedition rembourser(
            Long idUtilisateur, Long idExpedition, BigDecimal montant,
            LocalDate datePaiement, String modePaiement, String reference,
            String observation) {
        Utilisateur acteur = requireComptable(idUtilisateur);
        requireId(idExpedition, "Identifiant expédition");
        validateMontant(montant);
        String mode = requireText(modePaiement, "Mode de paiement");
        LocalDate date = validateDate(datePaiement);

        synchronized (verrou(idExpedition)) {
            findExpeditionOrThrow(idExpedition);
            if (calculerSoldeNet(idExpedition).compareTo(montant) < 0) {
                throw new BusinessException(
                        "Le remboursement dépasse le solde net disponible.");
            }
            return paiementDAO.save(nouvelleOperation(
                    idExpedition, TYPE_REMBOURSEMENT, montant, date, mode,
                    reference, acteur.getIdUtilisateur(), "RMB", observation));
        }
    }

    /**
     * Traite financièrement l'annulation d'une expédition déjà payée en ajoutant
     * une opération ANNULATION_FINANCIERE, sans toucher aux paiements historiques.
     */
    public PaiementExpedition traiterAnnulationFinanciere(
            Long idUtilisateur, Long idExpedition, BigDecimal montant,
            LocalDate datePaiement, String modePaiement, String reference) {
        return traiterAnnulationFinanciere(idUtilisateur, idExpedition, montant,
                datePaiement, modePaiement, reference, null);
    }

    public PaiementExpedition traiterAnnulationFinanciere(
            Long idUtilisateur, Long idExpedition, BigDecimal montant,
            LocalDate datePaiement, String modePaiement, String reference,
            String observation) {
        Utilisateur acteur = requireComptable(idUtilisateur);
        requireId(idExpedition, "Identifiant expédition");
        validateMontant(montant);
        String mode = requireText(modePaiement, "Mode de paiement");
        LocalDate date = validateDate(datePaiement);

        synchronized (verrou(idExpedition)) {
            findExpeditionOrThrow(idExpedition);
            if (calculerSoldeNet(idExpedition).compareTo(montant) < 0) {
                throw new BusinessException(
                        "L'annulation financière dépasse le solde net disponible.");
            }
            return paiementDAO.save(nouvelleOperation(
                    idExpedition, TYPE_ANNULATION, montant, date, mode,
                    reference, acteur.getIdUtilisateur(), "ANF", observation));
        }
    }

    /**
     * Consulte une opération financière.
     */
    public Optional<PaiementExpedition> getOperationById(
            Long idUtilisateur, Long idPaiement) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idPaiement, "Identifiant opération");
        return paiementDAO.findById(idPaiement);
    }

    /**
     * Consulte l'historique financier d'une expédition.
     */
    public List<PaiementExpedition> getOperationsByExpedition(
            Long idUtilisateur, Long idExpedition) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idExpedition, "Identifiant expédition");
        findExpeditionOrThrow(idExpedition);
        return paiementDAO.findByExpeditionId(idExpedition);
    }

    /**
     * Consulte toutes les opérations financières.
     */
    public List<PaiementExpedition> getAllOperations(Long idUtilisateur) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        return paiementDAO.findAll();
    }

    /**
     * Solde net d'une expédition : paiements moins remboursements et annulations.
     */
    public BigDecimal getSoldeNet(Long idUtilisateur, Long idExpedition) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idExpedition, "Identifiant expédition");
        findExpeditionOrThrow(idExpedition);
        return calculerSoldeNet(idExpedition);
    }

    // ------------------------------------------------------------------
    // Sécurité, calculs et validation
    // ------------------------------------------------------------------

    private Utilisateur requireComptable(Long idUtilisateur) {
        return requireUser(idUtilisateur, Role.COMPTABLE);
    }

    private Utilisateur requireUser(Long idUtilisateur, Role... rolesAutorises) {
        if (idUtilisateur == null || idUtilisateur <= 0) {
            throw new AuthenticationException("Utilisateur non authentifié.");
        }
        try {
            Utilisateur acteur = utilisateurDAO.findById(idUtilisateur)
                    .orElseThrow(() -> new AuthenticationException("Session invalide."));
            if (!STATUT_ACTIF.equalsIgnoreCase(acteur.getStatut())) {
                throw new AuthenticationException("Compte utilisateur désactivé.");
            }
            if (acteur.getRole() == null || !isAllowed(acteur.getRole(), rolesAutorises)) {
                throw new AuthorizationException(
                        "Accès refusé aux paiements pour le rôle courant.");
            }
            return acteur;
        } catch (SQLException e) {
            throw new DatabaseException(
                    "Erreur lors de la vérification de l'utilisateur", e);
        }
    }

    private static boolean isAllowed(Role role, Role... rolesAutorises) {
        for (Role autorise : rolesAutorises) {
            if (autorise == role) {
                return true;
            }
        }
        return false;
    }

    private Expedition findExpeditionOrThrow(Long idExpedition) {
        return expeditionDAO.findById(idExpedition).orElseThrow(
                () -> new BusinessException("Expédition introuvable : " + idExpedition));
    }

    private BigDecimal calculerSoldeNet(Long idExpedition) {
        BigDecimal solde = BigDecimal.ZERO;
        for (PaiementExpedition operation : paiementDAO.findByExpeditionId(idExpedition)) {
            BigDecimal montant = operation.getMontantPaye();
            if (montant == null) {
                continue;
            }
            String type = operation.getTypeOperation();
            if (type == null || TYPE_PAIEMENT.equals(type)) {
                solde = solde.add(montant);
            } else if (TYPE_REMBOURSEMENT.equals(type) || TYPE_ANNULATION.equals(type)) {
                solde = solde.subtract(montant);
            }
        }
        return solde;
    }

    private static Object verrou(Long idExpedition) {
        return VERROUS.computeIfAbsent(idExpedition, identifiant -> new Object());
    }

    private static PaiementExpedition nouvelleOperation(
            Long idExpedition, String typeOperation, BigDecimal montant,
            LocalDate date, String modePaiement, String reference,
            Long idUtilisateur, String prefixeReference, String observation) {
        PaiementExpedition operation = new PaiementExpedition();
        operation.setIdPaiement(null);
        operation.setIdExpedition(idExpedition);
        operation.setTypeOperation(typeOperation);
        operation.setMontantPaye(montant);
        operation.setDatePaiement(date);
        operation.setModePaiement(modePaiement);
        operation.setReference(normaliserReference(reference, prefixeReference));
        operation.setObservation(observation);
        operation.setEnregistrePar(idUtilisateur);
        return operation;
    }

    private static void validateMontant(BigDecimal montant) {
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Montant de l'opération invalide.");
        }
    }

    private static LocalDate validateDate(LocalDate date) {
        if (date == null) {
            return LocalDate.now();
        }
        if (date.isAfter(LocalDate.now())) {
            throw new BusinessException("La date de paiement ne peut pas être future.");
        }
        return date;
    }

    private static void requireId(Long id, String libelle) {
        if (id == null || id <= 0) {
            throw new BusinessException(libelle + " obligatoire.");
        }
    }

    private static String requireText(String valeur, String libelle) {
        if (valeur == null || valeur.isBlank()) {
            throw new BusinessException(libelle + " obligatoire.");
        }
        return valeur.trim();
    }

    private static String normaliserReference(String reference, String prefixe) {
        if (reference == null || reference.isBlank()) {
            return prefixe + "-" + LocalDate.now().format(DATE_COMPACTE) + "-"
                    + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        }
        String normalisee = reference.trim();
        if (normalisee.length() > 100) {
            throw new BusinessException("Référence trop longue (100 caractères maximum).");
        }
        return normalisee;
    }
}
