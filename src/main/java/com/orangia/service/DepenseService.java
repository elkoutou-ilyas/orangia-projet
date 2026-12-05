package com.orangia.service;

import com.orangia.dao.impl.DemandeDepenseDAOImpl;
import com.orangia.dao.impl.DepenseDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.DemandeDepenseDAO;
import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Depense;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Règles métier des dépenses réellement effectuées (table {@code DEPENSE}).
 *
 * <p>Seul le Comptable enregistre et annule une dépense. L'Administrateur est
 * supervisateur en lecture seule ; Responsable et RH n'ont pas accès aux
 * données financières. Une dépense peut être liée à une demande acceptée, mais
 * l'acceptation de la demande ne crée jamais la dépense automatiquement.</p>
 *
 * <p>L'identité de l'appelant est vérifiée via {@link UtilisateurDAO}. Aucune
 * suppression physique n'est exposée : une annulation est un changement de
 * statut et conserve l'historique.</p>
 */
public class DepenseService {

    private static final String STATUT_ACTIF = "ACTIF";
    private static final String STATUT_ENREGISTREE = "ENREGISTREE";
    private static final String STATUT_ANNULEE = "ANNULEE";
    private static final String DEMANDE_ACCEPTEE = "ACCEPTEE";
    private static final DateTimeFormatter DATE_COMPACTE =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT);

    private static final Set<String> CATEGORIES_AUTORISEES = Set.of(
            "MAIN_OEUVRE", "MATERIEL", "CARBURANT", "ENTRETIEN",
            "IRRIGATION", "ENGRAIS", "ELECTRICITE", "AUTRES");

    private final DepenseDAO depenseDAO;
    private final DemandeDepenseDAO demandeDAO;
    private final UtilisateurDAO utilisateurDAO;

    public DepenseService() {
        this(new DepenseDAOImpl(), new DemandeDepenseDAOImpl(), new UtilisateurDAOImpl());
    }

    public DepenseService(DepenseDAO depenseDAO, DemandeDepenseDAO demandeDAO,
                          UtilisateurDAO utilisateurDAO) {
        this.depenseDAO = Objects.requireNonNull(depenseDAO, "depenseDAO");
        this.demandeDAO = Objects.requireNonNull(demandeDAO, "demandeDAO");
        this.utilisateurDAO = Objects.requireNonNull(utilisateurDAO, "utilisateurDAO");
    }

    /**
     * Enregistre une dépense réelle après sa réalisation.
     */
    public Depense enregistrerDepense(Long idUtilisateur, Depense depense) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.COMPTABLE);
        if (depense == null) {
            throw new BusinessException("Dépense obligatoire.");
        }

        Depense aCreer = copy(depense);
        aCreer.setIdDepense(null);
        requireId(aCreer.getIdFerme(), "Identifiant ferme");
        aCreer.setReference(normaliserReference(aCreer.getReference()));
        aCreer.setCategorie(validateCategorie(aCreer.getCategorie()));
        aCreer.setDescription(trimToNull(aCreer.getDescription()));
        validateMontant(aCreer.getMontant());
        aCreer.setDateDepense(validateDate(aCreer.getDateDepense()));
        aCreer.setModePaiement(requireText(aCreer.getModePaiement(), "Mode de paiement"));
        aCreer.setStatut(STATUT_ENREGISTREE);
        aCreer.setEnregistrePar(acteur.getIdUtilisateur());

        if (aCreer.getIdDemande() != null) {
            validateDemandeLiee(aCreer.getIdDemande(), aCreer.getIdFerme());
        }
        return depenseDAO.save(aCreer);
    }

    /**
     * Consulte une dépense par identifiant.
     */
    public Optional<Depense> getDepenseById(Long idUtilisateur, Long idDepense) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idDepense, "Identifiant dépense");
        return depenseDAO.findById(idDepense);
    }

    /**
     * Consulte toutes les dépenses.
     */
    public List<Depense> getAllDepenses(Long idUtilisateur) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        return depenseDAO.findAll();
    }

    /**
     * Consulte les dépenses d'une ferme.
     */
    public List<Depense> getDepensesByFerme(Long idUtilisateur, Long idFerme) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idFerme, "Identifiant ferme");
        return depenseDAO.findByFermeId(idFerme);
    }

    /**
     * Consulte les dépenses d'une période.
     */
    public List<Depense> getDepensesByPeriod(Long idUtilisateur,
                                                       LocalDate dateDebut,
                                                       LocalDate dateFin) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        if (dateDebut == null || dateFin == null) {
            throw new BusinessException("Période obligatoire.");
        }
        if (dateDebut.isAfter(dateFin)) {
            throw new BusinessException("La date de début doit précéder la date de fin.");
        }
        return depenseDAO.findByPeriod(dateDebut, dateFin);
    }

    /**
     * Consulte les dépenses liées à une demande.
     */
    public List<Depense> getDepensesByDemande(Long idUtilisateur, Long idDemande) {
        requireUser(idUtilisateur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idDemande, "Identifiant demande");
        return depenseDAO.findByDemandeId(idDemande);
    }

    /**
     * Annule une dépense sans la supprimer ni modifier son montant historique.
     */
    public Depense annulerDepense(Long idUtilisateur, Long idDepense, String motif) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.COMPTABLE);
        String motifAnnulation = requireText(motif, "Motif d'annulation");
        requireId(idDepense, "Identifiant dépense");

        Depense existante = depenseDAO.findById(idDepense).orElseThrow(
                () -> new BusinessException("Dépense introuvable : " + idDepense));
        if (!STATUT_ENREGISTREE.equals(existante.getStatut())) {
            throw new BusinessException("Seule une dépense enregistrée peut être annulée.");
        }

        Depense annulation = copy(existante);
        annulation.setStatut(STATUT_ANNULEE);
        annulation.setMotifAnnulation(motifAnnulation);
        annulation.setAnnulePar(acteur.getIdUtilisateur());
        annulation.setDateAnnulation(OffsetDateTime.now());
        depenseDAO.update(annulation);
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
                throw new AuthorizationException(
                        "Accès refusé aux données financières pour le rôle courant.");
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

    private void validateDemandeLiee(Long idDemande, Long idFerme) {
        DemandeDepense demande = demandeDAO.findById(idDemande).orElseThrow(
                () -> new BusinessException("Demande de dépense introuvable : " + idDemande));
        if (!Objects.equals(demande.getIdFerme(), idFerme)) {
            throw new BusinessException("La demande liée appartient à une autre ferme.");
        }
        if (!DEMANDE_ACCEPTEE.equals(demande.getStatut())) {
            throw new BusinessException(
                    "Une dépense ne peut être liée qu'à une demande acceptée.");
        }
    }

    private static String validateCategorie(String categorie) {
        String normalisee = requireText(categorie, "Catégorie").toUpperCase(Locale.ROOT);
        if (!CATEGORIES_AUTORISEES.contains(normalisee)) {
            throw new BusinessException("Catégorie de dépense invalide : " + categorie);
        }
        return normalisee;
    }

    private static void validateMontant(BigDecimal montant) {
        if (montant == null || montant.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Montant de la dépense invalide.");
        }
    }

    private static LocalDate validateDate(LocalDate date) {
        if (date == null) {
            return LocalDate.now();
        }
        if (date.isAfter(LocalDate.now())) {
            throw new BusinessException("La date de dépense ne peut pas être future.");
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

    private static String trimToNull(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        return valeur.trim();
    }

    private static String normaliserReference(String reference) {
        if (reference == null || reference.isBlank()) {
            return "DP-" + LocalDate.now().format(DATE_COMPACTE) + "-"
                    + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        }
        String normalisee = reference.trim();
        if (normalisee.length() > 40) {
            throw new BusinessException("Référence trop longue (40 caractères maximum).");
        }
        return normalisee;
    }

    private static Depense copy(Depense source) {
        Depense copie = new Depense();
        copie.setIdDepense(source.getIdDepense());
        copie.setIdFerme(source.getIdFerme());
        copie.setIdDemande(source.getIdDemande());
        copie.setReference(source.getReference());
        copie.setCategorie(source.getCategorie());
        copie.setDescription(source.getDescription());
        copie.setFournisseur(source.getFournisseur());
        copie.setMontant(source.getMontant());
        copie.setDateDepense(source.getDateDepense());
        copie.setModePaiement(source.getModePaiement());
        copie.setStatut(source.getStatut());
        copie.setEnregistrePar(source.getEnregistrePar());
        copie.setMotifAnnulation(source.getMotifAnnulation());
        copie.setAnnulePar(source.getAnnulePar());
        copie.setDateAnnulation(source.getDateAnnulation());
        copie.setJustificatif(source.getJustificatif());
        return copie;
    }
}
