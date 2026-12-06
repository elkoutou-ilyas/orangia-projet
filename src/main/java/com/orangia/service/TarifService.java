package com.orangia.service;

import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.model.Role;
import com.orangia.model.TarifOuvrier;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class TarifService {

    private static final Set<String> MODES_VALIDES = Set.of("HORAIRE", "JOURNALIER", "MENSUEL");

    private final TarifOuvrierDAO tarifDAO;

    public TarifService(TarifOuvrierDAO tarifDAO) {
        this.tarifDAO = Objects.requireNonNull(tarifDAO, "TarifOuvrierDAO est obligatoire.");
    }

    public TarifOuvrier creerTarif(TarifOuvrier tarif, Role role) {
        requireRH(role);
        validateTarif(tarif);

        Optional<TarifOuvrier> tarifExistant = tarifDAO.findApplicableTarif(tarif.getIdOuvrier(), tarif.getDateDebut());
        if (tarifExistant.isPresent()) {
            TarifOuvrier precedent = tarifExistant.get();
            if (!precedent.getDateDebut().isAfter(tarif.getDateDebut())) {
                LocalDate nouvelleFin = tarif.getDateDebut().minusDays(1);
                if (!nouvelleFin.isBefore(precedent.getDateDebut())) {
                    precedent.setDateFin(nouvelleFin);
                    tarifDAO.update(precedent);
                }
            }
        }

        return tarifDAO.save(tarif);
    }

    public Optional<TarifOuvrier> consulterTarifApplicable(Long idOuvrier, LocalDate date, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idOuvrier, "L'identifiant de l'ouvrier est obligatoire.");
        Objects.requireNonNull(date, "La date est obligatoire.");
        return tarifDAO.findApplicableTarif(idOuvrier, date);
    }

    public List<TarifOuvrier> consulterHistoriqueTarifs(Long idOuvrier, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idOuvrier, "L'identifiant de l'ouvrier est obligatoire.");
        return tarifDAO.findByOuvrierId(idOuvrier);
    }

    private void validateTarif(TarifOuvrier tarif) {
        Objects.requireNonNull(tarif, "Le tarif ne peut pas être nul.");
        Objects.requireNonNull(tarif.getIdOuvrier(), "L'identifiant de l'ouvrier est obligatoire.");
        Objects.requireNonNull(tarif.getDateDebut(), "La date de début du tarif est obligatoire.");

        if (tarif.getModeRemuneration() == null || !MODES_VALIDES.contains(tarif.getModeRemuneration())) {
            throw new IllegalArgumentException("Mode de rémunération invalide : " + tarif.getModeRemuneration());
        }
        if (tarif.getMontant() == null || tarif.getMontant().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Le montant du tarif ne peut pas être négatif.");
        }
        if (tarif.getDateFin() != null && tarif.getDateFin().isBefore(tarif.getDateDebut())) {
            throw new IllegalArgumentException("La date de fin ne peut pas être antérieure à la date de début.");
        }
    }

    private void requireRH(Role role) {
        if (role != Role.RH) {
            throw new SecurityException("Accès refusé : opération réservée à l'Agent RH.");
        }
    }

    private void requireRHOrAdmin(Role role) {
        if (role != Role.RH && role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé : consultation réservée à RH ou ADMINISTRATEUR.");
        }
    }
}