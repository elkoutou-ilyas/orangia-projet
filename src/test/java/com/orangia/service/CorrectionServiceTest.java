package com.orangia.service;

import com.orangia.dao.interfaces.DemandeCorrectionDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeCorrection;
import com.orangia.model.Presence;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class CorrectionServiceTest {
    @Test void responsablePeutSoumettreUneDemandeAssocieeAUnePresence() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> m.getName().equals("save") ? a[0] : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        DemandeCorrection d = demande();
        DemandeCorrection saved = new CorrectionService(ddao,pdao).soumettreDemande(d);
        assertEquals("EN_ATTENTE", saved.getStatut());
    }
    @Test void refuseDemandeSansMotif() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        DemandeCorrection d = demande(); d.setMotif(" ");
        assertThrows(BusinessException.class, () -> new CorrectionService(ddao,pdao).soumettreDemande(d));
    }
    @Test void approuveDemandeEnAttente() {
        DemandeCorrection d = demande(); d.setIdDemandeCorrection(7L); d.setStatut("EN_ATTENTE");
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> m.getName().equals("findById") ? Optional.of(d) : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        new CorrectionService(ddao,pdao).approuverDemande(7L,9L,"Justificatif accepté");
        assertEquals("APPROUVEE", d.getStatut()); assertEquals(9L,d.getTraiteePar());
    }
    @Test void rejetteDemandeEnAttente() {
        DemandeCorrection d = demande(); d.setIdDemandeCorrection(7L); d.setStatut("EN_ATTENTE");
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> m.getName().equals("findById") ? Optional.of(d) : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        new CorrectionService(ddao,pdao).rejeterDemande(7L,9L,"Refus motivé");
        assertEquals("REJETEE", d.getStatut());
    }
    private static DemandeCorrection demande() { DemandeCorrection d=new DemandeCorrection(); d.setIdPresence(4L); d.setDemandePar(12L); d.setMotif("Erreur de saisie"); return d; }
}

