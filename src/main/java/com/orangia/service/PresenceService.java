package com.orangia.service;

import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.dao.interfaces.AffectationOuvrierDAO;
import com.orangia.database.TransactionManager;
import com.orangia.exception.BusinessException;
import com.orangia.model.FichePresence;
import com.orangia.model.Presence;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.exception.AuthorizationException;
import com.orangia.validation.PresenceValidator;
import com.orangia.service.ParametreSystemeService.ParametresTravailSnapshot;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.function.Supplier;

public class PresenceService {

    private final PresenceDAO presenceDAO;
    private final FichePresenceDAO fichePresenceDAO;
    private final PresenceValidator validator;
    private final Supplier<ParametresTravailSnapshot> parametresSupplier;
    private final AffectationOuvrierDAO affectationDAO;
    private final TransactionManager transactionManager;
    private final JournalActionService journalActionService;

    public PresenceService(
            PresenceDAO presenceDAO,
            FichePresenceDAO fichePresenceDAO,
            PresenceValidator validator
    ) {
        this(presenceDAO, fichePresenceDAO, validator, null);
    }

    public PresenceService(
            PresenceDAO presenceDAO,
            FichePresenceDAO fichePresenceDAO,
            PresenceValidator validator,
            Supplier<ParametresTravailSnapshot> parametresSupplier
    ) {
        this(presenceDAO, fichePresenceDAO, validator, parametresSupplier, null);
    }

    public PresenceService(PresenceDAO presenceDAO, FichePresenceDAO fichePresenceDAO,
                           PresenceValidator validator, Supplier<ParametresTravailSnapshot> parametresSupplier,
                           AffectationOuvrierDAO affectationDAO) {
        this(presenceDAO, fichePresenceDAO, validator, parametresSupplier, affectationDAO, null, null);
    }

    public PresenceService(PresenceDAO presenceDAO, FichePresenceDAO fichePresenceDAO,
                           PresenceValidator validator, Supplier<ParametresTravailSnapshot> parametresSupplier,
                           AffectationOuvrierDAO affectationDAO, TransactionManager transactionManager,
                           JournalActionService journalActionService) {
        this.presenceDAO = Objects.requireNonNull(presenceDAO);
        this.fichePresenceDAO = Objects.requireNonNull(fichePresenceDAO);
        this.validator = validator != null ? validator : new PresenceValidator();
        this.parametresSupplier = parametresSupplier != null
                ? parametresSupplier : PresenceService::defaultParametres;
        this.affectationDAO = affectationDAO;
        this.transactionManager = transactionManager;
        this.journalActionService = journalActionService;
    }

