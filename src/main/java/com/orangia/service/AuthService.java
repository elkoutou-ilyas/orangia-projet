package com.orangia.service;

import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Role;
import com.orangia.model.TentativeConnexion;
import com.orangia.model.Utilisateur;
import com.orangia.security.AdminCodeHasher;
import com.orangia.security.AuthorizationService;
import com.orangia.security.PasswordHasher;
import com.orangia.security.SessionManager;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.validation.InputValidator;
import com.orangia.validation.LoginValidator;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Service d'authentification des quatre rôles, de gestion des sessions
 * et de protection contre les tentatives répétées.
 *
 * <p>Les seuils de limitation et délais progressifs sont centralisés ici comme
 * valeurs provisoires en attente de validation définitive par le Chef de projet.</p>
 */
public class AuthService {

    public static final String MSG_IDENTIFIANTS_INCORRECTS =
            "Identifiant ou informations de connexion incorrects.";
    public static final String MSG_COMPTE_DESACTIVE =
            "Ce compte est désactivé.";
    public static final String MSG_COMPTE_SUSPENDU =
            "Ce compte est suspendu.";
    public static final String MSG_MAUVAIS_ESPACE =
            "Ce compte n'appartient pas à l'espace sélectionné.";
    public static final String MSG_TROP_DE_TENTATIVES =
            "Trop de tentatives de connexion échouées. Veuillez patienter avant de réessayer.";

    /** Valeurs provisoires centralisées (à valider par le Chef de projet). */
    public static final int PROGRESSIVE_DELAY_THRESHOLD = 3;
    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final int ATTEMPT_WINDOW_MINUTES = 15;
    public static final long BASE_DELAY_SECONDS = 2L;
    public static final long MAX_LOCKOUT_SECONDS = 300L;

    private static final String STATUT_ACTIF = "ACTIF";
    private static final String STATUT_DESACTIVE = "DESACTIVE";
    private static final String STATUT_SUSPENDU = "SUSPENDU";

    private final UtilisateurDAO utilisateurDAO;
    private final TentativeConnexionDAO tentativeConnexionDAO;
    private final PasswordHasher passwordHasher;
    private final AdminCodeHasher adminCodeHasher;
    private final SessionManager sessionManager;
    private final AuthorizationService authorizationService;
    private final JournalActionService journalActionService;
    private final TransactionManager transactionManager;
    private final Clock clock;

    public AuthService(
            UtilisateurDAO utilisateurDAO,
            TentativeConnexionDAO tentativeConnexionDAO,
            PasswordHasher passwordHasher,
            AdminCodeHasher adminCodeHasher,
            SessionManager sessionManager,
            AuthorizationService authorizationService,
            JournalActionService journalActionService,
            TransactionManager transactionManager
    ) {
        this(utilisateurDAO, tentativeConnexionDAO, passwordHasher, adminCodeHasher,
                sessionManager, authorizationService, journalActionService,
                transactionManager, Clock.systemUTC());
    }

    public AuthService(
            UtilisateurDAO utilisateurDAO,
            TentativeConnexionDAO tentativeConnexionDAO,
            PasswordHasher passwordHasher,
            AdminCodeHasher adminCodeHasher,
            SessionManager sessionManager,
            AuthorizationService authorizationService,
            JournalActionService journalActionService,
            TransactionManager transactionManager,
            Clock clock
    ) {
        this.utilisateurDAO = requireNonNull(utilisateurDAO, "UtilisateurDAO");
        this.tentativeConnexionDAO = requireNonNull(tentativeConnexionDAO, "TentativeConnexionDAO");
        this.passwordHasher = requireNonNull(passwordHasher, "PasswordHasher");
        this.adminCodeHasher = requireNonNull(adminCodeHasher, "AdminCodeHasher");
        this.sessionManager = requireNonNull(sessionManager, "SessionManager");
        this.authorizationService = requireNonNull(authorizationService, "AuthorizationService");
        this.journalActionService = requireNonNull(journalActionService, "JournalActionService");
        this.transactionManager = requireNonNull(transactionManager, "TransactionManager");
        this.clock = requireNonNull(clock, "Clock");
    }

