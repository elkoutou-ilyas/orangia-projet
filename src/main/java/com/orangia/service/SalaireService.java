package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.OuvrierDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Ouvrier;
import com.orangia.model.Presence;
import com.orangia.model.Salaire;
import com.orangia.model.TarifOuvrier;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;
import com.orangia.validation.SalaireValidator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

public class SalaireService {

    private final SalaireDAO salaireDAO;
    private final PresenceDAO presenceDAO;
    private final TarifOuvrierDAO tarifDAO;
    private final AffectationOuvrierDAO affectationDAO;
    private final OuvrierDAO ouvrierDAO;
    private final Supplier<ParametresTravailSnapshot> parametresSupplier;
    private final SalaireValidator validator;

    /**
     * Construit le service sans source d'affectation. Conservé pour compatibilité
     * de signature ; le calcul d'un salaire exige toutefois un
     * {@link AffectationOuvrierDAO} afin de renseigner {@code id_ferme}.
     */
    public SalaireService(
            SalaireDAO salaireDAO,
            PresenceDAO presenceDAO,
            TarifOuvrierDAO tarifDAO,
            SalaireValidator validator
    ) {
        this(salaireDAO, presenceDAO, tarifDAO, null, validator);
    }

    public SalaireService(
            SalaireDAO salaireDAO,
            PresenceDAO presenceDAO,
            TarifOuvrierDAO tarifDAO,
            AffectationOuvrierDAO affectationDAO,
            SalaireValidator validator
    ) {
        this(salaireDAO, presenceDAO, tarifDAO, affectationDAO, null, null, validator);
    }

    public SalaireService(
            SalaireDAO salaireDAO,
            PresenceDAO presenceDAO,
            TarifOuvrierDAO tarifDAO,
            AffectationOuvrierDAO affectationDAO,
            OuvrierDAO ouvrierDAO,
            Supplier<ParametresTravailSnapshot> parametresSupplier,
            SalaireValidator validator
    ) {
        this.salaireDAO = Objects.requireNonNull(salaireDAO);
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
        this.tarifDAO = Objects.requireNonNull(tarifDAO);
        this.affectationDAO = affectationDAO;
        this.ouvrierDAO = ouvrierDAO;
        this.parametresSupplier = parametresSupplier != null ? parametresSupplier : SalaireService::defaultParametres;
        this.validator = validator != null ? validator : new SalaireValidator();
    }

    private static ParametresTravailSnapshot defaultParametres() {
        return new ParametresTravailSnapshot(
                ParametreSystemeService.DEFAULT_HEURE_DEBUT,
                ParametreSystemeService.DEFAULT_HEURE_FIN,
                ParametreSystemeService.DEFAULT_JOURS_REPOS,
                ParametreSystemeService.DEFAULT_PRIME_CABRAN,
                ParametreSystemeService.DEFAULT_ABSENCES_MAX_CABRAN
        );
    }

