package com.orangia.service;

import com.orangia.dao.interfaces.PaiementSalaireDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.model.PaiementSalaire;
import com.orangia.model.Role;
import com.orangia.model.Salaire;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class RapportRHService {

    private final SalaireDAO salaireDAO;
    private final PaiementSalaireDAO paiementSalaireDAO;

    public RapportRHService(SalaireDAO salaireDAO, PaiementSalaireDAO paiementSalaireDAO) {
        this.salaireDAO = Objects.requireNonNull(salaireDAO, "SalaireDAO est obligatoire.");
        this.paiementSalaireDAO = Objects.requireNonNull(paiementSalaireDAO, "PaiementSalaireDAO est obligatoire.");
    }

    public List<Salaire> genererRapportSalairesPeriode(LocalDate dateDebut, LocalDate dateFin, Role role) {
        requireRHOrAdmin(role);
        validatePeriode(dateDebut, dateFin);
        return salaireDAO.findByPeriod(dateDebut, dateFin);
    }

    public List<PaiementSalaire> genererRapportPaiementsPeriode(LocalDate dateDebut, LocalDate dateFin, Role role) {
        requireRHOrAdmin(role);
        validatePeriode(dateDebut, dateFin);
        return paiementSalaireDAO.findByPeriod(dateDebut, dateFin);
    }

    public Map<Long, BigDecimal> genererCoutsSalariauxAgregesParFerme(LocalDate dateDebut, LocalDate dateFin, Role role) {
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        if (role != Role.COMPTABLE && role != Role.RH && role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé : consultation des coûts salariaux non autorisée pour ce rôle.");
        }
        validatePeriode(dateDebut, dateFin);
        return salaireDAO.findCoutAgregeParPeriode(dateDebut, dateFin);
    }

    private void validatePeriode(LocalDate dateDebut, LocalDate dateFin) {
        Objects.requireNonNull(dateDebut, "La date de début est obligatoire.");
        Objects.requireNonNull(dateFin, "La date de fin est obligatoire.");
        if (dateFin.isBefore(dateDebut)) {
            throw new IllegalArgumentException("La date de fin ne peut pas être antérieure à la date de début.");
        }
    }

    private void requireRHOrAdmin(Role role) {
        if (role != Role.RH && role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé : rapport individuel RH réservé à RH ou ADMINISTRATEUR.");
        }
    }
}