    /**
     * Authentification classique pour Responsable, RH et Comptable.
     */
    public UserSession login(String identifiant, char[] password, Role espaceSelectionne) {
        LoginValidator.validateClassicLogin(identifiant, password);
        if (espaceSelectionne == null || espaceSelectionne == Role.ADMINISTRATEUR) {
            throw new BusinessException(
                    "L'espace Administrateur exige une authentification renforcée avec code alphanumérique.");
        }

        String idNorm = identifiant.trim();
        OffsetDateTime now = OffsetDateTime.now(clock);
        verifierLimitationTentatives(idNorm, now);

        Utilisateur utilisateur = chargerParIdentifiant(idNorm)
                .orElseThrow(() -> {
                    enregistrerEchec(null, idNorm, null, "CONNEXION_ECHOUEE",
                            "Identifiant inconnu", "IDENTIFIANT_INCONNU", now);
                    return new AuthenticationException(MSG_IDENTIFIANTS_INCORRECTS);
                });

        if (!passwordHasher.verify(password, utilisateur.getMotDePasseHash())) {
            enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, utilisateur.getIdFerme(),
                    "CONNEXION_ECHOUEE", "Mot de passe incorrect", "MOT_DE_PASSE_INCORRECT", now);
            throw new AuthenticationException(MSG_IDENTIFIANTS_INCORRECTS);
        }

        verifierStatutCompte(utilisateur, idNorm, now);

