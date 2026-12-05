package com.orangia.validation;

import com.orangia.exception.BusinessException;
import com.orangia.model.Ouvrier;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Validation des donnees de la table OUVRIER.
 *
 * <p>Les valeurs controlees reprennent les contraintes CHECK du schema :
 * statut ACTIF/INACTIF, type de contrat JOURNALIER/TEMPORAIRE/PERMANENT et
 * categorie NORMAL/CABRAN/NAIB. Les valeurs normalisees sont harmonisees en
 * majuscules afin de rester compatibles avec les contraintes SQL.</p>
 */
public class OuvrierValidator {

    private static final Set<String> STATUTS_AUTORISES = Set.of("ACTIF", "INACTIF");
    private static final Set<String> TYPES_CONTRAT_AUTORISES =
            Set.of("JOURNALIER", "TEMPORAIRE", "PERMANENT");
    private static final Set<String> CATEGORIES_AUTORISEES =
            Set.of("NORMAL", "CABRAN", "NAIB");

    public void validateForCreate(Ouvrier ouvrier) {
        Objects.requireNonNull(ouvrier, "L'ouvrier ne peut pas être nul.");
        validateCommonFields(ouvrier);

        if (ouvrier.getDateEmbauche().isAfter(LocalDate.now())) {
            throw new BusinessException("La date d'embauche ne peut pas être dans le futur.");
        }
    }

    public void validateForUpdate(Ouvrier ouvrier) {
        Objects.requireNonNull(ouvrier, "L'ouvrier ne peut pas être nul.");
        if (ouvrier.getIdOuvrier() == null || ouvrier.getIdOuvrier() <= 0) {
            throw new BusinessException("L'identifiant de l'ouvrier est invalide.");
        }
        validateCommonFields(ouvrier);
    }

    public void validateStatut(String statut) {
        if (isBlank(statut)) {
            throw new BusinessException("Le statut de l'ouvrier est obligatoire.");
        }
        if (!STATUTS_AUTORISES.contains(normaliser(statut))) {
            throw new BusinessException("Statut d'ouvrier non valide : " + statut);
        }
    }

    private void validateCommonFields(Ouvrier ouvrier) {
        if (isBlank(ouvrier.getCodeOuvrier())) {
            throw new BusinessException("Le code de l'ouvrier est obligatoire.");
        }
        if (isBlank(ouvrier.getNom())) {
            throw new BusinessException("Le nom de l'ouvrier est obligatoire.");
        }
        if (isBlank(ouvrier.getPrenom())) {
            throw new BusinessException("Le prénom de l'ouvrier est obligatoire.");
        }
        if (isBlank(ouvrier.getCin())) {
            throw new BusinessException("Le CIN de l'ouvrier est obligatoire.");
        }
        ouvrier.setCin(ouvrier.getCin().trim());

        if (isBlank(ouvrier.getPoste())) {
            throw new BusinessException("Le poste de l'ouvrier est obligatoire.");
        }
        ouvrier.setPoste(ouvrier.getPoste().trim());

        if (ouvrier.getDateEmbauche() == null) {
            throw new BusinessException("La date d'embauche de l'ouvrier est obligatoire.");
        }

        if (isBlank(ouvrier.getCategorieOuvrier())) {
            throw new BusinessException("La catégorie de l'ouvrier est obligatoire.");
        }
        String categorie = normaliser(ouvrier.getCategorieOuvrier());
        if (!CATEGORIES_AUTORISEES.contains(categorie)) {
            throw new BusinessException("Catégorie d'ouvrier non valide : " + ouvrier.getCategorieOuvrier());
        }
        ouvrier.setCategorieOuvrier(categorie);

        if (isBlank(ouvrier.getTypeContrat())) {
            // La colonne SQL possede un DEFAULT 'PERMANENT' : le DAO applique
            // cette valeur lorsque le modele ne fournit pas de contrat.
            ouvrier.setTypeContrat(null);
        } else {
            String typeContrat = normaliser(ouvrier.getTypeContrat());
            if (!TYPES_CONTRAT_AUTORISES.contains(typeContrat)) {
                throw new BusinessException("Type de contrat non valide : " + ouvrier.getTypeContrat());
            }
            ouvrier.setTypeContrat(typeContrat);
        }

        if (!isBlank(ouvrier.getStatut())) {
            String statut = normaliser(ouvrier.getStatut());
            validateStatut(statut);
            ouvrier.setStatut(statut);
        }

        if (!isBlank(ouvrier.getTelephone())) {
            String tel = ouvrier.getTelephone().trim();
            if (!tel.matches("^[+]?[0-9\\s-]{8,15}$")) {
                throw new BusinessException("Le numéro de téléphone n'est pas valide.");
            }
        }
    }

    private static String normaliser(String valeur) {
        return valeur.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
