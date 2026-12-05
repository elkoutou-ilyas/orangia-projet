package com.orangia.service.support;

import com.orangia.model.Client;
import com.orangia.model.Expedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Fabriques d'objets de test et assertions utilitaires. */
public final class TestData {

    public static final Long FERME_A = 10L;
    public static final Long FERME_B = 11L;

    private TestData() {
    }

    public static Utilisateur user(Role role, Long idFerme, String statut) {
        Utilisateur u = new Utilisateur();
        u.setRole(role);
        u.setIdFerme(idFerme);
        u.setStatut(statut);
        u.setIdentifiant(role.name().toLowerCase() + "-" + System.nanoTime());
        return u;
    }

    public static Client client(String code, String nom) {
        Client c = new Client();
        c.setCodeClient(code);
        c.setNomClient(nom);
        return c;
    }

    public static Expedition expedition(Long idFerme, Long idClient, String statut, String montantTotal) {
        Expedition e = new Expedition();
        e.setIdFerme(idFerme);
        e.setIdClient(idClient);
        e.setStatut(statut);
        e.setReference("EXP-" + System.nanoTime());
        e.setMontantTotal(montantTotal == null ? null : new BigDecimal(montantTotal));
        return e;
    }

    /** Compare deux montants indépendamment de l'échelle (100 == 100.00). */
    public static void assertMontant(String attendu, BigDecimal reel) {
        if (reel == null) {
            throw new AssertionError("Montant null, attendu " + attendu);
        }
        assertEquals(0, new BigDecimal(attendu).compareTo(reel),
                "Montant attendu " + attendu + " mais obtenu " + reel);
    }
}
