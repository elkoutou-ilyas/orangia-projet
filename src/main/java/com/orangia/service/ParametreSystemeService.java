package com.orangia.service;

import com.orangia.dao.interfaces.ParametreSystemeDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.ParametreSysteme;
import com.orangia.model.Utilisateur;
import com.orangia.security.AuthorizationService;
import com.orangia.security.RoleAccess.Permission;
import com.orangia.security.SessionManager.UserSession;
import com.orangia.validation.InputValidator;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestion typée et auditée des paramètres système ORANGIA.
 *
 * <p>Les lectures typées sont accessibles aux Services authentifiés (notamment RH pour le calcul
 * des présences et salaires). Les modifications sont strictement réservées à l'Administrateur.</p>
 *
 * <p>Note sur l'historique RH : la modification des horaires ne réécrit jamais les colonnes
 * {@code heure_debut_appliquee} et {@code heure_fin_appliquee} des anciennes présences ;
 * les Services RH doivent capturer un instantané via {@link #getParametresTravailSnapshot()}
 * au moment de la création/traitement des présences.</p>
 */
public class ParametreSystemeService {

    public static final String CLE_HEURE_DEBUT = "HEURE_DEBUT_TRAVAIL";
    public static final String CLE_HEURE_FIN = "HEURE_FIN_TRAVAIL";
    public static final String CLE_JOURS_REPOS = "JOURS_REPOS";
    public static final String CLE_PRIME_CABRAN = "PRIME_CABRAN";
    public static final String CLE_ABSENCES_MAX_PRIME_CABRAN = "NOMBRE_ABSENCES_MAX_PRIME_CABRAN";
    public static final String CLE_TAUX_HORAIRE = "TAUX_HORAIRE";
    public static final String CLE_TAUX_JOURNALIER = "TAUX_JOURNALIER";
    public static final String CLE_HEURES_TRAVAIL_JOUR = "HEURES_TRAVAIL_JOUR";

    public static final LocalTime DEFAULT_HEURE_DEBUT = LocalTime.of(7, 30);
    public static final LocalTime DEFAULT_HEURE_FIN = LocalTime.of(14, 30);
    public static final Set<DayOfWeek> DEFAULT_JOURS_REPOS =
            Collections.unmodifiableSet(EnumSet.of(DayOfWeek.SUNDAY));
    public static final BigDecimal DEFAULT_PRIME_CABRAN = new BigDecimal("800");
    public static final int DEFAULT_ABSENCES_MAX_CABRAN = 2;
    public static final BigDecimal DEFAULT_TAUX_HORAIRE = new BigDecimal("13");
    public static final BigDecimal DEFAULT_TAUX_JOURNALIER = new BigDecimal("120");
    public static final BigDecimal DEFAULT_HEURES_TRAVAIL_JOUR = new BigDecimal("7");

    private static final DateTimeFormatter HEURE_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final ParametreSystemeDAO parametreDAO;
    private final AuthorizationService authorizationService;
    private final JournalActionService journalActionService;
    private final TransactionManager transactionManager;

    /**
     * Instantané immuable destiné aux Services RH lors du traitement des présences et salaires.
     */
    public record ParametresTravailSnapshot(
            LocalTime heureDebutTravail,
            LocalTime heureFinTravail,
            Set<DayOfWeek> joursRepos,
            BigDecimal primeCabran,
            int nombreAbsencesMaxPrimeCabran,
            BigDecimal tauxHoraire,
            BigDecimal tauxJournalier,
            BigDecimal heuresTravailJour
    ) {
        public ParametresTravailSnapshot {
            joursRepos = joursRepos == null
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(EnumSet.copyOf(joursRepos));
            tauxHoraire = tauxHoraire == null ? DEFAULT_TAUX_HORAIRE : tauxHoraire;
            tauxJournalier = tauxJournalier == null ? DEFAULT_TAUX_JOURNALIER : tauxJournalier;
            heuresTravailJour = heuresTravailJour == null ? DEFAULT_HEURES_TRAVAIL_JOUR : heuresTravailJour;
        }

        public ParametresTravailSnapshot(
                LocalTime heureDebutTravail,
                LocalTime heureFinTravail,
                Set<DayOfWeek> joursRepos,
                BigDecimal primeCabran,
                int nombreAbsencesMaxPrimeCabran
        ) {
            this(heureDebutTravail, heureFinTravail, joursRepos, primeCabran,
                    nombreAbsencesMaxPrimeCabran, DEFAULT_TAUX_HORAIRE, DEFAULT_TAUX_JOURNALIER,
                    DEFAULT_HEURES_TRAVAIL_JOUR);
        }
    }

    public ParametreSystemeService(
            ParametreSystemeDAO parametreDAO,
            AuthorizationService authorizationService,
            JournalActionService journalActionService,
            TransactionManager transactionManager
    ) {
        if (parametreDAO == null) {
            throw new IllegalArgumentException("ParametreSystemeDAO obligatoire.");
        }
        if (authorizationService == null) {
            throw new IllegalArgumentException("AuthorizationService obligatoire.");
        }
        if (journalActionService == null) {
            throw new IllegalArgumentException("JournalActionService obligatoire.");
        }
        if (transactionManager == null) {
            throw new IllegalArgumentException("TransactionManager obligatoire.");
        }
        this.parametreDAO = parametreDAO;
        this.authorizationService = authorizationService;
        this.journalActionService = journalActionService;
        this.transactionManager = transactionManager;
    }

    public LocalTime getHeureDebutTravail() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_HEURE_DEBUT)
                .map(p -> parseTimeAsBusiness(p.getValeur(), CLE_HEURE_DEBUT))
                .orElse(DEFAULT_HEURE_DEBUT);
    }

    public LocalTime getHeureFinTravail() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_HEURE_FIN)
                .map(p -> parseTimeAsBusiness(p.getValeur(), CLE_HEURE_FIN))
                .orElse(DEFAULT_HEURE_FIN);
    }

    private LocalTime parseTimeAsBusiness(String valeur, String cle) {
        try {
            return InputValidator.parseTime(valeur, cle);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage(), e);
        }
    }

    public Set<DayOfWeek> getJoursRepos() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_JOURS_REPOS)
                .map(p -> parseJoursRepos(p.getValeur()))
                .orElse(DEFAULT_JOURS_REPOS);
    }

    public BigDecimal getPrimeCabran() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_PRIME_CABRAN)
                .map(p -> parseBigDecimal(p.getValeur(), CLE_PRIME_CABRAN))
                .orElse(DEFAULT_PRIME_CABRAN);
    }

    public int getNombreAbsencesMaxPrimeCabran() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_ABSENCES_MAX_PRIME_CABRAN)
                .map(p -> parseNonNegativeInt(p.getValeur(), CLE_ABSENCES_MAX_PRIME_CABRAN))
                .orElse(DEFAULT_ABSENCES_MAX_CABRAN);
    }

    public BigDecimal getTauxHoraire() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_TAUX_HORAIRE)
                .map(p -> parseBigDecimal(p.getValeur(), CLE_TAUX_HORAIRE))
                .orElse(DEFAULT_TAUX_HORAIRE);
    }

    public BigDecimal getTauxJournalier() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_TAUX_JOURNALIER)
                .map(p -> parseBigDecimal(p.getValeur(), CLE_TAUX_JOURNALIER))
                .orElse(DEFAULT_TAUX_JOURNALIER);
    }

    public BigDecimal getHeuresTravailJour() {
        authorizationService.requireAuthenticated();
        return findByName(CLE_HEURES_TRAVAIL_JOUR)
                .map(p -> parseBigDecimal(p.getValeur(), CLE_HEURES_TRAVAIL_JOUR))
                .orElse(DEFAULT_HEURES_TRAVAIL_JOUR);
    }

    public ParametresTravailSnapshot getParametresTravailSnapshot() {
        authorizationService.requireAuthenticated();
        return new ParametresTravailSnapshot(
                getHeureDebutTravail(),
                getHeureFinTravail(),
                getJoursRepos(),
                getPrimeCabran(),
                getNombreAbsencesMaxPrimeCabran(),
                getTauxHoraire(),
                getTauxJournalier(),
                getHeuresTravailJour()
        );
    }

    public List<ParametreSysteme> listerTous() {
        authorizationService.requirePermission(Permission.PARAMETRES_GERER);
        try {
            return Collections.unmodifiableList(parametreDAO.findAll());
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture des paramètres système.", e);
        }
    }

    /**
     * Met à jour les horaires généraux de travail (heure de début < heure de fin).
     */
    public void updateHorairesTravail(LocalTime debut, LocalTime fin) {
        UserSession admin = authorizationService.requirePermission(Permission.PARAMETRES_GERER);
        if (debut == null || fin == null) {
            throw new BusinessException("Les heures de début et de fin sont obligatoires.");
        }
        if (!debut.isBefore(fin)) {
            throw new BusinessException(
                    "L'heure de début (" + debut + ") doit être strictement antérieure à l'heure de fin (" + fin + ").");
        }

        String debutStr = debut.format(HEURE_FORMATTER);
        String finStr = fin.format(HEURE_FORMATTER);
        OffsetDateTime now = OffsetDateTime.now();

        transactionManager.executeInTransactionVoid(conn -> {
            upsertAndAudit(CLE_HEURE_DEBUT, debutStr,
                    "Heure officielle de début de travail", admin, now, conn);
            upsertAndAudit(CLE_HEURE_FIN, finStr,
                    "Heure officielle de fin de travail", admin, now, conn);
        });
    }

    /**
     * Met à jour les jours de repos configurables (représentation ISO 1..7 séparée par virgules).
     */
    public void updateJoursRepos(Set<DayOfWeek> joursRepos) {
        UserSession admin = authorizationService.requirePermission(Permission.PARAMETRES_GERER);
        if (joursRepos == null || joursRepos.isEmpty()) {
            throw new BusinessException("Au moins un jour de repos doit être configuré.");
        }

        String serialized = joursRepos.stream()
                .map(DayOfWeek::getValue)
                .sorted()
                .distinct()
                .map(String::valueOf)
                .collect(Collectors.joining(","));

        OffsetDateTime now = OffsetDateTime.now();
        transactionManager.executeInTransactionVoid(conn -> upsertAndAudit(
                CLE_JOURS_REPOS,
                serialized,
                "Jours de repos hebdomadaires (ISO 1=Lundi..7=Dimanche)",
                admin,
                now,
                conn
        ));
    }

    /**
     * Met à jour le montant et le seuil d'absences injustifiées de la prime Cabran.
     */
    public void updatePrimeCabran(BigDecimal montant, int maxAbsencesInjustifiees) {
        UserSession admin = authorizationService.requirePermission(Permission.PARAMETRES_GERER);
        try {
            InputValidator.requireNonNegativeAmount(montant, "montant de la prime Cabran");
            InputValidator.requireNonNegativeInt(maxAbsencesInjustifiees, "seuil d'absences injustifiées");
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage(), e);
        }

        OffsetDateTime now = OffsetDateTime.now();
        transactionManager.executeInTransactionVoid(conn -> {
            upsertAndAudit(CLE_PRIME_CABRAN, montant.stripTrailingZeros().toPlainString(),
                    "Prime mensuelle Cabran (DH)", admin, now, conn);
            upsertAndAudit(CLE_ABSENCES_MAX_PRIME_CABRAN, String.valueOf(maxAbsencesInjustifiees),
                    "Nombre max absences injustifiées pour conserver prime", admin, now, conn);
        });
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    /**
     * Met à jour le taux horaire (DH/h), le taux journalier par défaut (DH/jour)
     * et le nombre d'heures de travail requises par jour.
     */
    public void updateTauxRemuneration(BigDecimal tauxHoraire, BigDecimal tauxJournalier, BigDecimal heuresJour) {
        UserSession admin = authorizationService.requirePermission(Permission.PARAMETRES_GERER);
        if (tauxHoraire == null || tauxHoraire.signum() <= 0) {
            throw new BusinessException("Le taux horaire doit être strictement positif (ex. 13 DH/h).");
        }
        if (tauxJournalier == null || tauxJournalier.signum() <= 0) {
            throw new BusinessException("Le taux journalier doit être strictement positif.");
        }
        if (heuresJour == null || heuresJour.signum() <= 0 || heuresJour.compareTo(new BigDecimal("24")) > 0) {
            throw new BusinessException("Le nombre d'heures par jour doit être compris entre 0 et 24.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        transactionManager.executeInTransactionVoid(conn -> {
            upsertAndAudit(CLE_TAUX_HORAIRE, tauxHoraire.stripTrailingZeros().toPlainString(),
                    "Taux horaire standard appliqué aux ouvriers horaires (DH/h)", admin, now, conn);
            upsertAndAudit(CLE_TAUX_JOURNALIER, tauxJournalier.stripTrailingZeros().toPlainString(),
                    "Taux journalier par défaut pour les ouvriers journaliers (DH/jour)", admin, now, conn);
            upsertAndAudit(CLE_HEURES_TRAVAIL_JOUR, heuresJour.stripTrailingZeros().toPlainString(),
                    "Nombre d'heures de travail requises par journée normale", admin, now, conn);
        });
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    public void updateTauxHoraire(BigDecimal tauxHoraire) {
        UserSession admin = authorizationService.requirePermission(Permission.PARAMETRES_GERER);
        if (tauxHoraire == null || tauxHoraire.signum() <= 0) {
            throw new BusinessException("Le taux horaire doit être strictement positif (ex. 13 DH/h).");
        }
        OffsetDateTime now = OffsetDateTime.now();
        transactionManager.executeInTransactionVoid(conn ->
                upsertAndAudit(CLE_TAUX_HORAIRE, tauxHoraire.stripTrailingZeros().toPlainString(),
                        "Taux horaire standard appliqué aux ouvriers horaires (DH/h)", admin, now, conn));
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    private void upsertAndAudit(
            String cle,
            String nouvelleValeur,
            String defaultDescription,
            UserSession admin,
            OffsetDateTime now,
            Connection conn
    ) throws SQLException {
        Optional<ParametreSysteme> existantOpt = parametreDAO.findByName(cle);
        Utilisateur modificateur = new Utilisateur();
        modificateur.setIdUtilisateur(admin.idUtilisateur());

        String ancienneValeur = existantOpt.map(ParametreSysteme::getValeur).orElse(null);

        ParametreSysteme param;
        if (existantOpt.isPresent()) {
            param = existantOpt.get();
            param.setValeur(nouvelleValeur);
            param.setModifiePar(modificateur);
            param.setDateModification(now);
            parametreDAO.update(param, conn);
        } else {
            param = new ParametreSysteme(null, cle, nouvelleValeur, defaultDescription, modificateur, now);
            param = parametreDAO.save(param, conn);
        }

        journalActionService.logAction(
                admin.idUtilisateur(),
                null,
                "MODIFICATION_PARAMETRE",
                "PARAMETRES",
                "PARAMETRE_SYSTEME",
                param.getIdParametre(),
                "Modification du paramètre " + cle,
                Map.of("cle", cle, "valeur", ancienneValeur != null ? ancienneValeur : ""),
                Map.of("cle", cle, "valeur", nouvelleValeur),
                JournalActionService.RESULTAT_SUCCES,
                null,
                conn
        );
    }

    private Optional<ParametreSysteme> findByName(String cle) {
        try {
            return parametreDAO.findByName(cle);
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture du paramètre " + cle, e);
        }
    }

    private static Set<DayOfWeek> parseJoursRepos(String raw) {
        if (InputValidator.isBlank(raw)) {
            return DEFAULT_JOURS_REPOS;
        }
        EnumSet<DayOfWeek> set = EnumSet.noneOf(DayOfWeek.class);
        for (String token : raw.split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                int iso = Integer.parseInt(trimmed);
                set.add(DayOfWeek.of(iso));
            } catch (RuntimeException e) {
                throw new BusinessException("Valeur de jour de repos invalide : " + trimmed);
            }
        }
        if (set.isEmpty()) {
            return DEFAULT_JOURS_REPOS;
        }
        return Collections.unmodifiableSet(set);
    }

    private static BigDecimal parseBigDecimal(String raw, String label) {
        try {
            BigDecimal val = new BigDecimal(InputValidator.requireNonBlank(raw, label));
            return InputValidator.requireNonNegativeAmount(val, label);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Valeur numérique invalide pour " + label + ".", e);
        }
    }

    private static int parseNonNegativeInt(String raw, String label) {
        try {
            int val = Integer.parseInt(InputValidator.requireNonBlank(raw, label));
            return InputValidator.requireNonNegativeInt(val, label);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Valeur entière invalide pour " + label + ".", e);
        }
    }
}
