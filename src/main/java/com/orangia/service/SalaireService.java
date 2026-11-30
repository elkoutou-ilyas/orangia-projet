package com.orangia.service;

import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.Presence;
import com.orangia.model.Salaire;
import com.orangia.model.TarifOuvrier;
import com.orangia.validation.SalaireValidator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public class SalaireService {

    private final SalaireDAO salaireDAO;
    private final PresenceDAO presenceDAO;
    private final TarifOuvrierDAO tarifDAO;
    private final SalaireValidator validator;

    public SalaireService(
            SalaireDAO salaireDAO,
            PresenceDAO presenceDAO,
            TarifOuvrierDAO tarifDAO,
            SalaireValidator validator
    ) {
        this.salaireDAO = Objects.requireNonNull(salaireDAO);
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
        this.tarifDAO = Objects.requireNonNull(tarifDAO);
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
            if ("PRESENT".equals(statut) || "RETARD".equals(statut)) {
                joursTravailles = joursTravailles.add(BigDecimal.ONE);
            } else if ("DEMI_JOURNEE".equals(statut)) {
                joursTravailles = joursTravailles.add(new BigDecimal("0.5"));
            } else if ("ABSENT".equals(statut) && p.isAbsenceJustifiee() && p.isJustificationAcceptee()) {
                joursTravailles = joursTravailles.add(BigDecimal.ONE);
            }
        }

        BigDecimal montantUnitaire = tarif.getMontant() != null ? tarif.getMontant() : BigDecimal.ZERO;
        BigDecimal montantBase = montantUnitaire.multiply(joursTravailles).setScale(2, RoundingMode.HALF_UP);
        BigDecimal montantPrime = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal montantTotal = montantBase.add(montantPrime);

        Salaire salaire = new Salaire();
        salaire.setIdOuvrier(idOuvrier);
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
}