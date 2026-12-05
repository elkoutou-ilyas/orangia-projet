package com.orangia.service;

import com.orangia.dao.impl.DemandeDepenseDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.DemandeDepenseDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Règles métier des demandes de dépense (table {@code DEMANDE_DEPENSE}).
 *
 * <p>Le Responsable crée, consulte et annule ses propres demandes dans sa ferme.
 * Le Comptable consulte globalement et prend les décisions. L'Administrateur
 * dispose d'une supervision en lecture seule. RH n'a aucun accès à ce module.
 * L'acceptation d'une demande ne crée jamais de dépense réelle : celle-ci est
 * enregistrée séparément par {@link DepenseService}.</p>
 *
 * <p>L'identité de l'appelant est vérifiée via {@link UtilisateurDAO}, car aucun
 * composant Session/AccessControl n'existe dans la branche courante.</p>
 */
public class DemandeDepenseService {

    private static final String STATUT_ACTIF = "ACTIF";
    private static final String STATUT_EN_ATTENTE = "EN_ATTENTE";
    private static final String STATUT_ACCEPTEE = "ACCEPTEE";
    private static final String STATUT_REFUSEE = "REFUSEE";
    private static final String STATUT_ANNULEE = "ANNULEE";
    private static final DateTimeFormatter DATE_COMPACTE =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT);

    private final DemandeDepenseDAO demandeDAO;
    private final UtilisateurDAO utilisateurDAO;

    public DemandeDepenseService() {
        this(new DemandeDepenseDAOImpl(), new UtilisateurDAOImpl());
    }

    public DemandeDepenseService(DemandeDepenseDAO demandeDAO,
                                 UtilisateurDAO utilisateurDAO) {
        this.demandeDAO = Objects.requireNonNull(demandeDAO, "demandeDAO");
        this.utilisateurDAO = Objects.requireNonNull(utilisateurDAO, "utilisateurDAO");
    }

    /**
     * Crée une demande de dépense pour la ferme du Responsable connecté.
     * La ferme transmise par l'interface est ignorée.
     */
    public DemandeDepense createDemande(Long idUtilisateur, DemandeDepense demande) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.RESPONSABLE);
        if (demande == null) {
            throw new BusinessException("Demande de dépense obligatoire.");
        }
        if (acteur.getIdFerme() == null || acteur.getIdFerme() <= 0) {
            throw new AuthorizationException("Responsable sans ferme affectée.");
        }

        DemandeDepense aCreer = copy(demande);
        aCreer.setIdDemande(null);
        aCreer.setIdFerme(acteur.getIdFerme());
        aCreer.setReference(normaliserReference(aCreer.getReference(), "DD"));
        aCreer.setSujet(requireText(aCreer.getSujet(), "Sujet"));
        aCreer.setCategorie(requireText(aCreer.getCategorie(), "Catégorie"));
        validateMontant(aCreer.getMontantEstime());
        requireText(aCreer.getJustification(), "Justification");
        aCreer.setDateDemande(aCreer.getDateDemande() == null
                ? LocalDate.now() : aCreer.getDateDemande());
        aCreer.setDateDecision(null);
        aCreer.setStatut(STATUT_EN_ATTENTE);
        aCreer.setCreePar(acteur.getIdUtilisateur());
        aCreer.setTraiteePar(null);
        aCreer.setCommentaireComptable(null);
        aCreer.setMotifRefus(null);

        return demandeDAO.save(aCreer);
    }

    /**
     * Consulte une demande dans le périmètre autorisé.
     */
    public Optional<DemandeDepense> getDemandeById(Long idUtilisateur, Long idDemande) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idDemande, "Identifiant demande");
        Optional<DemandeDepense> demande = demandeDAO.findById(idDemande);
        if (demande.isPresent() && !isVisibleToResponsable(acteur, demande.get())) {
            return Optional.empty();
        }
        return demande;
    }

    /**
     * Consulte les demandes visibles : toutes pour Comptable/Administrateur,
     * uniquement celles de sa ferme pour le Responsable.
     */
    public List<DemandeDepense> getDemandes(Long idUtilisateur) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        return filterForResponsable(acteur, demandeDAO.findAll());
    }

    /**
     * Consulte les demandes d'une ferme. Un Responsable ne peut jamais passer
     * une ferme différente de la sienne.
     */
    public List<DemandeDepense> getDemandesByFerme(Long idUtilisateur, Long idFerme) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        Long fermeCible = idFerme;
        if (acteur.getRole() == Role.RESPONSABLE) {
            if (idFerme != null && !Objects.equals(idFerme, acteur.getIdFerme())) {
                throw new AuthorizationException("Accès refusé à une autre ferme.");
            }
            fermeCible = acteur.getIdFerme();
        }
        return fermeCible == null
                ? demandeDAO.findAll() : demandeDAO.findByFermeId(fermeCible);
    }

    /**
     * Consulte les demandes en attente de décision.
     */
    public List<DemandeDepense> getPendingDemandes(Long idUtilisateur) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        return filterForResponsable(acteur, demandeDAO.findPending());
    }

    /**
     * Accepte une demande. Aucune dépense réelle n'est créée ici.
     */
    public DemandeDepense acceptDemande(Long idUtilisateur, Long idDemande,
                                        String commentaireComptable) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.COMPTABLE);
        DemandeDepense demande = findPendingOrThrow(idDemande);
        DemandeDepense decision = copy(demande);
        decision.setStatut(STATUT_ACCEPTEE);
        decision.setTraiteePar(acteur.getIdUtilisateur());
        decision.setDateDecision(LocalDate.now());
        decision.setCommentaireComptable(
                trimToNull(commentaireComptable) == null
                        ? "Demande acceptée." : commentaireComptable.trim());
        decision.setMotifRefus(null);
        demandeDAO.update(decision);
        return decision;
    }

    /**
     * Refuse une demande avec un motif obligatoire.
     */
    public DemandeDepense refuseDemande(Long idUtilisateur, Long idDemande,
                                        String motifRefus) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.COMPTABLE);
        String motif = requireText(motifRefus, "Motif de refus");
        DemandeDepense demande = findPendingOrThrow(idDemande);
        DemandeDepense decision = copy(demande);
        decision.setStatut(STATUT_REFUSEE);
        decision.setTraiteePar(acteur.getIdUtilisateur());
        decision.setDateDecision(LocalDate.now());
        decision.setCommentaireComptable(motif);
        decision.setMotifRefus(motif);
        demandeDAO.update(decision);
        return decision;
    }

    /**
     * Annule une demande encore en attente. Le Responsable ne peut annuler que
     * ses propres demandes ; aucune donnée n'est supprimée physiquement.
     */
    public DemandeDepense cancelDemande(Long idUtilisateur, Long idDemande) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.RESPONSABLE);
        DemandeDepense demande = findPendingOrThrow(idDemande);
        if (!Objects.equals(demande.getCreePar(), acteur.getIdUtilisateur())
                || !Objects.equals(demande.getIdFerme(), acteur.getIdFerme())) {
            throw new AuthorizationException("Demande hors du périmètre du Responsable.");
        }
        DemandeDepense annulation = copy(demande);
        annulation.setStatut(STATUT_ANNULEE);
        annulation.setDateDecision(LocalDate.now());
        demandeDAO.update(annulation);
        return annulation;
    }

    // ------------------------------------------------------------------
    // Sécurité, validation et utilitaires
    // ------------------------------------------------------------------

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
                throw new AuthorizationException("Accès refusé pour le rôle courant.");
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

    private boolean isVisibleToResponsable(Utilisateur acteur, DemandeDepense demande) {
        return acteur.getRole() != Role.RESPONSABLE
                || Objects.equals(demande.getIdFerme(), acteur.getIdFerme());
    }

    private List<DemandeDepense> filterForResponsable(
            Utilisateur acteur, List<DemandeDepense> demandes) {
        List<DemandeDepense> resultat = new ArrayList<>();
        for (DemandeDepense demande : demandes) {
            if (isVisibleToResponsable(acteur, demande)) {
                resultat.add(demande);
            }
        }
        return resultat;
    }

    private DemandeDepense findPendingOrThrow(Long idDemande) {
        requireId(idDemande, "Identifiant demande");
        DemandeDepense demande = demandeDAO.findById(idDemande).orElseThrow(
                () -> new BusinessException("Demande de dépense introuvable : " + idDemande));
        if (!STATUT_EN_ATTENTE.equals(demande.getStatut())) {
            throw new BusinessException(
                    "Seules les demandes en attente peuvent être traitées.");
        }
        return demande;
    }

    private static void validateMontant(BigDecimal montant) {
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Montant estimé invalide.");
        }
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

    private static String trimToNull(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        return valeur.trim();
    }

    private static String normaliserReference(String reference, String prefixe) {
        if (reference == null || reference.isBlank()) {
            return prefixe + "-" + LocalDate.now().format(DATE_COMPACTE) + "-"
                    + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        }
        String normalisee = reference.trim();
        if (normalisee.length() > 40) {
            throw new BusinessException("Référence trop longue (40 caractères maximum).");
        }
        return normalisee;
    }

    private static DemandeDepense copy(DemandeDepense source) {
        DemandeDepense copie = new DemandeDepense();
        copie.setIdDemande(source.getIdDemande());
        copie.setIdFerme(source.getIdFerme());
        copie.setReference(source.getReference());
        copie.setSujet(source.getSujet());
        copie.setCategorie(source.getCategorie());
        copie.setMontantEstime(source.getMontantEstime());
        copie.setDescription(source.getDescription());
        copie.setJustification(source.getJustification());
        copie.setDateDemande(source.getDateDemande());
        copie.setDateDecision(source.getDateDecision());
        copie.setStatut(source.getStatut());
        copie.setCreePar(source.getCreePar());
        copie.setTraiteePar(source.getTraiteePar());
        copie.setCommentaireComptable(source.getCommentaireComptable());
        copie.setMotifRefus(source.getMotifRefus());
        return copie;
    }
}
