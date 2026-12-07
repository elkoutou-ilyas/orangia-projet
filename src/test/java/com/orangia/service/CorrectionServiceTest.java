package com.orangia.service;

import com.orangia.dao.interfaces.DemandeCorrectionDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.model.DemandeCorrection;
import com.orangia.model.Presence;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class CorrectionServiceTest {
    private static Utilisateur rh() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(9L);
        utilisateur.setRole(Role.RH);
        return utilisateur;
    }
    private static Utilisateur responsable() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setIdUtilisateur(12L);
        utilisateur.setRole(Role.RESPONSABLE);
        return utilisateur;
    }

    @Test void responsablePeutSoumettreUneDemandeAssocieeAUnePresence() {
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> m.getName().equals("save") ? a[0] : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        DemandeCorrection d = demande();
        DemandeCorrection saved = new CorrectionService(ddao,pdao).soumettreDemande(d, responsable());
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
        new CorrectionService(ddao,pdao).approuverDemande(7L,rh(),"Justificatif accepté");
        assertEquals("ACCEPTEE", d.getStatut()); assertEquals(9L,d.getTraiteePar());
    }
    @Test void rejetteDemandeEnAttente() {
        DemandeCorrection d = demande(); d.setIdDemandeCorrection(7L); d.setStatut("EN_ATTENTE");
        DemandeCorrectionDAO ddao = stub(DemandeCorrectionDAO.class, (m,a) -> m.getName().equals("findById") ? Optional.of(d) : null);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.of(new Presence()));
        new CorrectionService(ddao,pdao).rejeterDemande(7L,rh(),"Refus motivé");
        assertEquals("REFUSEE", d.getStatut());
    }
    private static DemandeCorrection demande() { DemandeCorrection d=new DemandeCorrection(); d.setIdPresence(4L); d.setDemandePar(12L); d.setMotif("Erreur de saisie"); return d; }
}

