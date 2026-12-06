package com.orangia.service;

import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Expedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Cycle de vie des expéditions. Propriétaire fonctionnel et technique : Membre
 * 5.
 */
public class ExpeditionService {
    public static final String BROUILLON = "BROUILLON";
    public static final String EN_ATTENTE_CONFIRMATION = "EN_ATTENTE_CONFIRMATION";
    public static final String CONFIRMEE = "CONFIRMEE";
    public static final String REFUSEE = "REFUSEE";
    public static final String REVISION_EN_ATTENTE = "REVISION_EN_ATTENTE";
    public static final String ANNULATION_EN_ATTENTE = "ANNULATION_EN_ATTENTE";
    public static final String ANNULEE = "ANNULEE";

    private final ExpeditionDAO expeditionDAO;
    private final StockService stockService;

    public ExpeditionService(ExpeditionDAO expeditionDAO, StockService stockService) {
        this.expeditionDAO = Objects.requireNonNull(expeditionDAO, "expeditionDAO obligatoire");
        this.stockService = Objects.requireNonNull(stockService, "stockService obligatoire");
    }

    public Expedition creer(Expedition expedition, Utilisateur responsable) {
        exigerRole(responsable, Role.RESPONSABLE);
        validerDonnees(expedition);
        if (!Objects.equals(responsable.getIdFerme(), expedition.getIdFerme()))
            throw new AuthorizationException("Vous ne pouvez créer une expédition que pour votre ferme.");
        expedition.setStatut(BROUILLON);
        expedition.setCreePar(responsable.getIdUtilisateur());
        expedition.setConfirmePar(null);
        expedition.setMotifRefus(null);
        expedition.setMotifAnnulation(null);
        return expeditionDAO.save(expedition);
    }

    public Expedition soumettre(Long idExpedition, Utilisateur responsable) {
        exigerRole(responsable, Role.RESPONSABLE);
        Expedition e = charger(idExpedition);
        verifierFermeResponsable(e, responsable);
        exigerStatut(e, BROUILLON, REFUSEE);
        stockService.verifierDisponibilite(e.getIdFerme(), e.getQuantiteKg(), responsable);
        e.setStatut(EN_ATTENTE_CONFIRMATION);
        expeditionDAO.update(e);
        return recharger(idExpedition, e);
    }

    /**
     * Une expédition confirmée se modifie uniquement par une demande de révision.
     */
    public Expedition demanderRevision(Expedition proposition, Utilisateur responsable) {
        exigerRole(responsable, Role.RESPONSABLE);
        if (proposition == null || proposition.getIdExpedition() == null)
            throw new BusinessException("Identifiant d'expédition obligatoire.");
        Expedition actuelle = charger(proposition.getIdExpedition());
        verifierFermeResponsable(actuelle, responsable);
        exigerStatut(actuelle, CONFIRMEE);
        validerDonnees(proposition);
        proposition.setIdFerme(actuelle.getIdFerme());
        proposition.setReference(actuelle.getReference());
        proposition.setCreePar(actuelle.getCreePar());
        proposition.setStatut(REVISION_EN_ATTENTE);
        proposition.setConfirmePar(null);
        proposition.setMotifRefus(null);
        expeditionDAO.update(proposition);
        return recharger(proposition.getIdExpedition(), proposition);
    }

    public Expedition confirmer(Long idExpedition, Utilisateur comptable) {
        exigerRole(comptable, Role.COMPTABLE);
        Expedition e = charger(idExpedition);
        exigerStatut(e, EN_ATTENTE_CONFIRMATION, REVISION_EN_ATTENTE);
        // Le stock est recalculé depuis V_STOCK_FERME et la quantité physique
        // (quantiteKg).
        // En révision, le stock comptabilise encore l'ancienne version confirmée :
        // on ne contrôle donc que l'éventuel supplément de quantité.
        BigDecimal quantiteAControler = e.getQuantiteKg();
        if (REVISION_EN_ATTENTE.equals(e.getStatut())) {
            Expedition ancienne = expeditionDAO.findVersionsByExpeditionId(idExpedition).stream()
                    .filter(v -> v.getNumeroVersion() < e.getNumeroVersion())
                    .max(java.util.Comparator.comparingInt(Expedition::getNumeroVersion))
                    .orElseThrow(() -> new BusinessException(
                            "Historique de révision indisponible : confirmation impossible."));
            quantiteAControler = e.getQuantiteKg().subtract(ancienne.getQuantiteKg());
            if (quantiteAControler.signum() < 0)
                quantiteAControler = BigDecimal.ZERO;
        }
        if (quantiteAControler.signum() > 0)
            stockService.verifierDisponibilite(e.getIdFerme(), quantiteAControler, comptable);
        e.setStatut(CONFIRMEE);
        e.setConfirmePar(comptable.getIdUtilisateur());
        e.setMotifRefus(null);
        expeditionDAO.update(e);
        return recharger(idExpedition, e);
    }

    public Expedition refuser(Long idExpedition, String motif, Utilisateur comptable) {
        exigerRole(comptable, Role.COMPTABLE);
        if (motif == null || motif.isBlank())
            throw new BusinessException("Le motif du refus est obligatoire.");
        Expedition e = charger(idExpedition);
        exigerStatut(e, EN_ATTENTE_CONFIRMATION, REVISION_EN_ATTENTE);
        e.setStatut(REFUSEE);
        e.setMotifRefus(motif.trim());
        expeditionDAO.update(e);
        return recharger(idExpedition, e);
    }

