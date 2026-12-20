package com.orangia.service;

import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.dao.interfaces.OuvrierDAO;
import com.orangia.dao.interfaces.TarifOuvrierDAO;
import com.orangia.exception.BusinessException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.AffectationOuvrier;
import com.orangia.model.Ouvrier;
import com.orangia.model.Role;
import com.orangia.model.TarifOuvrier;
import com.orangia.model.Utilisateur;
import com.orangia.validation.OuvrierValidator;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class OuvrierService {

    private final OuvrierDAO ouvrierDAO;
    private final AffectationOuvrierDAO affectationDAO;
    private final TarifOuvrierDAO tarifDAO;
    private final OuvrierValidator validator;

    public OuvrierService(
            OuvrierDAO ouvrierDAO,
            AffectationOuvrierDAO affectationDAO,
            TarifOuvrierDAO tarifDAO,
            OuvrierValidator validator
    ) {
        this.ouvrierDAO = Objects.requireNonNull(ouvrierDAO);
        this.affectationDAO = Objects.requireNonNull(affectationDAO);
        this.tarifDAO = Objects.requireNonNull(tarifDAO);
        this.validator = validator != null ? validator : new OuvrierValidator();
    }

    public Ouvrier creerOuvrier(Ouvrier ouvrier) {
        validator.validateForCreate(ouvrier);
        if (ouvrierDAO.findByCode(ouvrier.getCodeOuvrier()).isPresent()) {
            throw new BusinessException("Un ouvrier avec le code '" + ouvrier.getCodeOuvrier() + "' existe déjà.");
        }
        if (ouvrier.getStatut() == null || ouvrier.getStatut().isBlank()) {
            ouvrier.setStatut("ACTIF");
        }
        Ouvrier saved = ouvrierDAO.save(ouvrier);
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
        return saved;
    }

    public void modifierOuvrier(Ouvrier ouvrier) {
        validator.validateForUpdate(ouvrier);
        ouvrierDAO.findById(ouvrier.getIdOuvrier())
                .orElseThrow(() -> new BusinessException("Ouvrier introuvable avec l'id : " + ouvrier.getIdOuvrier()));
        ouvrierDAO.update(ouvrier);
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    public void changerStatut(Long idOuvrier, String nouveauStatut) {
        validator.validateStatut(nouveauStatut);
        ouvrierDAO.findById(idOuvrier)
                .orElseThrow(() -> new BusinessException("Ouvrier introuvable avec l'id : " + idOuvrier));
        ouvrierDAO.updateStatut(idOuvrier, nouveauStatut.trim().toUpperCase());
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    public AffectationOuvrier affecterFerme(Long idOuvrier, Long idFerme, LocalDate dateDebut, String motif, Long creePar) {
        if (idOuvrier == null || idFerme == null || dateDebut == null) {
            throw new BusinessException("L'ouvrier, la ferme et la date de début sont obligatoires.");
        }
        ouvrierDAO.findById(idOuvrier)
                .orElseThrow(() -> new BusinessException("Ouvrier introuvable avec l'id : " + idOuvrier));

        affectationDAO.findActiveByOuvrierAndDate(idOuvrier, dateDebut).ifPresent(active -> {
            active.setDateFin(dateDebut.minusDays(1));
            affectationDAO.update(active);
        });

        AffectationOuvrier affectation = new AffectationOuvrier();
        affectation.setIdOuvrier(idOuvrier);
        affectation.setIdFerme(idFerme);
        affectation.setDateDebut(dateDebut);
        affectation.setMotif(motif);
        affectation.setCreePar(creePar);
        return affectationDAO.save(affectation);
    }

    public TarifOuvrier definirTarif(TarifOuvrier tarif) {
        Objects.requireNonNull(tarif, "Le tarif ne peut pas être nul.");
        if (tarif.getIdOuvrier() == null || tarif.getDateDebut() == null) {
            throw new BusinessException("L'ouvrier et la date de début du tarif sont obligatoires.");
        }
        if (tarif.getMontant() == null || tarif.getMontant().signum() <= 0) {
            throw new BusinessException("Le montant du tarif doit être strictement positif.");
        }
        return tarifDAO.save(tarif);
    }

    public Optional<Ouvrier> trouverParId(Long idOuvrier) {
        return ouvrierDAO.findById(idOuvrier);
    }

    public List<Ouvrier> listerTous() {
        return ouvrierDAO.findAll();
    }

    public List<Ouvrier> listerParFerme(Long idFerme) {
        return ouvrierDAO.findByFermeId(idFerme);
    }

    public List<Ouvrier> listerAffectesActifsParFermeEtDate(Utilisateur acteur, LocalDate date) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE || acteur.getIdFerme() == null) {
            throw new AuthorizationException("Seul un Responsable affecté à une ferme peut consulter ses ouvriers.");
        }
        Long idFerme = acteur.getIdFerme();
        if (date == null) {
            throw new BusinessException("La ferme et la date sont obligatoires pour consulter les ouvriers affectés.");
        }
        return ouvrierDAO.findByFermeId(idFerme).stream()
                .filter(ouvrier -> "ACTIF".equalsIgnoreCase(ouvrier.getStatut()))
                .filter(ouvrier -> affectationDAO.findActiveByOuvrierAndDate(ouvrier.getIdOuvrier(), date)
                        .filter(affectation -> idFerme.equals(affectation.getIdFerme())).isPresent())
                .distinct()
                .toList();
    }
}