    public Salaire calculerSalairePeriode(Long idOuvrier, LocalDate dateDebut, LocalDate dateFin) {
        validator.validateCalculationInput(idOuvrier, dateDebut, dateFin);
        List<TarifOuvrier> tarifs = tarifDAO.findByOuvrierId(idOuvrier).stream()
                .filter(t -> t.getDateDebut() != null && t.getMontant() != null)
                .sorted(java.util.Comparator.comparing(TarifOuvrier::getDateDebut))
                .toList();
        if (tarifs.isEmpty()) {
            throw new BusinessException("Aucun tarif historique trouvé pour l'ouvrier " + idOuvrier);
        }

        List<Presence> toutesPresencesValidees = presenceDAO.findValidatedByOuvrierId(idOuvrier);
        List<Presence> presences = toutesPresencesValidees.stream()
                .filter(p -> p.getDatePresence() != null
                        && !p.getDatePresence().isBefore(dateDebut)
                        && !p.getDatePresence().isAfter(dateFin))
                .toList();

        ParametresTravailSnapshot params = parametresSupplier.get();
        Set<DayOfWeek> joursRepos = params != null && params.joursRepos() != null
                ? params.joursRepos()
                : ParametreSystemeService.DEFAULT_JOURS_REPOS;

        Map<Long, TarifOuvrier> tarifsUtilises = new LinkedHashMap<>();
        BigDecimal montantBase = BigDecimal.ZERO;
        String mode = null;
        for (Presence p : presences) {
            String statut = p.getStatutPresence() != null ? p.getStatutPresence().trim().toUpperCase() : "";
            switch (statut) {
                case "PRESENT", "RETARD", "PARTIEL" -> {
                    TarifOuvrier tarifJour = trouverTarifApplicable(tarifs, p.getDatePresence(), idOuvrier);
                    String modeJour = normaliserMode(tarifJour);
                    mode = verifierModeCoherent(mode, modeJour);
                    if ("PARTIEL".equals(statut) && "JOURNALIER".equals(modeJour)) {
                        throw new BusinessException("La rémunération d'une journée PARTIELLE au tarif journalier "
                                + "n'est pas définie dans le cahier RH. Aucun salaire n'a été généré.");
                    }
                    if ("JOURNALIER".equals(modeJour) && !"PARTIEL".equals(statut)) {
                        montantBase = montantBase.add(tarifJour.getMontant());
                    } else if ("HORAIRE".equals(modeJour)) {
                        montantBase = montantBase.add(tarifJour.getMontant()
                                .multiply(calculerHeuresValidees(p, "PARTIEL".equals(statut))));
                    } else if (!"MENSUEL".equals(modeJour)) {
                        throw new BusinessException("Mode de rémunération inconnu : " + modeJour);
                    }
                    enregistrerTarifUtilise(tarifsUtilises, tarifJour);
                }
                case "ABSENT", "CONGE" -> { /* aucun jour payé au tarif journalier/horaire */ }
                default -> {
                    // Statut absent ou inconnu : non comptabilisé, comme une journée non travaillée.
                }
            }
        }

        if (mode == null) {
            TarifOuvrier tarifPeriode = trouverTarifApplicable(tarifs, dateFin, idOuvrier);
            mode = normaliserMode(tarifPeriode);
            enregistrerTarifUtilise(tarifsUtilises, tarifPeriode);
        }
        if ("MENSUEL".equals(mode)) {
            TreeMap<YearMonth, TarifOuvrier> tarifsMensuels = new TreeMap<>();
            for (YearMonth mois = YearMonth.from(dateDebut); !mois.isAfter(YearMonth.from(dateFin)); mois = mois.plusMonths(1)) {
                LocalDate debutMoisDansPeriode = mois.atDay(1).isBefore(dateDebut) ? dateDebut : mois.atDay(1);
                LocalDate finMoisDansPeriode = mois.atEndOfMonth().isAfter(dateFin) ? dateFin : mois.atEndOfMonth();
                TarifOuvrier tarifMois = trouverTarifApplicable(tarifs, debutMoisDansPeriode, idOuvrier);
                if (!"MENSUEL".equals(normaliserMode(tarifMois))) {
                    throw new BusinessException("Le mode de rémunération change pendant la période. "
                            + "La règle de transition n'est pas définie ; salaire non généré.");
                }
                boolean changementInterneAuMois = tarifs.stream()
                        .anyMatch(t -> t.getDateDebut().isAfter(debutMoisDansPeriode)
                                && !t.getDateDebut().isAfter(finMoisDansPeriode));
                if (changementInterneAuMois) {
                    throw new BusinessException("Un tarif mensuel change au cours du mois " + mois + ". "
                            + "Le cahier RH ne définit pas de prorata de changement de tarif ; salaire non généré.");
                }
                tarifsMensuels.put(mois, tarifMois);
                enregistrerTarifUtilise(tarifsUtilises, tarifMois);
            }
            YearMonth moisDebut = YearMonth.from(dateDebut);
            boolean premiereQuinzaine = dateDebut.equals(moisDebut.atDay(1))
                    && dateFin.equals(moisDebut.atDay(15));
            boolean deuxiemeQuinzaine = dateDebut.equals(moisDebut.atDay(16))
                    && dateFin.equals(moisDebut.atEndOfMonth());
            boolean quinzaine = premiereQuinzaine || deuxiemeQuinzaine;
            BigDecimal coefficient = quinzaine ? new BigDecimal("0.5") : BigDecimal.ONE;
            montantBase = tarifsMensuels.values().stream()
                    .map(t -> t.getMontant().multiply(coefficient))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        Map<YearMonth, Long> absencesInjustifieesParMois = compterAbsencesInjustifieesParMois(
                toutesPresencesValidees, dateDebut, dateFin, joursRepos);
        BigDecimal montantPrime = calculerPrime(idOuvrier, absencesInjustifieesParMois, params);
        montantBase = montantBase.setScale(2, RoundingMode.HALF_UP);
        BigDecimal montantTotal = montantBase.add(montantPrime);

        Salaire salaire = new Salaire();
        salaire.setIdOuvrier(idOuvrier);
        salaire.setIdFerme(resoudreIdFerme(idOuvrier, dateDebut, dateFin));
        salaire.setIdTarif(tarifsUtilises.values().stream()
                .max(java.util.Comparator.comparing(TarifOuvrier::getDateDebut))
                .map(TarifOuvrier::getIdTarif).orElseThrow());
        salaire.setPeriodeDebut(dateDebut);
        salaire.setPeriodeFin(dateFin);
        salaire.setMontantBase(montantBase);
        salaire.setMontantPrime(montantPrime);
        salaire.setMontantTotal(montantTotal);
        salaire.setDetailCalcul(creerInstantaneCalcul(mode, tarifsUtilises, montantBase, montantPrime));
        salaire.setStatut("CALCULE");

        validator.validateSalaire(salaire);
        return salaireDAO.save(salaire);
    }

    private BigDecimal calculerHeuresValidees(Presence presence, boolean exigePointageReel) {
        LocalTime debut = exigePointageReel ? presence.getHeureArrivee()
                : presence.getHeureArrivee() != null ? presence.getHeureArrivee() : presence.getHeureDebutAppliquee();
        LocalTime fin = exigePointageReel ? presence.getHeureDepart()
                : presence.getHeureDepart() != null ? presence.getHeureDepart() : presence.getHeureFinAppliquee();
        if (debut == null || fin == null) {
            throw new BusinessException("Les horaires appliqués manquent pour une présence validée du "
                    + presence.getDatePresence() + ". Le salaire horaire ne peut pas être calculé sans eux.");
        }
        long minutes = Duration.between(debut, fin).toMinutes();
        if (minutes <= 0) {
            throw new BusinessException("Les heures validées sont incohérentes pour la présence du "
                    + presence.getDatePresence() + ".");
        }
        return BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    /**
     * Calcule la prime applicable : seul un ouvrier de catégorie CABRAN reçoit
     * le bonus configuré, à condition que ses absences injustifiées restent
     * inférieures ou égales au seuil autorisé (ex. 2 ; perdu à partir de 3).
     * Les NAIB et ouvriers ordinaires ne perçoivent pas le bonus Cabran.
     */
    private BigDecimal calculerPrime(Long idOuvrier, Map<YearMonth, Long> absencesInjustifieesParMois,
                                     ParametresTravailSnapshot params) {
        if (ouvrierDAO == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        Ouvrier ouvrier = ouvrierDAO.findById(idOuvrier).orElse(null);
        if (ouvrier == null || !"CABRAN".equalsIgnoreCase(
                ouvrier.getCategorieOuvrier() != null ? ouvrier.getCategorieOuvrier().trim() : "")) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        int seuilMax = params != null ? params.nombreAbsencesMaxPrimeCabran() : ParametreSystemeService.DEFAULT_ABSENCES_MAX_CABRAN;
        BigDecimal primeCabran = params != null && params.primeCabran() != null
                ? params.primeCabran()
                : ParametreSystemeService.DEFAULT_PRIME_CABRAN;
        long moisEligibles = absencesInjustifieesParMois.values().stream()
                .filter(absences -> absences <= seuilMax).count();
        return primeCabran.multiply(BigDecimal.valueOf(moisEligibles)).setScale(2, RoundingMode.HALF_UP);
    }

    private Map<YearMonth, Long> compterAbsencesInjustifieesParMois(List<Presence> presences,
            LocalDate debut, LocalDate fin, Set<DayOfWeek> joursRepos) {
        Map<YearMonth, Long> result = new LinkedHashMap<>();
        for (YearMonth mois = YearMonth.from(debut); !mois.isAfter(YearMonth.from(fin)); mois = mois.plusMonths(1)) {
            result.put(mois, 0L);
        }
        for (Presence p : presences) {
            LocalDate date = p.getDatePresence();
            if (date == null || date.isBefore(debut) || date.isAfter(fin)
                    || !"ABSENT".equalsIgnoreCase(p.getStatutPresence())
                    || p.isAbsenceJustifiee() && p.isJustificationAcceptee()
                    || joursRepos.contains(date.getDayOfWeek())) continue;
            result.computeIfPresent(YearMonth.from(date), (mois, compte) -> compte + 1);
        }
        return result;
    }

    private TarifOuvrier trouverTarifApplicable(List<TarifOuvrier> tarifs, LocalDate date, Long idOuvrier) {
        return tarifs.stream()
                .filter(t -> !t.getDateDebut().isAfter(date)
                        && (t.getDateFin() == null || !t.getDateFin().isBefore(date)))
                .max(java.util.Comparator.comparing(TarifOuvrier::getDateDebut))
                .orElseThrow(() -> new BusinessException("Aucun tarif applicable trouvé pour l'ouvrier "
                        + idOuvrier + " le " + date + "."));
    }

    private String normaliserMode(TarifOuvrier tarif) {
        return tarif.getModeRemuneration() == null ? "" : tarif.getModeRemuneration().trim().toUpperCase();
    }

    private String verifierModeCoherent(String modeActuel, String modeNouveau) {
        if (modeActuel != null && !modeActuel.equals(modeNouveau)) {
            throw new BusinessException("Le mode de rémunération change pendant la période. "
                    + "La règle de transition n'est pas définie ; salaire non généré.");
        }
        return modeNouveau;
    }

    private void enregistrerTarifUtilise(Map<Long, TarifOuvrier> tarifsUtilises, TarifOuvrier tarif) {
        if (tarif.getIdTarif() != null) tarifsUtilises.put(tarif.getIdTarif(), tarif);
    }

    private String creerInstantaneCalcul(String mode, Map<Long, TarifOuvrier> tarifs,
                                        BigDecimal base, BigDecimal prime) {
        String detailTarifs = tarifs.values().stream().map(t -> "{\"id\":" + t.getIdTarif()
                + ",\"mode\":\"" + t.getModeRemuneration() + "\",\"montant\":"
                + t.getMontant().toPlainString() + ",\"dateDebut\":\"" + t.getDateDebut()
                + "\",\"dateFin\":" + (t.getDateFin() == null ? "null" : "\"" + t.getDateFin() + "\"") + "}")
                .collect(java.util.stream.Collectors.joining(","));
        return "{\"mode\":\"" + mode + "\",\"tarifs\":[" + detailTarifs
                + "],\"montantBase\":" + base.toPlainString()
                + ",\"montantPrime\":" + prime.toPlainString() + "}";
    }

    public List<Salaire> listerParOuvrier(Long idOuvrier) {
        return salaireDAO.findByOuvrierId(idOuvrier);
    }

    public List<Salaire> listerParFerme(Long idFerme) {
        return salaireDAO.findByFermeId(idFerme);
    }

    public BigDecimal heuresValideesPeriode(Long idOuvrier, LocalDate dateDebut, LocalDate dateFin) {
        validator.validateCalculationInput(idOuvrier, dateDebut, dateFin);
        return presenceDAO.findValidatedByOuvrierId(idOuvrier).stream()
                .filter(p -> p.getDatePresence() != null && !p.getDatePresence().isBefore(dateDebut)
                        && !p.getDatePresence().isAfter(dateFin))
                .filter(p -> List.of("PRESENT", "RETARD", "PARTIEL").contains(
                        p.getStatutPresence() == null ? "" : p.getStatutPresence().trim().toUpperCase()))
                .map(p -> {
                    boolean partiel = "PARTIEL".equalsIgnoreCase(p.getStatutPresence());
                    LocalTime debut = partiel ? p.getHeureArrivee()
                            : p.getHeureArrivee() != null ? p.getHeureArrivee() : p.getHeureDebutAppliquee();
                    LocalTime fin = partiel ? p.getHeureDepart()
                            : p.getHeureDepart() != null ? p.getHeureDepart() : p.getHeureFinAppliquee();
                    if (debut == null || fin == null || !fin.isAfter(debut)) return BigDecimal.ZERO;
                    return BigDecimal.valueOf(Duration.between(debut, fin).toMinutes())
                            .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Détermine la ferme du salaire à partir des affectations réelles de
     * l'ouvrier qui couvrent la période. La colonne {@code SALAIRE.id_ferme}
     * étant obligatoire, une période sans affectation ou couvrant plusieurs
     * fermes est signalée comme décision métier à trancher plutôt que devinée.
     */
    private Long resoudreIdFerme(Long idOuvrier, LocalDate dateDebut, LocalDate dateFin) {
        if (affectationDAO == null) {
            throw new BusinessException(
                    "Impossible de déterminer la ferme du salaire : AffectationOuvrierDAO non fourni.");
        }

        Set<Long> fermes = new LinkedHashSet<>();
        List<AffectationOuvrier> affectations = affectationDAO.findByOuvrierId(idOuvrier);
        for (AffectationOuvrier affectation : affectations) {
            if (affectation.getIdFerme() == null || affectation.getDateDebut() == null) {
                continue;
            }
            boolean commenceAvantFin = !affectation.getDateDebut().isAfter(dateFin);
            boolean finitApresDebut = affectation.getDateFin() == null
                    || !affectation.getDateFin().isBefore(dateDebut);
            if (commenceAvantFin && finitApresDebut) {
                fermes.add(affectation.getIdFerme());
            }
        }

        if (fermes.isEmpty()) {
            throw new BusinessException(
                    "Aucune affectation de l'ouvrier " + idOuvrier + " ne couvre la période "
                            + dateDebut + " - " + dateFin + " : impossible de renseigner la ferme du salaire.");
        }
        if (fermes.size() > 1) {
            throw new BusinessException(
                    "Plusieurs fermes " + fermes + " couvrent la période " + dateDebut + " - " + dateFin
                            + " pour l'ouvrier " + idOuvrier
                            + " : décision métier requise pour choisir la ferme du salaire.");
        }
        return fermes.iterator().next();
    }
}
