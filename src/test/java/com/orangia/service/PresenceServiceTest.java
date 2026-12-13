package com.orangia.service;

import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.PresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.FichePresence;
import com.orangia.model.Presence;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.validation.PresenceValidator;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class PresenceServiceTest {
    @Test void enregistrePresenceQuandFicheOuverte() {
        FichePresence f = fiche("BROUILLON");
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> m.getName().equals("save") ? a[0] : Optional.empty());
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m,a) -> Optional.of(f));
        Presence p = presence("PRESENT");
        assertSame(p, new PresenceService(pdao,fdao,new PresenceValidator()).enregistrerPresence(p));
    }
    @Test void enregistreAbsence() {
        FichePresence f = fiche("BROUILLON");
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> m.getName().equals("save") ? a[0] : Optional.empty());
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m,a) -> Optional.of(f));
        Presence p = presence("ABSENT");
        assertEquals("ABSENT", new PresenceService(pdao,fdao,new PresenceValidator()).enregistrerPresence(p).getStatutPresence());
    }
    @Test void refuseModificationQuandFicheDejaValidee() {
        FichePresence f = fiche("VALIDEE");
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> Optional.empty());
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m,a) -> Optional.of(f));
        assertThrows(BusinessException.class, () -> new PresenceService(pdao,fdao,new PresenceValidator()).enregistrerPresence(presence("PRESENT")));
    }
    @Test void metAJourPresenceExistantePourMemeOuvrierEtDate() {
        FichePresence f = fiche("BROUILLON"); Presence old = presence("ABSENT"); old.setIdPresence(12L);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> switch(m.getName()) {
            case "findByOuvrierAndDate" -> Optional.of(old); case "update" -> null; default -> null;
        });
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m,a) -> Optional.of(f));
        Presence nouveau = presence("PRESENT");
        Presence result = new PresenceService(pdao,fdao,new PresenceValidator()).enregistrerPresence(nouveau);
        assertEquals(12L, result.getIdPresence()); assertEquals("PRESENT", result.getStatutPresence());
    }
    @Test void responsableNePeutSaisirUnePresenceSurUneAutreFerme() {
        FichePresence f = fiche("BROUILLON"); f.setIdFerme(3L);
        PresenceDAO pdao = stub(PresenceDAO.class, (m,a) -> fail("Aucune présence ne doit être écrite."));
        FichePresenceDAO fdao = stub(FichePresenceDAO.class, (m,a) -> Optional.of(f));
        Utilisateur responsable = new Utilisateur(); responsable.setRole(Role.RESPONSABLE); responsable.setIdFerme(2L);
        assertThrows(AuthorizationException.class, () -> new PresenceService(pdao, fdao, new PresenceValidator())
                .enregistrerPresence(presence("PRESENT"), responsable));
    }
    private static FichePresence fiche(String statut) { FichePresence f=new FichePresence(); f.setIdFiche(3L); f.setStatut(statut); return f; }
    private static Presence presence(String statut) { Presence p=new Presence(); p.setIdFiche(3L); p.setIdOuvrier(4L); p.setDatePresence(LocalDate.now()); p.setStatutPresence(statut); return p; }
}

