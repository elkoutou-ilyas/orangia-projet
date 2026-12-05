package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Presence;
import com.orangia.model.Salaire;
import com.orangia.model.TarifOuvrier;
import com.orangia.validation.SalaireValidator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class SalaireService {

    private final SalaireDAO salaireDAO;
    private final PresenceDAO presenceDAO;
    private final TarifOuvrierDAO tarifDAO;
    private final AffectationOuvrierDAO affectationDAO;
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
        this.salaireDAO = Objects.requireNonNull(salaireDAO);
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
        this.tarifDAO = Objects.requireNonNull(tarifDAO);
        this.affectationDAO = affectationDAO;
        this.validator = validator != null ? validator : new SalaireValidator();
    }

    public Salaire calculerSalairePeriode(Long idOuvrier, LocalDate dateDebut, LocalDate dateFin) {
        validator.validateCalculationInput(idOuvrier, dateDebut, dateFin);

        TarifOuvrier tarif = tarifDAO.findApplicableTarif(idOuvrier, dateFin)
                .orElseThrow(() -> new BusinessException("Aucun tarif applicable trouvé pour l'ouvrier " + idOuvrier));

        List<Presence> presences = presenceDAO.findByOuvrierId(idOuvrier).stream()
                .filter(p -> p.getDatePresence() != null
                        && !p.getDatePresence().isBefore(dateDebut)
                        && !p.getDatePresence().isAfter(dateFin))
                .toList();

        BigDecimal joursTravailles = BigDecimal.ZERO;
        for (Presence p : presences) {
            String statut = p.getStatutPresence() != null ? p.getStatutPresence().trim().toUpperCase() : "";
            switch (statut) {
                case "PRESENT", "RETARD" -> joursTravailles = joursTravailles.add(BigDecimal.ONE);
                case "ABSENT" -> {
                    if (p.isAbsenceJustifiee() && p.isJustificationAcceptee()) {
                        joursTravailles = joursTravailles.add(BigDecimal.ONE);
                    }
                }
                case "CONGE" -> {
                    // Les jours de congé et de repos ne sont pas des jours travaillés.
                }
                case "PARTIEL" -> throw new BusinessException(
                        "Le taux de rémunération des présences PARTIEL n'est défini par aucune règle du schéma : "
                                + "décision métier requise avant de calculer le salaire.");
                default -> {
                    // Statut absent ou inconnu : non comptabilisé, comme une journée non travaillée.
                }
            }
        }

        BigDecimal montantUnitaire = tarif.getMontant() != null ? tarif.getMontant() : BigDecimal.ZERO;
        BigDecimal montantBase = montantUnitaire.multiply(joursTravailles).setScale(2, RoundingMode.HALF_UP);
        BigDecimal montantPrime = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal montantTotal = montantBase.add(montantPrime);

        Salaire salaire = new Salaire();
        salaire.setIdOuvrier(idOuvrier);
        salaire.setIdFerme(resoudreIdFerme(idOuvrier, dateDebut, dateFin));
        salaire.setIdTarif(tarif.getIdTarif());
        salaire.setPeriodeDebut(dateDebut);
        salaire.setPeriodeFin(dateFin);
        salaire.setMontantBase(montantBase);
        salaire.setMontantPrime(montantPrime);
        salaire.setMontantTotal(montantTotal);
        salaire.setStatut("CALCULE");

        validator.validateSalaire(salaire);
        return salaireDAO.save(salaire);
    }

    public List<Salaire> listerParOuvrier(Long idOuvrier) {
        return salaireDAO.findByOuvrierId(idOuvrier);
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