    public Presence enregistrerPresence(Presence presence) {
        validator.validatePresence(presence);

        FichePresence fiche = fichePresenceDAO.findById(presence.getIdFiche())
                .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + presence.getIdFiche()));

        verifierFicheModifiable(fiche);

        Optional<Presence> existante = presenceDAO.findByOuvrierAndDate(
                presence.getIdOuvrier(),
                presence.getDatePresence()
        );
        if (existante.isPresent()) {
            Presence ancienne = existante.get();
            presence.setIdPresence(ancienne.getIdPresence());
            presence.setHeureDebutAppliquee(ancienne.getHeureDebutAppliquee());
            presence.setHeureFinAppliquee(ancienne.getHeureFinAppliquee());
            presenceDAO.update(presence);
            return presence;
        }

        appliquerHorairesCourants(presence);
        Presence saved = presenceDAO.save(presence);
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
        return saved;
    }

    public Presence enregistrerPresence(Presence presence, Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE || acteur.getIdFerme() == null)
            throw new AuthorizationException("Seul un Responsable affecté à une ferme peut saisir les présences.");
        FichePresence fiche = presence == null || presence.getIdFiche() == null ? null
                : fichePresenceDAO.findById(presence.getIdFiche()).orElse(null);
        if (fiche == null || !acteur.getIdFerme().equals(fiche.getIdFerme()))
            throw new AuthorizationException("La fiche ne relève pas de la ferme assignée au Responsable.");
        if (!Objects.equals(fiche.getDateFiche(), presence.getDatePresence()))
            throw new BusinessException("La date de présence doit correspondre à la fiche sélectionnée.");
        if (affectationDAO != null && (presence.getIdOuvrier() == null
                || affectationDAO.findActiveByOuvrierAndDate(presence.getIdOuvrier(), fiche.getDateFiche())
                .filter(affectation -> acteur.getIdFerme().equals(affectation.getIdFerme())).isEmpty()))
            throw new AuthorizationException("L'ouvrier n'est pas affecté à la ferme du Responsable à cette date.");
        return enregistrerPresence(presence);
    }

    public void enregistrerPresencesFiche(List<Presence> lignes, Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RESPONSABLE || acteur.getIdFerme() == null)
            throw new AuthorizationException("Seul un Responsable affecté à une ferme peut saisir les présences.");
        if (transactionManager == null || journalActionService == null || affectationDAO == null)
            throw new IllegalStateException("La saisie transactionnelle des présences n'est pas configurée.");
        if (lignes == null || lignes.isEmpty()) throw new BusinessException("La fiche ne contient aucun ouvrier.");
        Long idFiche = lignes.get(0).getIdFiche();
        LocalDate date = lignes.get(0).getDatePresence();
        if (idFiche == null || date == null) throw new BusinessException("La fiche et la date sont obligatoires.");
        Set<Long> ouvriersVus = new java.util.HashSet<>();
        for (Presence presence : lignes) {
            validator.validatePresence(presence);
            if (!Objects.equals(idFiche, presence.getIdFiche()) || !Objects.equals(date, presence.getDatePresence()))
                throw new BusinessException("Toutes les présences doivent appartenir à la même fiche et à la même date.");
            if (!ouvriersVus.add(presence.getIdOuvrier())) throw new BusinessException("Un ouvrier apparaît plusieurs fois dans la fiche.");
            String statut = presence.getStatutPresence().toUpperCase(java.util.Locale.ROOT);
            if (!Set.of("PRESENT", "ABSENT").contains(statut))
                throw new BusinessException("La fiche du Responsable accepte uniquement Présent ou Absent.");
            if ("ABSENT".equals(statut)) verifierAbsenceJourOuvre(date);
            if (affectationDAO.findActiveByOuvrierAndDate(presence.getIdOuvrier(), date)
                    .filter(affectation -> acteur.getIdFerme().equals(affectation.getIdFerme())).isEmpty())
                throw new AuthorizationException("Un ouvrier n'est pas affecté à votre ferme à cette date.");
        }
        FichePresence ficheVue = fichePresenceDAO.findById(idFiche)
                .orElseThrow(() -> new BusinessException("Fiche de présence introuvable."));
        if (!acteur.getIdFerme().equals(ficheVue.getIdFerme()) || !date.equals(ficheVue.getDateFiche()))
            throw new AuthorizationException("La fiche ne correspond pas à votre ferme et à la date sélectionnée.");

        ParametresTravailSnapshot horaires = parametresSupplier.get();
        BigDecimal heuresJour = resoudreHeuresRequises(horaires);
        transactionManager.executeInTransactionVoid(connection -> {
            FichePresence fiche = fichePresenceDAO.findByIdForUpdate(idFiche, connection)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable."));
            if (!acteur.getIdFerme().equals(fiche.getIdFerme()) || !date.equals(fiche.getDateFiche()))
                throw new AuthorizationException("La fiche ne relève pas de votre ferme.");
            verifierFicheModifiable(fiche);
            for (Presence presence : lignes) {
                normaliserHorairesSaisie(presence, horaires, heuresJour);
                Optional<Presence> ancienne = presenceDAO.findByOuvrierAndDateForUpdate(
                        presence.getIdOuvrier(), date, connection);
                if (ancienne.isPresent()) {
                    Presence existante = ancienne.get();
                    if (!Objects.equals(existante.getIdFiche(), idFiche))
                        throw new BusinessException("Une présence existe déjà pour cet ouvrier et cette date dans une autre fiche.");
                    presence.setIdPresence(existante.getIdPresence());
                    if (presence.getHeureDebutAppliquee() == null) {
                        presence.setHeureDebutAppliquee(existante.getHeureDebutAppliquee());
                    }
                    if (presence.getHeureFinAppliquee() == null) {
                        presence.setHeureFinAppliquee(existante.getHeureFinAppliquee());
                    }
                    presence.setAbsenceJustifiee(existante.isAbsenceJustifiee());
                    presence.setJustificationAcceptee(existante.isJustificationAcceptee());
                    if (presence.getObservation() == null) {
                        presence.setObservation(existante.getObservation());
                    }
                    presenceDAO.update(presence, connection);
                    journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                            "PRESENCE_MODIFIEE", "RESPONSABLE", "PRESENCE", presence.getIdPresence(),
                            "Présence enregistrée depuis la fiche journalière du Responsable.",
                            Map.of("statut", Objects.toString(existante.getStatutPresence(), ""),
                                    "heures", Objects.toString(existante.getHeuresTravaillees(), ""),
                                    "arrivee", Objects.toString(existante.getHeureArrivee(), ""),
                                    "depart", Objects.toString(existante.getHeureDepart(), "")),
                            Map.of("statut", presence.getStatutPresence(),
                                    "heures", Objects.toString(presence.getHeuresTravaillees(), ""),
                                    "arrivee", Objects.toString(presence.getHeureArrivee(), ""),
                                    "depart", Objects.toString(presence.getHeureDepart(), "")),
                            JournalActionService.RESULTAT_SUCCES, null, connection);
                } else {
                    Presence enregistree = presenceDAO.save(presence, connection);
                    journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                            "PRESENCE_CREEE", "RESPONSABLE", "PRESENCE", enregistree.getIdPresence(),
                            "Présence enregistrée depuis la fiche journalière du Responsable.", null,
                            Map.of("statut", enregistree.getStatutPresence(),
                                    "heures", Objects.toString(enregistree.getHeuresTravaillees(), "")),
                            JournalActionService.RESULTAT_SUCCES, null, connection);
                }
            }
        });
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    /**
     * Permet à l'Agent RH d'enregistrer ou d'ajuster les présences et le nombre d'heures
     * travaillées sur une fiche (y compris une fiche transmise par le Responsable).
     */
    public void enregistrerPointageRH(Long idFiche, List<Presence> lignes, Utilisateur acteur) {
        if (acteur == null || acteur.getRole() != Role.RH) {
            throw new AuthorizationException("Seul un Agent RH peut modifier le pointage RH.");
        }
        if (idFiche == null || idFiche <= 0) {
            throw new BusinessException("La fiche de présence est obligatoire.");
        }
        if (lignes == null || lignes.isEmpty()) {
            throw new BusinessException("Aucune ligne de présence à enregistrer.");
        }
        for (Presence p : lignes) {
            if (p.getIdFiche() == null) {
                p.setIdFiche(idFiche);
            }
            validator.validatePresence(p);
            if (!Objects.equals(idFiche, p.getIdFiche())) {
                throw new BusinessException("Toutes les lignes doivent appartenir à la fiche sélectionnée.");
            }
        }
        ParametresTravailSnapshot horaires = parametresSupplier.get();
        BigDecimal heuresJour = resoudreHeuresRequises(horaires);

        if (transactionManager != null) {
            transactionManager.executeInTransactionVoid(connection -> {
                FichePresence fiche = fichePresenceDAO.findByIdForUpdate(idFiche, connection)
                        .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
                for (Presence p : lignes) {
                    normaliserHorairesSaisie(p, horaires, heuresJour);
                    Optional<Presence> ancienne = presenceDAO.findByOuvrierAndDateForUpdate(
                            p.getIdOuvrier(), p.getDatePresence(), connection);
                    if (ancienne.isPresent()) {
                        Presence ex = ancienne.get();
                        p.setIdPresence(ex.getIdPresence());
                        p.setAbsenceJustifiee(ex.isAbsenceJustifiee());
                        p.setJustificationAcceptee(ex.isJustificationAcceptee());
                        if (p.getObservation() == null) {
                            p.setObservation(ex.getObservation());
                        }
                        presenceDAO.update(p, connection);
                        if (journalActionService != null) {
                            journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                                    "POINTAGE_RH_MODIFIE", "RH", "PRESENCE", p.getIdPresence(),
                                    "Ajustement du pointage/heures par RH.",
                                    Map.of("statut", Objects.toString(ex.getStatutPresence(), ""),
                                            "heures", Objects.toString(ex.getHeuresTravaillees(), "")),
                                    Map.of("statut", p.getStatutPresence(),
                                            "heures", Objects.toString(p.getHeuresTravaillees(), "")),
                                    JournalActionService.RESULTAT_SUCCES, null, connection);
                        }
                    } else {
                        Presence saved = presenceDAO.save(p, connection);
                        if (journalActionService != null) {
                            journalActionService.logAction(acteur.getIdUtilisateur(), fiche.getIdFerme(),
                                    "POINTAGE_RH_CREE", "RH", "PRESENCE", saved.getIdPresence(),
                                    "Pointage enregistré par RH.",
                                    null,
                                    Map.of("statut", saved.getStatutPresence(),
                                            "heures", Objects.toString(saved.getHeuresTravaillees(), "")),
                                    JournalActionService.RESULTAT_SUCCES, null, connection);
                        }
                    }
                }
            });
        } else {
            fichePresenceDAO.findById(idFiche)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
            for (Presence p : lignes) {
                normaliserHorairesSaisie(p, horaires, heuresJour);
                Optional<Presence> ancienne = presenceDAO.findByOuvrierAndDate(p.getIdOuvrier(), p.getDatePresence());
                if (ancienne.isPresent()) {
                    p.setIdPresence(ancienne.get().getIdPresence());
                    presenceDAO.update(p);
                } else {
                    presenceDAO.save(p);
                }
            }
        }
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    public BigDecimal heuresRequisesJour() {
        return resoudreHeuresRequises(parametresSupplier.get());
    }

    private BigDecimal resoudreHeuresRequises(ParametresTravailSnapshot horaires) {
        if (horaires != null && horaires.heuresTravailJour() != null && horaires.heuresTravailJour().signum() > 0) {
            return horaires.heuresTravailJour();
        }
        return ParametreSystemeService.DEFAULT_HEURES_TRAVAIL_JOUR;
    }

    private void normaliserHorairesSaisie(Presence presence, ParametresTravailSnapshot horaires, BigDecimal heuresJour) {
        if (horaires != null) {
            if (presence.getHeureDebutAppliquee() == null) {
                presence.setHeureDebutAppliquee(horaires.heureDebutTravail());
            }
            if (presence.getHeureFinAppliquee() == null) {
                presence.setHeureFinAppliquee(horaires.heureFinTravail());
            }
        }
        String statut = presence.getStatutPresence() == null
                ? "" : presence.getStatutPresence().trim().toUpperCase(java.util.Locale.ROOT);
        if ("ABSENT".equals(statut) || "CONGE".equals(statut)) {
            presence.setHeuresTravaillees(BigDecimal.ZERO);
            presence.setHoraireComplet(false);
            presence.setHeureArrivee(null);
            presence.setHeureDepart(null);
            return;
        }
        BigDecimal heures = presence.getHeuresTravaillees();
        if (heures == null) {
            heures = heuresJour;
        }
        if (heures.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Un ouvrier présent doit avoir un nombre d'heures supérieur à 0.");
        }
        presence.setHeuresTravaillees(heures);
        presence.setHoraireComplet(heures.compareTo(heuresJour) >= 0);
        LocalTime debut = horaires != null && horaires.heureDebutTravail() != null
                ? horaires.heureDebutTravail()
                : ParametreSystemeService.DEFAULT_HEURE_DEBUT;
        if (presence.getHeureArrivee() == null) {
            presence.setHeureArrivee(debut);
        }
        if (presence.getHeureDepart() == null) {
            long minutes = Math.round(heures.doubleValue() * 60);
            LocalTime finCalculee = presence.getHeureArrivee().plusMinutes(minutes);
            if (finCalculee.isAfter(presence.getHeureArrivee())) {
                presence.setHeureDepart(finCalculee);
            }
        }
    }

    private void verifierAbsenceJourOuvre(LocalDate date) {
        ParametresTravailSnapshot parametres = parametresSupplier.get();
        if (parametres != null && parametres.joursRepos().contains(date.getDayOfWeek()))
            throw new BusinessException("Un jour de repos ne peut pas être enregistré comme une absence.");
    }

    public void modifierPresence(Presence presence) {
        validator.validatePresence(presence);
        if (presence.getIdPresence() == null) {
            throw new BusinessException("L'identifiant de présence est obligatoire pour la modification.");
        }
        Presence existante = presenceDAO.findById(presence.getIdPresence())
                .orElseThrow(() -> new BusinessException("Présence introuvable : " + presence.getIdPresence()));
        Long idFiche = presence.getIdFiche() != null ? presence.getIdFiche() : existante.getIdFiche();
        if (idFiche != null) {
            FichePresence fiche = fichePresenceDAO.findById(idFiche)
                    .orElseThrow(() -> new BusinessException("Fiche de présence introuvable : " + idFiche));
            verifierFicheModifiable(fiche);
        }
        presence.setHeureDebutAppliquee(existante.getHeureDebutAppliquee());
        presence.setHeureFinAppliquee(existante.getHeureFinAppliquee());
        presenceDAO.update(presence);
        com.orangia.util.DashboardRefreshBus.notifyDataChanged();
    }

    private void appliquerHorairesCourants(Presence presence) {
        ParametresTravailSnapshot snapshot = parametresSupplier.get();
        if (snapshot == null) {
            return;
        }
        presence.setHeureDebutAppliquee(snapshot.heureDebutTravail());
        presence.setHeureFinAppliquee(snapshot.heureFinTravail());
    }

    private static ParametresTravailSnapshot defaultParametres() {
        return new ParametresTravailSnapshot(
                ParametreSystemeService.DEFAULT_HEURE_DEBUT,
                ParametreSystemeService.DEFAULT_HEURE_FIN,
                EnumSet.of(DayOfWeek.SUNDAY),
                new BigDecimal("800"),
                2);
    }

    private void verifierFicheModifiable(FichePresence fiche) {
        String statutFiche = fiche.getStatut() != null ? fiche.getStatut().trim().toUpperCase() : "";
        if ("TRANSMISE".equals(statutFiche) || "EN_TRAITEMENT".equals(statutFiche) || "VALIDEE".equals(statutFiche)) {
            throw new BusinessException(
                    "Impossible de modifier une fiche déjà transmise ou validée. Passez par une demande de correction.");
        }
    }

    public List<Presence> listerParFiche(Long idFiche) {
        return presenceDAO.findByFicheId(idFiche);
    }

    public List<Presence> listerParOuvrier(Long idOuvrier) {
        return presenceDAO.findByOuvrierId(idOuvrier);
    }

    public List<Presence> listerParPeriode(LocalDate dateDebut, LocalDate dateFin) {
        validator.validatePeriod(dateDebut, dateFin);
        return presenceDAO.findByPeriod(dateDebut, dateFin);
    }
}
