package com.orangia.service;

import com.orangia.dao.interfaces.*;
import com.orangia.model.*;
import com.orangia.validation.PresenceValidator;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

/** Scénario multi-services RH utilisant uniquement des DAO simulés. */
class RHIntegrationTest {
    @Test void cycleFichePresencePuisDemandeCorrection() {
        FichePresence fiche=new FichePresence(); fiche.setIdFiche(30L); fiche.setIdFerme(2L);
        fiche.setDateFiche(LocalDate.now()); fiche.setStatut("BROUILLON");
        Map<Long,Presence> presences=new HashMap<>();
        FichePresenceDAO fdao=stub(FichePresenceDAO.class,(m,a)->switch(m.getName()) {
            case "findFicheActiveByFermeAndDate" -> Optional.of(fiche);
            case "findById" -> Optional.of(fiche);
            default -> null;
        });
        PresenceDAO pdao=stub(PresenceDAO.class,(m,a)->switch(m.getName()) {
            case "findByOuvrierAndDate" -> Optional.empty();
            case "save" -> { Presence p=(Presence)a[0]; p.setIdPresence(40L); presences.put(40L,p); yield p; }
            case "findById" -> Optional.ofNullable(presences.get((Long)a[0]));
            default -> null;
        });
        DemandeCorrectionDAO ddao=stub(DemandeCorrectionDAO.class,(m,a)->m.getName().equals("save")?a[0]:null);

        FichePresence ficheRecuperee=new FichePresenceService(fdao).creerOuRecupererFiche(2L,LocalDate.now(),9L);
        assertEquals(30L,ficheRecuperee.getIdFiche());
        Presence presence=new Presence(); presence.setIdFiche(30L); presence.setIdOuvrier(12L);
        presence.setDatePresence(LocalDate.now()); presence.setStatutPresence("ABSENT");
        Presence saved=new PresenceService(pdao,fdao,new PresenceValidator()).enregistrerPresence(presence);
        assertEquals(40L,saved.getIdPresence());

        DemandeCorrection demande=new DemandeCorrection(); demande.setIdPresence(40L);
        demande.setDemandePar(22L); demande.setMotif("Oubli de pointage");
        demande.setDescription("Correction du statut"); demande.setStatutPresenceDemande("PRESENT");
        DemandeCorrection created=new CorrectionService(ddao,pdao).soumettreDemande(demande);
        assertEquals("EN_ATTENTE",created.getStatut());
    }
}
