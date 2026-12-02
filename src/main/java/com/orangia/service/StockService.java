package com.orangia.service;

import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.StockDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Consultation en lecture seule du stock calculé par V_STOCK_FERME. */
public class StockService {
    private final StockDAO stockDAO;
    private final FermeDAO fermeDAO;

    public StockService(StockDAO stockDAO, FermeDAO fermeDAO) {
        this.stockDAO = Objects.requireNonNull(stockDAO, "stockDAO obligatoire");
        this.fermeDAO = Objects.requireNonNull(fermeDAO, "fermeDAO obligatoire");
    }

    public BigDecimal consulterStockDisponible(Long idFerme, Utilisateur acteur) {
        verifierActeur(acteur);
        verifierAccesFerme(idFerme, acteur);
        return stockDAO.findStockByFermeId(idFerme)
                .orElseThrow(() -> new BusinessException("Stock introuvable pour la ferme " + idFerme));
    }

    public Map<Long, BigDecimal> consulterTousLesStocks(Utilisateur acteur) {
        verifierActeur(acteur);
        if (acteur.getRole() == Role.RESPONSABLE) {
            throw new AuthorizationException("Un Responsable ne peut consulter que le stock de sa ferme.");
        }
        verifierRoleConsultation(acteur);
        return Collections.unmodifiableMap(new LinkedHashMap<>(stockDAO.findAllStock()));
    }

    public boolean verifierDisponibilite(Long idFerme, BigDecimal quantiteDemandee, Utilisateur acteur) {
        validerQuantite(quantiteDemandee);
        return consulterStockDisponible(idFerme, acteur).compareTo(quantiteDemandee) >= 0;
    }

    public void exigerStockSuffisant(Long idFerme, BigDecimal quantiteDemandee, Utilisateur acteur) {
        validerQuantite(quantiteDemandee);
        BigDecimal disponible = consulterStockDisponible(idFerme, acteur);
        if (disponible.compareTo(quantiteDemandee) < 0) {
            throw new BusinessException("Stock insuffisant : disponible=" + disponible
                    + " kg, demandé=" + quantiteDemandee + " kg.");
        }
    }

    private void verifierAccesFerme(Long idFerme, Utilisateur acteur) {
        if (idFerme == null)
            throw new BusinessException("Identifiant de ferme obligatoire.");
        Ferme ferme = fermeDAO.findById(idFerme)
                .orElseThrow(() -> new BusinessException("Ferme introuvable : " + idFerme));
        if (!"ACTIVE".equalsIgnoreCase(ferme.getStatut())) {
            throw new BusinessException("La ferme n'est pas active.");
        }
        if (acteur.getRole() == Role.RESPONSABLE && !Objects.equals(acteur.getIdFerme(), idFerme)) {
            throw new AuthorizationException("Accès limité au stock de votre ferme.");
        }
        verifierRoleConsultation(acteur);
    }

    private void verifierRoleConsultation(Utilisateur acteur) {
        if (acteur.getRole() != Role.ADMINISTRATEUR && acteur.getRole() != Role.RESPONSABLE
                && acteur.getRole() != Role.COMPTABLE) {
            throw new AuthorizationException("Votre rôle ne permet pas de consulter le stock.");
        }
    }

    private void verifierActeur(Utilisateur acteur) {
        if (acteur == null || acteur.getIdUtilisateur() == null || acteur.getRole() == null
                || !"ACTIF".equalsIgnoreCase(acteur.getStatut())) {
            throw new AuthorizationException("Utilisateur absent ou compte inactif.");
        }
    }

    private void validerQuantite(BigDecimal qte) {
        if (qte == null || qte.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("La quantité demandée doit être strictement positive.");
        }
    }
}
