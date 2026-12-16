package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Role;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class AffectationService {

    private final AffectationOuvrierDAO affectationDAO;

    public AffectationService(AffectationOuvrierDAO affectationDAO) {
        this.affectationDAO = Objects.requireNonNull(affectationDAO, "AffectationOuvrierDAO est obligatoire.");
    }

    public AffectationOuvrier affecterOuvrier(AffectationOuvrier affectation, Role role) {
        requireRH(role);
        Objects.requireNonNull(affectation, "L'affectation ne peut pas être nulle.");
        Objects.requireNonNull(affectation.getIdOuvrier(), "L'identifiant de l'ouvrier est obligatoire.");
        Objects.requireNonNull(affectation.getIdFerme(), "L'identifiant de la ferme est obligatoire.");
        Objects.requireNonNull(affectation.getDateDebut(), "La date de début est obligatoire.");

        if (affectation.getDateFin() != null && affectation.getDateFin().isBefore(affectation.getDateDebut())) {
            throw new IllegalArgumentException("La date de fin ne peut pas être antérieure à la date de début.");
        }

        Optional<AffectationOuvrier> activeExistante =
                affectationDAO.findActiveByOuvrierAndDate(affectation.getIdOuvrier(), affectation.getDateDebut());
        if (activeExistante.isPresent()) {
            throw new IllegalStateException("L'ouvrier possède déjà une affectation active à cette date.");
        }

        return affectationDAO.save(affectation);
    }

    public AffectationOuvrier transfererOuvrier(
            Long idOuvrier,
            Long idNouvelleFerme,
            LocalDate dateTransfert,
            String motif,
            Long creePar,
            Role role
    ) {
        requireRH(role);
        Objects.requireNonNull(idOuvrier, "L'identifiant de l'ouvrier est obligatoire.");
        Objects.requireNonNull(idNouvelleFerme, "L'identifiant de la nouvelle ferme est obligatoire.");
        Objects.requireNonNull(dateTransfert, "La date de transfert est obligatoire.");

        Optional<AffectationOuvrier> affectationCouranteOpt =
                affectationDAO.findActiveByOuvrierAndDate(idOuvrier, dateTransfert);

        if (affectationCouranteOpt.isPresent()) {
            AffectationOuvrier courante = affectationCouranteOpt.get();
            if (Objects.equals(courante.getIdFerme(), idNouvelleFerme)) {
                throw new IllegalStateException("L'ouvrier est déjà affecté à cette ferme.");
            }
            if (dateTransfert.isBefore(courante.getDateDebut())) {
                throw new IllegalArgumentException("La date de transfert ne peut pas être antérieure au début de l'affectation.");
            }
            courante.setDateFin(dateTransfert.minusDays(1));
            affectationDAO.update(courante);
        }

        AffectationOuvrier nouvelleAffectation = new AffectationOuvrier();
        nouvelleAffectation.setIdOuvrier(idOuvrier);
        nouvelleAffectation.setIdFerme(idNouvelleFerme);
        nouvelleAffectation.setDateDebut(dateTransfert);
        nouvelleAffectation.setDateFin(null);
        nouvelleAffectation.setMotif(motif != null && !motif.isBlank() ? motif.trim() : "Transfert d'ouvrier");
        nouvelleAffectation.setCreePar(creePar);

        return affectationDAO.save(nouvelleAffectation);
    }

    public Optional<AffectationOuvrier> consulterAffectationActive(Long idOuvrier, LocalDate date, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idOuvrier, "L'identifiant de l'ouvrier est obligatoire.");
        Objects.requireNonNull(date, "La date de consultation est obligatoire.");
        return affectationDAO.findActiveByOuvrierAndDate(idOuvrier, date);
    }
    public List<AffectationOuvrier> consulterHistoriqueOuvrier(Long idOuvrier, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idOuvrier, "L'identifiant de l'ouvrier est obligatoire.");
        return affectationDAO.findByOuvrierId(idOuvrier);
    }

    public List<AffectationOuvrier> consulterAffectationsParFerme(Long idFerme, Role role, Long idFermeUtilisateur) {
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        Objects.requireNonNull(idFerme, "L'identifiant de la ferme est obligatoire.");

        if (role == Role.RESPONSABLE) {
            if (idFermeUtilisateur == null || !Objects.equals(idFerme, idFermeUtilisateur)) {
                throw new SecurityException("Accès refusé : le Responsable ne peut consulter que les affectations de sa ferme.");
            }
        } else if (role != Role.RH && role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé pour ce rôle.");
        }
        return affectationDAO.findByFermeId(idFerme);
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