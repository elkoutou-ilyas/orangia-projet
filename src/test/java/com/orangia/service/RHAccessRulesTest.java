package com.orangia.service;

import com.orangia.dao.interfaces.*;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class RHAccessRulesTest {
    @Test void RHNePeutPasSoumettreUneRevisionDeQuantiteDExpedition() {
        ExpeditionDAO expeditionDAO=stub(ExpeditionDAO.class,(m,a)->null);
        StockService stockService=new StockService(
                stub(StockDAO.class,(m,a)->null),
                stub(FermeDAO.class,(m,a)->null));
        ExpeditionService service=new ExpeditionService(expeditionDAO,stockService);
        Utilisateur rh=new Utilisateur(); rh.setIdUtilisateur(77L); rh.setRole(Role.RH); rh.setStatut("ACTIF");
        assertThrows(AuthorizationException.class,()->service.demanderRevision(null,rh));
    }
}
