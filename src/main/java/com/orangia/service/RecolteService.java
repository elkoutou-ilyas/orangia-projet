package com.orangia.service;

import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Parcelle;
import com.orangia.model.Recolte;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Règles métier de gestion des récoltes. */
public class RecolteService {
    private static final String ENREGISTREE = "ENREGISTREE";
    private static final String ANNULEE = "ANNULEE";

    private final RecolteDAO recolteDAO;
    private final ParcelleDAO parcelleDAO;

    public RecolteService(RecolteDAO recolteDAO, ParcelleDAO parcelleDAO) {
        this.recolteDAO = Objects.requireNonNull(recolteDAO, "recolteDAO obligatoire");
        this.parcelleDAO = Objects.requireNonNull(parcelleDAO, "parcelleDAO obligatoire");
    }

    public Recolte creer(Recolte recolte, Utilisateur acteur) {
        verifierActeur(acteur);
        verifierResponsable(acteur);
        validerDonnees(recolte);
        Parcelle parcelle = chargerParcelle(recolte.getParcelle().getIdParcelle());
        verifierAccesFerme(acteur, parcelle.getIdFerme());
        if (!"ACTIVE".equalsIgnoreCase(parcelle.getStatut())) {
            throw new BusinessException("La parcelle n'est pas active.");
        }
        recolte.setParcelle(parcelle);
        recolte.setUtilisateurCreateur(acteur);
        recolte.setStatut(ENREGISTREE);
        recolte.setMotifAnnulation(null);
        return recolteDAO.save(recolte);
    }

    public void modifier(Recolte recolte, Utilisateur acteur) {
        verifierActeur(acteur);
        verifierResponsable(acteur);
        validerDonnees(recolte);
        if (recolte.getIdRecolte() == null) {
            throw new BusinessException("Identifiant de récolte obligatoire.");
        }
        Recolte existante = trouverParId(recolte.getIdRecolte());
        verifierStatutModifiable(existante);
        Parcelle parcelle = chargerParcelle(recolte.getParcelle().getIdParcelle());
        verifierAccesFerme(acteur, parcelle.getIdFerme());
        if (!Objects.equals(existante.getParcelle().getIdParcelle(), parcelle.getIdParcelle())) {
            throw new BusinessException("Le déplacement d'une récolte vers une autre parcelle n'est pas autorisé.");
        }
        recolte.setStatut(existante.getStatut());
        recolte.setUtilisateurCreateur(existante.getUtilisateurCreateur());
        recolte.setReference(existante.getReference());
        recolteDAO.update(recolte);
    }

    public void annuler(Long idRecolte, String motif, Utilisateur acteur) {
        verifierActeur(acteur);
        verifierResponsable(acteur);
        if (motif == null || motif.isBlank()) {
            throw new BusinessException("Le motif d'annulation est obligatoire.");
        }
        Recolte recolte = trouverParId(idRecolte);
        verifierAccesFerme(acteur, recolte.getParcelle().getIdFerme());
        verifierStatutModifiable(recolte);
        recolteDAO.cancel(idRecolte, motif.trim(), acteur.getIdUtilisateur());
    }

    public Recolte trouverParId(Long id) {
        if (id == null)
            throw new BusinessException("Identifiant de récolte obligatoire.");
        return recolteDAO.findById(id)
                .orElseThrow(() -> new BusinessException("Récolte introuvable : " + id));
    }

    public List<Recolte> listerParFerme(Long idFerme, Utilisateur acteur) {
        verifierActeur(acteur);
        verifierAccesFerme(acteur, idFerme);
        return recolteDAO.findByFermeId(idFerme);
    }

    public List<Recolte> listerParParcelle(Long idParcelle, Utilisateur acteur) {
        verifierActeur(acteur);
        Parcelle parcelle = chargerParcelle(idParcelle);
        verifierAccesFerme(acteur, parcelle.getIdFerme());
        return recolteDAO.findByParcelleId(idParcelle);
    }

    public List<Recolte> listerParPeriode(LocalDate debut, LocalDate fin, Utilisateur acteur) {
        verifierActeur(acteur);
        if (debut == null || fin == null || fin.isBefore(debut)) {
            throw new BusinessException("Période de recherche invalide.");
        }
        List<Recolte> resultat = recolteDAO.findByPeriod(debut, fin);
        if (acteur.getRole() == Role.RESPONSABLE) {
            resultat.removeIf(r -> !Objects.equals(acteur.getIdFerme(), r.getParcelle().getIdFerme()));
        } else if (acteur.getRole() != Role.ADMINISTRATEUR && acteur.getRole() != Role.RH
                && acteur.getRole() != Role.COMPTABLE) {
            throw new AuthorizationException("Accès non autorisé aux récoltes.");
        }
        return resultat;
    }

    public List<Recolte> listerToutes(Utilisateur acteur) {
        verifierActeur(acteur);
        List<Recolte> resultat = recolteDAO.findAll();
        if (acteur.getRole() == Role.RESPONSABLE) {
            resultat.removeIf(r -> !Objects.equals(acteur.getIdFerme(), r.getParcelle().getIdFerme()));
        } else if (acteur.getRole() != Role.ADMINISTRATEUR && acteur.getRole() != Role.RH
                && acteur.getRole() != Role.COMPTABLE) {
            throw new AuthorizationException("Accès non autorisé aux récoltes.");
        }
        return resultat;
    }

    private void validerDonnees(Recolte r) {
        if (r == null || r.getParcelle() == null || r.getParcelle().getIdParcelle() == null
                || r.getDateRecolte() == null || r.getQuantiteKg() == null
                || r.getQuantiteKg().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Parcelle, date et quantité positive sont obligatoires.");
        }
        if (r.getDateRecolte().isAfter(LocalDate.now())) {
            throw new BusinessException("La date de récolte ne peut pas être dans le futur.");
        }
    }

    private Parcelle chargerParcelle(Long id) {
        return parcelleDAO.findById(id)
                .orElseThrow(() -> new BusinessException("Parcelle introuvable : " + id));
    }

    private void verifierStatutModifiable(Recolte r) {
        if (!ENREGISTREE.equalsIgnoreCase(r.getStatut())) {
            throw new BusinessException("Seule une récolte enregistrée peut être modifiée ou annulée.");
        }
    }

    private void verifierResponsable(Utilisateur u) {
        if (u.getRole() != Role.RESPONSABLE && u.getRole() != Role.ADMINISTRATEUR) {
            throw new AuthorizationException(
                    "Seul le Responsable de ferme ou l'Administrateur peut gérer les récoltes.");
        }
        if (u.getRole() == Role.RESPONSABLE && u.getIdFerme() == null) {
            throw new AuthorizationException("Aucune ferme n'est affectée à ce Responsable.");
        }
    }

    private void verifierAccesFerme(Utilisateur u, Long idFerme) {
        if (u.getRole() == Role.RESPONSABLE && !Objects.equals(u.getIdFerme(), idFerme)) {
            throw new AuthorizationException("Accès limité à votre propre ferme.");
        }
    }

    private void verifierActeur(Utilisateur u) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() == null
                || !"ACTIF".equalsIgnoreCase(u.getStatut())) {
            throw new AuthorizationException("Utilisateur absent ou compte inactif.");
        }
    }
}
