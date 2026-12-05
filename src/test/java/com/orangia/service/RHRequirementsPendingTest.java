package com.orangia.service;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Exigences du planning dont le code métier actuel ne fournit pas encore
 * le comportement/API nécessaire. Ces tests restent explicitement désactivés
 * jusqu'à l'implémentation des règles correspondantes.
 */
class RHRequirementsPendingTest {
    @Test
    @Disabled("À implémenter : bonus Cabran conservé jusqu'à 2 absences injustifiées, perdu à partir de 3.")
    void regleBonusCabranDeuxAbsencesPuisTrois() { }

    @Test
    @Disabled("À implémenter : rémunération spécifique Naïb, sans application automatique du bonus Cabran.")
    void regleRemunerationSpecifiqueNaib() { }

    @Test
    @Disabled("À implémenter : dimanches et jours de repos configurés exclus des absences injustifiées.")
    void dimancheEtJourReposNeComptentPasCommeAbsenceInjustifiee() { }

    @Test
    @Disabled("À implémenter : verrouillage des saisies par le Responsable dès transmission de la fiche.")
    void ficheTransmiseEstVerrouilleePourResponsable() { }

    @Test
    @Disabled("À implémenter : contrôle explicite du rôle RESPONSABLE lors de la soumission d'une correction.")
    void demandeCorrectionSoumiseAvecRoleResponsable() { }
}