package com.orangia.service;

import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.exception.BusinessException;
import com.orangia.exception.AuthorizationException;
import com.orangia.model.FichePresence;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.orangia.service.RHTestSupport.stub;

class FichePresenceServiceTest {
    @Test void creeFicheAvecStatutBrouillon() {
        FichePresenceDAO dao = stub(FichePresenceDAO.class, (m,a) -> switch(m.getName()) {
            case "findFicheActiveByFermeAndDate" -> Optional.empty(); case "save" -> a[0]; default -> null;
        });
        FichePresence f = new FichePresenceService(dao).creerOuRecupererFiche(2L, LocalDate.now(), 8L);
        assertEquals("BROUILLON", f.getStatut()); assertEquals(2L, f.getIdFerme());
    }
    @Test void reutiliseFicheDejaActivePourMemeFermeEtDate() {
        FichePresence existante = fiche(5L, "BROUILLON");
        FichePresenceDAO dao = stub(FichePresenceDAO.class, (m,a) -> switch(m.getName()) {
            case "findFicheActiveByFermeAndDate" -> Optional.of(existante); case "save" -> fail("Ne doit pas créer un doublon"); default -> null;
        });
        assertSame(existante, new FichePresenceService(dao).creerOuRecupererFiche(2L, LocalDate.now(), 8L));
    }
    @Test void transmissionChangeStatutEtVerrouilleLaTransitionSuivante() {
        FichePresence f = fiche(5L,"BROUILLON");
        FichePresenceDAO dao = stub(FichePresenceDAO.class, (m,a) -> m.getName().equals("findById") ? Optional.of(f) : null);
        FichePresenceService service = new FichePresenceService(dao);
        service.transmettreFiche(5L, 8L); assertEquals("TRANSMISE", f.getStatut());
        assertThrows(BusinessException.class, () -> service.transmettreFiche(5L, 8L));
    }
    @Test void valideFicheEtRefuseUneDeuxiemeValidation() {
        FichePresence f = fiche(5L,"TRANSMISE");
        FichePresenceDAO dao = stub(FichePresenceDAO.class, (m,a) -> m.getName().equals("findById") ? Optional.of(f) : null);
        FichePresenceService service = new FichePresenceService(dao);
        service.validerFiche(5L, 9L); assertEquals("VALIDEE", f.getStatut());
        assertThrows(BusinessException.class, () -> service.validerFiche(5L, 9L));
    }
    @Test void refuseCreationSansFermeOuDate() {
        FichePresenceDAO dao = stub(FichePresenceDAO.class, (m,a) -> Optional.empty());
        assertThrows(BusinessException.class, () -> new FichePresenceService(dao).creerOuRecupererFiche(null, LocalDate.now(), 1L));
    }
    @Test void responsableNePeutCreerUneFichePourUneAutreFerme() {
        FichePresenceDAO dao = stub(FichePresenceDAO.class, (m,a) -> fail("Aucun DAO ne doit être appelé."));
        Utilisateur responsable = new Utilisateur(); responsable.setRole(Role.RESPONSABLE);
        responsable.setIdFerme(2L); responsable.setIdUtilisateur(8L);
        assertThrows(AuthorizationException.class, () -> new FichePresenceService(dao)
                .creerOuRecupererFiche(3L, LocalDate.now(), responsable));
    }
    private static FichePresence fiche(Long id, String statut) { FichePresence f = new FichePresence(); f.setIdFiche(id); f.setIdFerme(2L); f.setDateFiche(LocalDate.now()); f.setStatut(statut); return f; }
}