        if (utilisateur.getRole() != espaceSelectionne) {
            enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, utilisateur.getIdFerme(),
                    "ACCES_ESPACE_NON_AUTORISE",
                    "Tentative d'accès à l'espace " + espaceSelectionne + " avec rôle " + utilisateur.getRole(),
                    "MAUVAIS_ESPACE", now);
            throw new AuthenticationException(MSG_MAUVAIS_ESPACE);
        }

        if (utilisateur.getRole() == Role.RESPONSABLE && utilisateur.getIdFerme() == null) {
            enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, null,
                    "CONNEXION_ECHOUEE", "Responsable sans ferme associée", "FERME_MANQUANTE", now);
            throw new AuthenticationException("Aucune ferme active n'est associée à ce compte Responsable.");
        }

        return finaliserConnexion(utilisateur, now);
    }

    /**
     * Authentification renforcée de l'Administrateur (identifiant + mot de passe + code alphanumérique).
     */
    public UserSession loginAdmin(String identifiant, char[] password, char[] adminCode) {
        LoginValidator.validateAdminLogin(identifiant, password, adminCode);

        String idNorm = identifiant.trim();
        OffsetDateTime now = OffsetDateTime.now(clock);
        verifierLimitationTentatives(idNorm, now);

        Utilisateur utilisateur = chargerParIdentifiant(idNorm)
                .orElseThrow(() -> {
                    enregistrerEchec(null, idNorm, null, "CONNEXION_ADMIN_ECHOUEE",
                            "Identifiant inconnu sur espace Admin", "IDENTIFIANT_INCONNU", now);
                    return new AuthenticationException(MSG_IDENTIFIANTS_INCORRECTS);
                });

        if (!passwordHasher.verify(password, utilisateur.getMotDePasseHash())) {
            enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, utilisateur.getIdFerme(),
                    "CONNEXION_ADMIN_ECHOUEE", "Mot de passe Admin incorrect", "MOT_DE_PASSE_INCORRECT", now);
            throw new AuthenticationException(MSG_IDENTIFIANTS_INCORRECTS);
        }

        verifierStatutCompte(utilisateur, idNorm, now);

        if (utilisateur.getRole() != Role.ADMINISTRATEUR) {
            enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, utilisateur.getIdFerme(),
                    "ACCES_ESPACE_NON_AUTORISE",
                    "Tentative d'accès à l'espace Administrateur par rôle " + utilisateur.getRole(),
                    "MAUVAIS_ESPACE", now);
            throw new AuthenticationException(MSG_MAUVAIS_ESPACE);
        }

        String codeHash = utilisateur.getCodeAccesHash();
        if (codeHash == null || codeHash.isBlank() || !adminCodeHasher.verify(adminCode, codeHash)) {
            enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, null,
                    "CONNEXION_ADMIN_ECHOUEE",
                    "Code alphanumérique Administrateur absent ou invalide",
                    "CODE_ADMIN_INVALIDE", now);
            throw new AuthenticationException(MSG_IDENTIFIANTS_INCORRECTS);
        }

        return finaliserConnexion(utilisateur, now);
    }

    public void logout() {
        sessionManager.getCurrentSession().ifPresent(session -> {
            try {
                journalActionService.logSecurityEvent(
                        session.idUtilisateur(),
                        session.identifiant(),
                        session.idFerme(),
                        "DECONNEXION",
                        "Déconnexion de l'utilisateur",
                        JournalActionService.RESULTAT_SUCCES,
                        null
                );
            } finally {
                sessionManager.invalidate();
            }
        });
    }

    public Optional<UserSession> getSessionCourante() {
        return sessionManager.getCurrentSession();
    }

    /**
     * Débloque manuellement un identifiant bloqué suite à des tentatives répétées.
     * Opération strictement réservée à l'Administrateur et journalisée.
     */
    public void debloquerIdentifiant(String identifiant, String motif) {
        UserSession admin = authorizationService.requireAdmin();
        String idNorm = LoginValidator.validateIdentifiant(identifiant);
        String motifClean = InputValidator.requireNonBlank(motif, "motif de déblocage");
        OffsetDateTime now = OffsetDateTime.now(clock);

        transactionManager.executeInTransactionVoid(conn -> {
            tentativeConnexionDAO.recordDeblocage(idNorm, now, conn);
            journalActionService.logSecurityEvent(
                    admin.idUtilisateur(),
                    idNorm,
                    null,
                    "DEBLOCAGE_IDENTIFIANT",
                    "Déblocage administratif de l'identifiant " + idNorm,
                    JournalActionService.RESULTAT_SUCCES,
                    motifClean,
                    conn
            );
        });
    }

    private UserSession finaliserConnexion(Utilisateur utilisateur, OffsetDateTime now) {
        transactionManager.executeInTransactionVoid(conn -> {
            utilisateurDAO.updateDerniereConnexion(utilisateur.getIdUtilisateur(), now, conn);
            tentativeConnexionDAO.save(new TentativeConnexion(
                    null, utilisateur.getIdentifiant(), null, null, true, null, now), conn);
            journalActionService.logSecurityEvent(
                    utilisateur.getIdUtilisateur(),
                    utilisateur.getIdentifiant(),
                    utilisateur.getIdFerme(),
                    "CONNEXION_REUSSIE",
                    "Connexion réussie (" + utilisateur.getRole() + ")",
                    JournalActionService.RESULTAT_SUCCES,
                    null,
                    conn
            );
        });

        // La session n'est ouverte qu'après le commit des écritures obligatoires.
        return sessionManager.openSession(utilisateur, now);
    }

    private void verifierStatutCompte(Utilisateur utilisateur, String idNorm, OffsetDateTime now) {
        String statut = utilisateur.getStatut();
        if (STATUT_ACTIF.equals(statut)) {
            return;
        }
        String message = STATUT_SUSPENDU.equals(statut) ? MSG_COMPTE_SUSPENDU : MSG_COMPTE_DESACTIVE;
        enregistrerEchec(utilisateur.getIdUtilisateur(), idNorm, utilisateur.getIdFerme(),
                "CONNEXION_REFUSEE_STATUT",
                "Tentative de connexion sur compte " + statut,
                statut != null ? statut : STATUT_DESACTIVE,
                now);
        throw new AuthenticationException(message);
    }

    private void verifierLimitationTentatives(String identifiant, OffsetDateTime now) {
        List<TentativeConnexion> recentes;
        try {
            recentes = tentativeConnexionDAO.findRecentByIdentifiant(
                    identifiant, now.minusMinutes(ATTEMPT_WINDOW_MINUTES));
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la vérification des tentatives de connexion.", e);
        }

        int echecsConsecutifs = 0;
        OffsetDateTime dernierEchec = null;
        for (TentativeConnexion t : recentes) {
            if (t.isSucces()) {
                break;
            }
            if (dernierEchec == null) {
                dernierEchec = t.getDateTentative();
            }
            echecsConsecutifs++;
        }

        if (echecsConsecutifs < PROGRESSIVE_DELAY_THRESHOLD || dernierEchec == null) {
            return;
        }

        long delaiRequisSecondes;
        if (echecsConsecutifs >= MAX_FAILED_ATTEMPTS) {
            delaiRequisSecondes = MAX_LOCKOUT_SECONDS;
        } else {
            int exponent = echecsConsecutifs - PROGRESSIVE_DELAY_THRESHOLD;
            delaiRequisSecondes = Math.min(MAX_LOCKOUT_SECONDS, BASE_DELAY_SECONDS * (1L << exponent));
        }

        long ecouleSecondes = Duration.between(dernierEchec, now).getSeconds();
        if (ecouleSecondes < delaiRequisSecondes) {
            throw new AuthenticationException(MSG_TROP_DE_TENTATIVES);
        }
    }

    private Optional<Utilisateur> chargerParIdentifiant(String identifiant) {
        try {
            return utilisateurDAO.findByIdentifiant(identifiant);
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la recherche du compte utilisateur.", e);
        }
    }

    private void enregistrerEchec(
            Long idUtilisateur,
            String identifiantTente,
            Long idFerme,
            String action,
            String description,
            String motifCode,
            OffsetDateTime now
    ) {
        transactionManager.executeInTransactionVoid(conn -> {
            tentativeConnexionDAO.save(new TentativeConnexion(
                    null, identifiantTente, null, null, false, motifCode, now), conn);
            journalActionService.logSecurityEvent(
                    idUtilisateur,
                    identifiantTente,
                    idFerme,
                    action,
                    description,
                    JournalActionService.RESULTAT_ECHEC,
                    motifCode,
                    conn
            );
        });
    }

    private static <T> T requireNonNull(T val, String name) {
        if (val == null) {
            throw new IllegalArgumentException(name + " obligatoire.");
        }
        return val;
    }
}
