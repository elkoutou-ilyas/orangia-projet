package com.orangia.service;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Sprint 4 - Membre 6 : tests du planning qui dépendent de services ABSENTS de la branche actuelle.
 *
 * <p>Dans {@code src/main/java/com/orangia/service/} il n'existe pas encore :
 * {@code RapportService}, {@code DashboardService}, {@code NotificationService} (Membre 6) ni
 * {@code RecolteService} / {@code StockService} (Membre 5). Ces tests sont désactivés (@Disabled)
 * pour ne pas casser la compilation. Dès que la classe existe : retirer @Disabled et écrire le corps.</p>
 */
class ComptabiliteModulesEnAttenteTest {

    @Test
    @Disabled("RapportService absent - 'Vérification des rapports et indicateurs' (recettes, dépenses, paiements, bilan par période)")
    void rapportsEtIndicateursFinanciers() {
        // TODO : créer paiements + dépenses sur une période, vérifier recettes, dépenses, bilan = recettes - dépenses.
    }

    @Test
    @Disabled("DashboardService absent - indicateurs du Dashboard Comptable")
    void dashboardComptable() {
        // TODO : vérifier les totaux globaux du Dashboard Comptable.
    }

    @Test
    @Disabled("RecolteService/StockService absents (Membre 5) - 'Un Comptable ne peut pas modifier une récolte'")
    void comptableNePeutPasModifierUneRecolte() {
        // TODO : appeler la modification de récolte avec un utilisateur COMPTABLE -> AuthorizationException attendue.
    }

    @Test
    @Disabled("RecolteService/StockService absents (Membre 5) - consultation en lecture seule")
    void comptableConsulteRecoltesEtStockEnLectureSeule() {
        // TODO : le Comptable lit récoltes et stock, mais aucune méthode d'écriture ne lui est accessible.
    }

    @Test
    @Disabled("NotificationService absent - notifications liées aux décisions de demandes de dépense")
    void notificationsDecisionDemandeDepense() {
        // TODO : après acceptation/refus, le Responsable concerné reçoit une notification.
    }
}