    public Expedition demanderAnnulation(Long idExpedition, String motif, Utilisateur responsable) {
        exigerRole(responsable, Role.RESPONSABLE);
        if (motif == null || motif.isBlank())
            throw new BusinessException("Le motif d'annulation est obligatoire.");
        Expedition e = charger(idExpedition);
        verifierFermeResponsable(e, responsable);
        exigerStatut(e, CONFIRMEE);
        e.setStatut(ANNULATION_EN_ATTENTE);
        e.setMotifAnnulation(motif.trim());
        expeditionDAO.update(e);
        return recharger(idExpedition, e);
    }

    /**
     * Validation de la demande par le Comptable. Les paiements ne sont jamais
     * supprimés ici.
     */
    public void confirmerAnnulation(Long idExpedition, Utilisateur comptable) {
        exigerRole(comptable, Role.COMPTABLE);
        Expedition e = charger(idExpedition);
        exigerStatut(e, ANNULATION_EN_ATTENTE);
        if (e.getMotifAnnulation() != null && e.getMotifAnnulation().isBlank()) {
            throw new BusinessException("Le motif d'annulation est obligatoire.");
        }
        // Le motif d'annulation est obligatoire au moment de la demande, mais
        // le schema EXPEDITION ne possede pas de colonne pour le conserver :
        // il ne peut donc pas etre revalide ici apres rechargement.
        e.setAnnulePar(comptable.getIdUtilisateur());
        e.setDateAnnulation(OffsetDateTime.now());
        expeditionDAO.update(e);
        expeditionDAO.cancel(idExpedition);
    }

    public Expedition obtenirParId(Long idExpedition, Utilisateur acteur) {
        Expedition e = charger(idExpedition);
        verifierLecture(e, acteur);
        return e;
    }

    public List<Expedition> listerParFerme(Long idFerme, Utilisateur acteur) {
        verifierAccesFerme(idFerme, acteur);
        return expeditionDAO.findByFermeId(idFerme);
    }

    public List<Expedition> listerEnAttente(Utilisateur comptable) {
        exigerRole(comptable, Role.COMPTABLE);
        return expeditionDAO.findPendingConfirmation();
    }

    public List<Expedition> listerVersions(Long idExpedition, Utilisateur acteur) {
        Expedition e = charger(idExpedition);
        verifierLecture(e, acteur);
        return expeditionDAO.findVersionsByExpeditionId(idExpedition);
    }

    private void validerDonnees(Expedition e) {
        if (e == null)
            throw new BusinessException("Expédition obligatoire.");
        if (e.getIdFerme() == null || e.getIdClient() == null)
            throw new BusinessException("La ferme et le client sont obligatoires.");
        if (e.getDateExpedition() == null)
            throw new BusinessException("La date d'expédition est obligatoire.");
        if (e.getDateExpedition().isBefore(LocalDate.now()))
            throw new BusinessException("La date d'expédition ne peut pas être dans le passé.");
        if (e.getQuantiteKg() == null || e.getQuantiteKg().compareTo(BigDecimal.ZERO) <= 0)
            throw new BusinessException("La quantité physique expédiée doit être positive.");
        if (e.getQuantiteFacturee() != null && e.getQuantiteFacturee().compareTo(BigDecimal.ZERO) < 0)
            throw new BusinessException("La quantité facturée ne peut pas être négative.");
        if (e.getPrixUnitaire() != null && e.getPrixUnitaire().compareTo(BigDecimal.ZERO) < 0)
            throw new BusinessException("Le prix unitaire ne peut pas être négatif.");
        if (e.getMontantTotal() != null && e.getMontantTotal().compareTo(BigDecimal.ZERO) < 0)
            throw new BusinessException("Le montant total ne peut pas être négatif.");
    }

    private Expedition charger(Long id) {
        if (id == null)
            throw new BusinessException("Identifiant d'expédition obligatoire.");
        return expeditionDAO.findById(id).orElseThrow(() -> new BusinessException("Expédition introuvable."));
    }

    private Expedition recharger(Long id, Expedition fallback) {
        return expeditionDAO.findById(id).orElse(fallback);
    }

    private void exigerStatut(Expedition e, String... statuts) {
        for (String statut : statuts)
            if (statut.equals(e.getStatut()))
                return;
        throw new BusinessException("Transition impossible depuis le statut : " + e.getStatut());
    }

    private void verifierFermeResponsable(Expedition e, Utilisateur responsable) {
        if (!Objects.equals(e.getIdFerme(), responsable.getIdFerme()))
            throw new AuthorizationException("Vous ne pouvez gérer que les expéditions de votre ferme.");
    }

    private void verifierAccesFerme(Long idFerme, Utilisateur u) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() == null)
            throw new AuthorizationException("Utilisateur non authentifié.");
        if (u.getRole() == Role.RESPONSABLE && Objects.equals(u.getIdFerme(), idFerme))
            return;
        if (u.getRole() == Role.ADMINISTRATEUR || u.getRole() == Role.COMPTABLE)
            return;
        throw new AuthorizationException("Accès aux expéditions non autorisé.");
    }

    private void verifierLecture(Expedition e, Utilisateur u) {
        verifierAccesFerme(e.getIdFerme(), u);
    }

    private void exigerRole(Utilisateur u, Role role) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() != role)
            throw new AuthorizationException("Cette opération est réservée au rôle " + role + ".");
    }
}
