
package com.orangia.service;

import com.orangia.dao.interfaces.ParcelleDAO;
import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Parcelle;
import com.orangia.model.Recolte;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecolteServiceTest {

    private RecolteDAO recolteDAO;
    private ParcelleDAO parcelleDAO;
    private RecolteService service;

    private Utilisateur responsable;
    private Parcelle parcelle;

    @BeforeEach
    void setUp() {
        recolteDAO = mock(RecolteDAO.class);
        parcelleDAO = mock(ParcelleDAO.class);

        service = new RecolteService(recolteDAO, parcelleDAO);

        responsable = mock(Utilisateur.class);
        when(responsable.getIdUtilisateur()).thenReturn(1L);
        when(responsable.getRole()).thenReturn(Role.RESPONSABLE);
        when(responsable.getIdFerme()).thenReturn(10L);
        when(responsable.getStatut()).thenReturn("ACTIF");

        parcelle = mock(Parcelle.class);
        when(parcelle.getIdParcelle()).thenReturn(5L);
        when(parcelle.getIdFerme()).thenReturn(10L);
        when(parcelle.getStatut()).thenReturn("ACTIVE");
    }

    private Recolte creerRecolteValide() {
        Recolte recolte = mock(Recolte.class, RETURNS_DEEP_STUBS);

        when(recolte.getParcelle().getIdParcelle()).thenReturn(5L);
        when(recolte.getDateRecolte()).thenReturn(LocalDate.now());
        when(recolte.getQuantiteKg()).thenReturn(new BigDecimal("100"));

        return recolte;
    }

    @Test
    void creerAvecDonneesValides() {
        Recolte recolte = creerRecolteValide();

        when(parcelleDAO.findById(5L)).thenReturn(Optional.of(parcelle));
        when(recolteDAO.save(recolte)).thenReturn(recolte);

        Recolte resultat = service.creer(recolte, responsable);

        assertNotNull(resultat);
        verify(recolteDAO).save(recolte);
    }

    @Test
    void refuserQuantiteNegative() {
        Recolte recolte = creerRecolteValide();
        when(recolte.getQuantiteKg()).thenReturn(new BigDecimal("-10"));

        assertThrows(BusinessException.class,
                () -> service.creer(recolte, responsable));

        verify(recolteDAO, never()).save(any());
    }

    @Test
    void refuserQuantiteZero() {
        Recolte recolte = creerRecolteValide();
        when(recolte.getQuantiteKg()).thenReturn(BigDecimal.ZERO);

        assertThrows(BusinessException.class,
                () -> service.creer(recolte, responsable));
    }

    @Test
    void refuserDateFuture() {
        Recolte recolte = creerRecolteValide();
        when(recolte.getDateRecolte())
                .thenReturn(LocalDate.now().plusDays(1));

        assertThrows(BusinessException.class,
                () -> service.creer(recolte, responsable));
    }

    @Test
    void refuserUtilisateurInactif() {
        Recolte recolte = creerRecolteValide();
        when(responsable.getStatut()).thenReturn("INACTIF");

        assertThrows(AuthorizationException.class,
                () -> service.creer(recolte, responsable));
    }

    @Test
    void refuserAccesAUneAutreFerme() {
        Recolte recolte = creerRecolteValide();

        when(parcelleDAO.findById(5L)).thenReturn(Optional.of(parcelle));
        when(responsable.getIdFerme()).thenReturn(20L);

        assertThrows(AuthorizationException.class,
                () -> service.creer(recolte, responsable));

        verify(recolteDAO, never()).save(any());
    }

    @Test
    void refuserAnnulationSansMotif() {
        assertThrows(BusinessException.class,
                () -> service.annuler(1L, " ", responsable));

        verify(recolteDAO, never()).cancel(any(), anyString());
    }

    @Test
    void refuserPeriodeInvalide() {
        LocalDate debut = LocalDate.now();
        LocalDate fin = debut.minusDays(1);

        assertThrows(BusinessException.class,
                () -> service.listerParPeriode(debut, fin, responsable));
    }

    @Test
    void refuserUtilisateurSansRoleAutorise() {
        when(responsable.getRole()).thenReturn(Role.COMPTABLE);

        Recolte recolte = creerRecolteValide();

        assertThrows(AuthorizationException.class,
                () -> service.creer(recolte, responsable));
    }

    @Test
    void refuserUtilisateurNull() {
        Recolte recolte = creerRecolteValide();

        assertThrows(AuthorizationException.class,
                () -> service.creer(recolte, null));
    }

    @Test
    void rechercherRecolteExistante() {
        Recolte recolte = mock(Recolte.class);

        when(recolteDAO.findById(1L))
                .thenReturn(Optional.of(recolte));

        assertSame(recolte, service.trouverParId(1L));
    }

    @Test
    void refuserRecolteIntrouvable() {
        when(recolteDAO.findById(99L))
                .thenReturn(Optional.empty());

        assertThrows(BusinessException.class,
                () -> service.trouverParId(99L));
    }

    @Test
    void retournerListeRecoltesParFerme() {
        when(recolteDAO.findByFermeId(10L))
                .thenReturn(new ArrayList<>());

        assertNotNull(service.listerParFerme(10L, responsable));

        verify(recolteDAO).findByFermeId(10L);
    }
}
