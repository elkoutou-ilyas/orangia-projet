package com.orangia.service;

import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.PasswordHasher;
import com.orangia.security.RoleAccess.Permission;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.validation.InputValidator;
import com.orangia.validation.LoginValidator;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service de gestion des comptes utilisateurs (réservé à l'Administrateur),
 * des réinitialisations de secrets et de la consultation sécurisée des profils.
 *
 * <p>Aucun mot de passe, code alphanumérique ou hash n'est jamais retourné par
 * les méthodes de consultation.</p>
 */
public class UtilisateurService {

    public static final String STATUT_ACTIF = "ACTIF";
    public static final String STATUT_DESACTIVE = "DESACTIVE";
    public static final String STATUT_SUSPENDU = "SUSPENDU";

    private final UtilisateurDAO utilisateurDAO;
    private final PasswordHasher passwordHasher;
    private final AdminCodeHasher adminCodeHasher;
    private final AuthorizationService authorizationService;
    private final JournalActionService journalActionService;
    private final TransactionManager transactionManager;

    /**
     * Représentation sûre d'un profil utilisateur, garantie sans hashes.
     */
    public record ProfilUtilisateur(
            Long idUtilisateur,
            Role role,
            Long idFerme,
            String identifiant,
            String nom,
            String prenom,
            String telephone,
            String email,
            String statut,
            OffsetDateTime dateCreation,
            OffsetDateTime derniereConnexion
    ) {
        public static ProfilUtilisateur from(Utilisateur u) {
            return new ProfilUtilisateur(
                    u.getIdUtilisateur(),
                    u.getRole(),
                    u.getIdFerme(),
                    u.getIdentifiant(),
                    u.getNom(),
                    u.getPrenom(),
                    u.getTelephone(),
                    u.getEmail(),
                    u.getStatut(),
                    u.getDateCreation(),
                    u.getDerniereConnexion()
            );
        }
    }

    public UtilisateurService(
            UtilisateurDAO utilisateurDAO,
            PasswordHasher passwordHasher,
            AdminCodeHasher adminCodeHasher,
            AuthorizationService authorizationService,
            JournalActionService journalActionService,
            TransactionManager transactionManager
    ) {
        this.utilisateurDAO = requireNonNull(utilisateurDAO, "UtilisateurDAO");
        this.passwordHasher = requireNonNull(passwordHasher, "PasswordHasher");
        this.adminCodeHasher = requireNonNull(adminCodeHasher, "AdminCodeHasher");
        this.authorizationService = requireNonNull(authorizationService, "AuthorizationService");
        this.journalActionService = requireNonNull(journalActionService, "JournalActionService");
        this.transactionManager = requireNonNull(transactionManager, "TransactionManager");
    }

    /**
     * Crée un nouveau compte utilisateur. Réservé à l'Administrateur.
     */
    public ProfilUtilisateur creerCompte(
            String identifiant,
            char[] motDePasse,
            char[] codeAdmin,
            Role role,
            Long idFerme,
            String nom,
            String prenom,
            String telephone,
            String email
    ) {
        UserSession admin = authorizationService.requirePermission(Permission.UTILISATEURS_GERER);

        String idNorm = LoginValidator.validateIdentifiant(identifiant);
        LoginValidator.validateNewPassword(motDePasse);
        if (role == null) {
            throw new BusinessException("Le rôle est obligatoire.");
        }

        String nomNorm = InputValidator.requireMaxLength(nom, 100, "nom");
        String prenomNorm = InputValidator.requireMaxLength(prenom, 100, "prénom");
        if (!InputValidator.isValidEmail(email)) {
            throw new BusinessException("Format d'email invalide.");
        }
        if (!InputValidator.isValidTelephone(telephone)) {
            throw new BusinessException("Format de téléphone invalide.");
        }

        Long fermeValidee = validerCoherenceRoleFerme(role, idFerme, null);
        String codeHash = null;
        if (role == Role.ADMINISTRATEUR) {
            LoginValidator.validateAdminCodeFormat(codeAdmin);
            codeHash = adminCodeHasher.hash(codeAdmin);
        }

        verifierUniciteIdentifiant(idNorm);

        String passwordHash = passwordHasher.hash(motDePasse);

        Utilisateur nouveau = new Utilisateur();
        nouveau.setIdentifiant(idNorm);
        nouveau.setRole(role);
        nouveau.setIdFerme(fermeValidee);
        nouveau.setMotDePasseHash(passwordHash);
        nouveau.setCodeAccesHash(codeHash);
        nouveau.setNom(nomNorm);
        nouveau.setPrenom(prenomNorm);
        nouveau.setTelephone(InputValidator.isBlank(telephone) ? null : telephone.trim());
        nouveau.setEmail(InputValidator.isBlank(email) ? null : email.trim());
        nouveau.setStatut(STATUT_ACTIF);

        Utilisateur cree = transactionManager.executeInTransaction(conn -> {
            Utilisateur saved = utilisateurDAO.save(nouveau, conn);
            Map<String, Object> nouvelles = new LinkedHashMap<>();
            nouvelles.put("identifiant", saved.getIdentifiant());
            nouvelles.put("role", saved.getRole().name());
            nouvelles.put("idFerme", saved.getIdFerme());
            nouvelles.put("statut", saved.getStatut());

            journalActionService.logAction(
                    admin.idUtilisateur(),
                    saved.getIdFerme(),
                    "CREATION_UTILISATEUR",
                    "ADMINISTRATION",
                    "UTILISATEUR",
                    saved.getIdUtilisateur(),
                    "Création du compte " + saved.getIdentifiant() + " (" + saved.getRole() + ")",
                    null,
                    nouvelles,
                    JournalActionService.RESULTAT_SUCCES,
                    null,
                    conn
            );
            return saved;
        });

        return ProfilUtilisateur.from(cree);
    }

    /**
     * Crée le tout premier compte Administrateur depuis l'écran de connexion.
     *
     * <p>Cette opération est volontairement ouverte sans session : elle n'est
     * autorisée que si aucun compte Administrateur n'existe. La règle est
     * vérifiée une première fois avant le hachage, puis de nouveau dans la
     * transaction avec un verrou PostgreSQL (trigger
     * {@code trg_utilisateur_admin_unique}) pour empêcher deux créations
     * concurrentes.</p>
     *
     * @return le profil créé, sans aucun hash
     */
    public ProfilUtilisateur creerPremierAdministrateur(
            String identifiant,
            char[] motDePasse,
            char[] confirmationMotDePasse,
            char[] codeAdmin,
            char[] confirmationCodeAdmin,
            String nom,
            String prenom,
            String email
    ) {
        String idNorm = LoginValidator.validateIdentifiant(identifiant);
        LoginValidator.validateNewPassword(motDePasse);
        if (confirmationMotDePasse == null || !Arrays.equals(motDePasse, confirmationMotDePasse)) {
            throw new BusinessException("Les deux mots de passe ne correspondent pas.");
        }
        LoginValidator.validateAdminCodeFormat(codeAdmin);
        if (confirmationCodeAdmin == null || !Arrays.equals(codeAdmin, confirmationCodeAdmin)) {
            throw new BusinessException("Les deux codes d'accès ne correspondent pas.");
        }

        String nomNorm = InputValidator.requireMaxLength(nom, 100, "nom");
        String prenomNorm = InputValidator.requireMaxLength(prenom, 100, "prénom");
        if (!InputValidator.isValidEmail(email)) {
            throw new BusinessException("Format d'email invalide.");
        }

        if (administrateurExiste()) {
            throw new BusinessException(
                    "Un compte Administrateur existe déjà. La création d'un second compte est interdite.");
        }

        String passwordHash = passwordHasher.hash(motDePasse);
        String codeHash = adminCodeHasher.hash(codeAdmin);

        Utilisateur nouveau = new Utilisateur();
        nouveau.setIdentifiant(idNorm);
        nouveau.setRole(Role.ADMINISTRATEUR);
        nouveau.setIdFerme(null);
        nouveau.setMotDePasseHash(passwordHash);
        nouveau.setCodeAccesHash(codeHash);
        nouveau.setNom(nomNorm);
        nouveau.setPrenom(prenomNorm);
        nouveau.setTelephone(null);
        nouveau.setEmail(InputValidator.isBlank(email) ? null : email.trim());
        nouveau.setStatut(STATUT_ACTIF);

        Utilisateur cree = transactionManager.executeInTransaction(conn -> {
            if (utilisateurDAO.existsByRole(Role.ADMINISTRATEUR, conn)) {
                throw new BusinessException(
                        "Un compte Administrateur existe déjà. La création d'un second compte est interdite.");
            }

            Utilisateur saved = utilisateurDAO.save(nouveau, conn);
            Map<String, Object> nouvelles = new LinkedHashMap<>();
            nouvelles.put("identifiant", saved.getIdentifiant());
            nouvelles.put("role", saved.getRole().name());
            nouvelles.put("statut", saved.getStatut());

            journalActionService.logAction(
                    saved.getIdUtilisateur(),
                    null,
                    "CREATION_ADMINISTRATEUR_INITIAL",
                    "ADMINISTRATION",
                    "UTILISATEUR",
                    saved.getIdUtilisateur(),
                    "Création du premier compte Administrateur " + saved.getIdentifiant(),
                    null,
                    nouvelles,
                    JournalActionService.RESULTAT_SUCCES,
                    null,
                    conn
            );
            return saved;
        });

        return ProfilUtilisateur.from(cree);
    }

    /**
     * Indique si un compte Administrateur existe déjà.
     *
     * <p>Utilisé par l'écran de connexion pour masquer le lien d'inscription
     * une fois le compte unique créé.</p>
     */
    public boolean administrateurExiste() {
        try {
            return utilisateurDAO.existsByRole(Role.ADMINISTRATEUR);
        } catch (SQLException e) {
            throw new DatabaseException(
                    "Erreur lors de la vérification du compte Administrateur.", e);
        }
    }

    /**
     * Réinitialise le mot de passe d'un compte. Réservé à l'Administrateur.
     */
    public void reinitialiserMotDePasse(Long idUtilisateur, char[] nouveauMotDePasse, String motif) {
        UserSession admin = authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        LoginValidator.validateNewPassword(nouveauMotDePasse);
        Utilisateur cible = chargerUtilisateur(idUtilisateur);
        String nouveauHash = passwordHasher.hash(nouveauMotDePasse);

        transactionManager.executeInTransactionVoid(conn -> {
            utilisateurDAO.updatePasswordHash(cible.getIdUtilisateur(), nouveauHash, conn);
            journalActionService.logSecurityEvent(
                    admin.idUtilisateur(),
                    cible.getIdentifiant(),
                    cible.getIdFerme(),
                    "REINITIALISATION_MOT_DE_PASSE",
                    "Réinitialisation du mot de passe du compte " + cible.getIdentifiant(),
                    JournalActionService.RESULTAT_SUCCES,
                    InputValidator.isBlank(motif) ? "Réinitialisation par l'Administrateur" : motif.trim(),
                    conn
            );
        });
    }

    /**
     * Réinitialise / modifie le code alphanumérique d'un compte Administrateur.
     */
    public void reinitialiserCodeAdmin(Long idUtilisateur, char[] nouveauCodeAdmin, String motif) {
        UserSession admin = authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        LoginValidator.validateAdminCodeFormat(nouveauCodeAdmin);
        Utilisateur cible = chargerUtilisateur(idUtilisateur);
        if (cible.getRole() != Role.ADMINISTRATEUR) {
            throw new BusinessException(
                    "Seul un compte Administrateur possède un code d'accès alphanumérique.");
        }

        String nouveauCodeHash = adminCodeHasher.hash(nouveauCodeAdmin);
        transactionManager.executeInTransactionVoid(conn -> {
            utilisateurDAO.updateCodeAccesHash(cible.getIdUtilisateur(), nouveauCodeHash, conn);
            journalActionService.logSecurityEvent(
                    admin.idUtilisateur(),
                    cible.getIdentifiant(),
                    null,
                    "REINITIALISATION_CODE_ADMIN",
                    "Modification du code alphanumérique Administrateur pour " + cible.getIdentifiant(),
                    JournalActionService.RESULTAT_SUCCES,
                    InputValidator.isBlank(motif) ? "Changement contrôlé par l'Administrateur" : motif.trim(),
                    conn
            );
        });
    }

    public void activerCompte(Long idUtilisateur, String motif) {
        changerStatut(idUtilisateur, STATUT_ACTIF, "ACTIVATION_UTILISATEUR", motif);
    }

    public void desactiverCompte(Long idUtilisateur, String motif) {
        changerStatut(idUtilisateur, STATUT_DESACTIVE, "DESACTIVATION_UTILISATEUR", motif);
    }

    public void suspendreCompte(Long idUtilisateur, String motif) {
        changerStatut(idUtilisateur, STATUT_SUSPENDU, "SUSPENSION_UTILISATEUR", motif);
    }

    /**
     * Met à jour les informations non secrètes d'un compte utilisateur.
     * Réservé à l'Administrateur. Ne modifie jamais le hash du mot de passe.
     *
     * <p>Le hash du code Administrateur n'est jamais retourné ni consulté ici :
     * seule sa présence est auditée. Pour promouvoir un compte en Administrateur,
     * utiliser la surcharge acceptant un nouveau code alphanumérique. Une rétrogradation
     * efface le hash du code afin de respecter la contrainte SQL
     * « code_acces_hash NULL pour non-Administrateur ».</p>
     */
    public ProfilUtilisateur modifierCompte(
            Long idUtilisateur,
            Role role,
            Long idFerme,
            String nom,
            String prenom,
            String telephone,
            String email
    ) {
        return modifierCompte(idUtilisateur, role, idFerme, nom, prenom, telephone, email, null);
    }

    /**
     * Variante permettant de fournir le code alphanumérique lors d'une promotion
     * d'un compte vers le rôle Administrateur. Le code est haché avant persistance
     * et n'est jamais journalisé.
     */
    public ProfilUtilisateur modifierCompte(
            Long idUtilisateur,
            Role role,
            Long idFerme,
            String nom,
            String prenom,
            String telephone,
            String email,
            char[] nouveauCodeAdmin
    ) {
        UserSession admin = authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        Utilisateur cible = chargerUtilisateur(idUtilisateur);
        if (role == null) {
            throw new BusinessException("Le rôle est obligatoire.");
        }

        String nomNorm = InputValidator.requireMaxLength(nom, 100, "nom");
        String prenomNorm = InputValidator.requireMaxLength(prenom, 100, "prénom");
        if (!InputValidator.isValidEmail(email)) {
            throw new BusinessException("Format d'email invalide.");
        }
        if (!InputValidator.isValidTelephone(telephone)) {
            throw new BusinessException("Format de téléphone invalide.");
        }

        String codeHashActuel = cible.getCodeAccesHash();
        boolean codeActuelPresent = codeHashActuel != null && !codeHashActuel.isBlank();
        boolean fourniNouveauCode = nouveauCodeAdmin != null && nouveauCodeAdmin.length > 0;
        String nouveauCodeHash = null;

        if (role == Role.ADMINISTRATEUR) {
            if (!fourniNouveauCode && !codeActuelPresent) {
                throw new BusinessException(
                        "Un compte Administrateur doit recevoir un code alphanumérique.");
            }
            if (fourniNouveauCode) {
                LoginValidator.validateAdminCodeFormat(nouveauCodeAdmin);
                nouveauCodeHash = adminCodeHasher.hash(nouveauCodeAdmin);
            }
        }

        Long fermeValidee = validerCoherenceRoleFerme(role, idFerme, cible.getIdUtilisateur());

        Map<String, Object> anciennes = new LinkedHashMap<>();
        anciennes.put("role", cible.getRole().name());
        anciennes.put("idFerme", cible.getIdFerme());
        anciennes.put("nom", cible.getNom());
        anciennes.put("prenom", cible.getPrenom());
        anciennes.put("codeAdminPresent", codeActuelPresent);

        cible.setRole(role);
        cible.setIdFerme(fermeValidee);
        cible.setNom(nomNorm);
        cible.setPrenom(prenomNorm);
        cible.setTelephone(InputValidator.isBlank(telephone) ? null : telephone.trim());
        cible.setEmail(InputValidator.isBlank(email) ? null : email.trim());
        cible.setCodeAccesHash(role == Role.ADMINISTRATEUR
                ? (nouveauCodeHash != null ? nouveauCodeHash : codeHashActuel)
                : null);

        Map<String, Object> nouvelles = new LinkedHashMap<>();
        nouvelles.put("role", cible.getRole().name());
        nouvelles.put("idFerme", cible.getIdFerme());
        nouvelles.put("nom", cible.getNom());
        nouvelles.put("prenom", cible.getPrenom());
        nouvelles.put("codeAdminPresent", role == Role.ADMINISTRATEUR);

        // Le rôle et le hash du code sont écrits dans le même UPDATE afin que
        // le trigger PostgreSQL « code_acces_hash » ne voie jamais un état intermédiaire.
        transactionManager.executeInTransactionVoid(conn -> {
            utilisateurDAO.update(cible, conn);
            journalActionService.logAction(
                    admin.idUtilisateur(),
                    cible.getIdFerme(),
                    "MODIFICATION_UTILISATEUR",
                    "ADMINISTRATION",
                    "UTILISATEUR",
                    cible.getIdUtilisateur(),
                    "Modification du compte " + cible.getIdentifiant(),
                    anciennes,
                    nouvelles,
                    JournalActionService.RESULTAT_SUCCES,
                    null,
                    conn
            );
        });

        return ProfilUtilisateur.from(cible);
    }

    /**
     * Affecte un Responsable de ferme à une ferme donnée (un seul Responsable actif par ferme).
     * Réservé à l'Administrateur.
     */
    public void assignerFerme(Long idUtilisateur, Long idFerme) {
        UserSession admin = authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        Utilisateur cible = chargerUtilisateur(idUtilisateur);
        if (cible.getRole() != Role.RESPONSABLE) {
            throw new BusinessException(
                    "Seul un compte Responsable de ferme peut être affecté à une ferme.");
        }
        Long fermeValidee = validerCoherenceRoleFerme(Role.RESPONSABLE, idFerme, cible.getIdUtilisateur());
        Long ancienneFerme = cible.getIdFerme();
        cible.setIdFerme(fermeValidee);

        transactionManager.executeInTransactionVoid(conn -> {
            utilisateurDAO.update(cible, conn);
            journalActionService.logAction(
                    admin.idUtilisateur(),
                    fermeValidee,
                    "AFFECTATION_FERME",
                    "ADMINISTRATION",
                    "UTILISATEUR",
                    cible.getIdUtilisateur(),
                    "Affectation du Responsable " + cible.getIdentifiant() + " à la ferme " + fermeValidee,
                    Map.of("idFerme", ancienneFerme != null ? ancienneFerme : ""),
                    Map.of("idFerme", fermeValidee),
                    JournalActionService.RESULTAT_SUCCES,
                    null,
                    conn
            );
        });
    }

    /**
     * Liste tous les comptes sans exposer aucun hash. Réservé à l'Administrateur.
     */
    public List<ProfilUtilisateur> listerUtilisateurs() {
        authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        try {
            return utilisateurDAO.findAll().stream()
                    .map(ProfilUtilisateur::from)
                    .toList();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la récupération des utilisateurs.", e);
        }
    }

    /**
     * Consulte le profil de l'utilisateur actuellement connecté (sans hashes).
     */
    public ProfilUtilisateur consulterMonProfil() {
        UserSession session = authorizationService.requireAuthenticated();
        return ProfilUtilisateur.from(chargerUtilisateur(session.idUtilisateur()));
    }

    /**
     * Consulte le profil d'un utilisateur : autorisé pour soi-même ou pour l'Administrateur.
     */
    public ProfilUtilisateur consulterProfil(Long idUtilisateur) {
        UserSession session = authorizationService.requireAuthenticated();
        if (idUtilisateur == null) {
            throw new BusinessException("L'identifiant utilisateur est obligatoire.");
        }
        if (!session.idUtilisateur().equals(idUtilisateur)
                && session.role() != Role.ADMINISTRATEUR) {
            authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        }
        return ProfilUtilisateur.from(chargerUtilisateur(idUtilisateur));
    }

    private void changerStatut(Long idUtilisateur, String nouveauStatut, String action, String motif) {
        UserSession admin = authorizationService.requirePermission(Permission.UTILISATEURS_GERER);
        Utilisateur cible = chargerUtilisateur(idUtilisateur);
        if (admin.idUtilisateur().equals(cible.getIdUtilisateur()) && !STATUT_ACTIF.equals(nouveauStatut)) {
            throw new BusinessException("Un Administrateur ne peut pas désactiver ou suspendre son propre compte.");
        }

        String ancienStatut = cible.getStatut();
        transactionManager.executeInTransactionVoid(conn -> {
            utilisateurDAO.updateStatut(cible.getIdUtilisateur(), nouveauStatut, conn);
            journalActionService.logAction(
                    admin.idUtilisateur(),
                    cible.getIdFerme(),
                    action,
                    "ADMINISTRATION",
                    "UTILISATEUR",
                    cible.getIdUtilisateur(),
                    "Changement de statut du compte " + cible.getIdentifiant(),
                    Map.of("statut", ancienStatut != null ? ancienStatut : ""),
                    Map.of("statut", nouveauStatut),
                    JournalActionService.RESULTAT_SUCCES,
                    motif,
                    conn
            );
        });
    }

    private Long validerCoherenceRoleFerme(Role role, Long idFerme, Long idUtilisateurActuel) {
        if (role == Role.RESPONSABLE) {
            if (idFerme == null || idFerme <= 0) {
                throw new BusinessException("Un Responsable de ferme doit être associé à une ferme valide.");
            }
            try {
                Optional<Utilisateur> existant = utilisateurDAO.findResponsableActifByFermeId(idFerme);
                if (existant.isPresent() && !existant.get().getIdUtilisateur().equals(idUtilisateurActuel)) {
                    throw new BusinessException("Cette ferme possède déjà un Responsable principal actif.");
                }
            } catch (SQLException e) {
                throw new DatabaseException("Erreur lors de la vérification du Responsable de la ferme.", e);
            }
            return idFerme;
        }
        return null;
    }

    private void verifierUniciteIdentifiant(String identifiant) {
        try {
            if (utilisateurDAO.findByIdentifiant(identifiant).isPresent()) {
                throw new BusinessException("Cet identifiant est déjà utilisé.");
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la vérification de l'identifiant.", e);
        }
    }

    private Utilisateur chargerUtilisateur(Long idUtilisateur) {
        if (idUtilisateur == null || idUtilisateur <= 0) {
            throw new BusinessException("Identifiant utilisateur invalide.");
        }
        try {
            return utilisateurDAO.findById(idUtilisateur)
                    .orElseThrow(() -> new BusinessException("Compte utilisateur introuvable."));
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors du chargement du compte utilisateur.", e);
        }
    }

    private static <T> T requireNonNull(T val, String name) {
        if (val == null) {
            throw new IllegalArgumentException(name + " obligatoire.");
        }
        return val;
    }
}
