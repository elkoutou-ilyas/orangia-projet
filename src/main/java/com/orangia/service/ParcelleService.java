package com.orangia.service;

import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.model.Ferme;
import com.orangia.model.Parcelle;
import com.orangia.model.Role;
import com.orangia.validation.ParcelleValidator;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public class ParcelleService {

    private final FermeDAO fermeDAO;
    private final ParcelleDAO parcelleDAO;

    public ParcelleService(FermeDAO fermeDAO, ParcelleDAO parcelleDAO) {
        this.fermeDAO = Objects.requireNonNull(fermeDAO, "FermeDAO est obligatoire.");
        this.parcelleDAO = Objects.requireNonNull(parcelleDAO, "ParcelleDAO est obligatoire.");
    }

    public Parcelle creerParcelle(Parcelle parcelle, Role role) {
        requireAdmin(role);
        ParcelleValidator.validateForCreate(parcelle);

        Ferme ferme = fermeDAO.findById(parcelle.getIdFerme())
                .orElseThrow(() -> new IllegalArgumentException("Ferme introuvable : " + parcelle.getIdFerme()));

        verifierCodeUniqueDansFerme(parcelle.getIdFerme(), parcelle.getCodeParcelle(), null);
        verifierSuperficieFerme(ferme, parcelle.getSuperficie(), null);

        parcelle.setCodeParcelle(parcelle.getCodeParcelle().trim());
        parcelle.setNomParcelle(parcelle.getNomParcelle().trim());
        return parcelleDAO.save(parcelle);
    }

    public void modifierParcelle(Parcelle parcelle, Role role) {
        requireAdmin(role);
        ParcelleValidator.validateForUpdate(parcelle);

        parcelleDAO.findById(parcelle.getIdParcelle())
                .orElseThrow(() -> new IllegalArgumentException("Parcelle introuvable : " + parcelle.getIdParcelle()));

        Ferme ferme = fermeDAO.findById(parcelle.getIdFerme())
                .orElseThrow(() -> new IllegalArgumentException("Ferme introuvable : " + parcelle.getIdFerme()));

        verifierCodeUniqueDansFerme(parcelle.getIdFerme(), parcelle.getCodeParcelle(), parcelle.getIdParcelle());
        verifierSuperficieFerme(ferme, parcelle.getSuperficie(), parcelle.getIdParcelle());

        parcelleDAO.update(parcelle);
    }

    public boolean desactiverParcelle(Long idParcelle, Role role) {
        requireAdmin(role);
        Objects.requireNonNull(idParcelle, "L'identifiant de la parcelle est obligatoire.");
        parcelleDAO.findById(idParcelle)
                .orElseThrow(() -> new IllegalArgumentException("Parcelle introuvable : " + idParcelle));
        return parcelleDAO.deactivate(idParcelle);
    }

    public List<Parcelle> consulterParcellesParFerme(Long idFerme, Role role, Long idFermeUtilisateur) {
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        Objects.requireNonNull(idFerme, "L'identifiant de la ferme est obligatoire.");

        if (role == Role.RESPONSABLE) {
            if (idFermeUtilisateur == null || !Objects.equals(idFerme, idFermeUtilisateur)) {
                throw new SecurityException("Accès refusé : le Responsable ne peut consulter que les parcelles de sa ferme.");
            }
        }
        return parcelleDAO.findByFermeId(idFerme);
    }

    private void verifierCodeUniqueDansFerme(Long idFerme, String codeParcelle, Long idParcelleExclue) {
        boolean existe = parcelleDAO.findByFermeId(idFerme).stream()
                .anyMatch(p -> !Objects.equals(p.getIdParcelle(), idParcelleExclue)
                        && p.getCodeParcelle() != null
                        && p.getCodeParcelle().equalsIgnoreCase(codeParcelle.trim()));
        if (existe) {
            throw new IllegalStateException("Le code de parcelle " + codeParcelle + " existe déjà dans cette ferme.");
        }
    }

    private void verifierSuperficieFerme(Ferme ferme, BigDecimal nouvelleSuperficie, Long idParcelleExclue) {
        BigDecimal sommeAutresParcelles = parcelleDAO.findByFermeId(ferme.getIdFerme()).stream()
                .filter(p -> !Objects.equals(p.getIdParcelle(), idParcelleExclue))
                .map(Parcelle::getSuperficie)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal total = sommeAutresParcelles.add(nouvelleSuperficie);
        if (ferme.getSuperficie() != null && total.compareTo(ferme.getSuperficie()) > 0) {
            throw new IllegalStateException("La somme des superficies des parcelles dépasse la superficie de la ferme.");
        }
    }

    private void requireAdmin(Role role) {
        if (role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé : opération réservée à l'ADMINISTRATEUR.");
        }
    }
}