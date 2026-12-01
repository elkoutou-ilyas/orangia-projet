package com.orangia.service;

import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.model.Depense;
import com.orangia.model.Expedition;
import com.orangia.model.Recolte;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Préparation des données de rapports. La génération PDF est déléguée à
 * PdfGenerator (Membre 6).
 */
public class RapportService {
    private static final String ENREGISTREE = "ENREGISTREE";
    private static final String CONFIRMEE = "CONFIRMEE";

    private final RecolteDAO recolteDAO;
    private final ExpeditionDAO expeditionDAO;
    private final DepenseDAO depenseDAO;

    public RapportService(RecolteDAO recolteDAO, ExpeditionDAO expeditionDAO, DepenseDAO depenseDAO) {
        this.recolteDAO = Objects.requireNonNull(recolteDAO, "recolteDAO obligatoire");
        this.expeditionDAO = Objects.requireNonNull(expeditionDAO, "expeditionDAO obligatoire");
        this.depenseDAO = Objects.requireNonNull(depenseDAO, "depenseDAO obligatoire");
    }

    /**
     * Rapport d'activité financier/opérationnel sur une période, réservé au
     * Comptable/Admin.
     */
    public RapportActivite genererRapportActivite(LocalDate debut, LocalDate fin, Utilisateur acteur) {
        exigerRole(acteur, Role.COMPTABLE, Role.ADMINISTRATEUR);
        if (debut == null || fin == null || fin.isBefore(debut))
            throw new BusinessException("Période du rapport invalide.");

        List<Recolte> recoltes = recolteDAO.findByPeriod(debut, fin).stream()
                .filter(r -> ENREGISTREE.equals(r.getStatut())).toList();
        List<Expedition> expeditions = expeditionDAO.findAll().stream()
                .filter(e -> CONFIRMEE.equals(e.getStatut()))
                .filter(e -> e.getDateExpedition() != null
                        && !e.getDateExpedition().isBefore(debut) && !e.getDateExpedition().isAfter(fin))
                .toList();
        List<Depense> depenses = depenseDAO.findByPeriod(debut, fin).stream()
                .filter(d -> ENREGISTREE.equals(d.getStatut())).toList();

        BigDecimal totalRecolteKg = recoltes.stream().map(Recolte::getQuantiteKg)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalExpedieKg = expeditions.stream().map(Expedition::getQuantiteKg)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal chiffreAffaires = expeditions.stream().map(Expedition::getMontantTotal)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalDepenses = depenses.stream().map(Depense::getMontant)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

        return new RapportActivite(debut, fin, recoltes.size(), totalRecolteKg,
                expeditions.size(), totalExpedieKg, chiffreAffaires,
                depenses.size(), totalDepenses, chiffreAffaires.subtract(totalDepenses));
    }

    private void exigerRole(Utilisateur u, Role... roles) {
        if (u == null || u.getIdUtilisateur() == null || u.getRole() == null)
            throw new AuthorizationException("Utilisateur non authentifié.");
        for (Role role : roles)
            if (u.getRole() == role)
                return;
        throw new AuthorizationException("Vous n'êtes pas autorisé à générer ce rapport.");
    }

    /** Objet de résultat simple, prêt à être affiché ou transmis à PdfGenerator. */
    public static final class RapportActivite {
        private final LocalDate dateDebut;
        private final LocalDate dateFin;
        private final int nombreRecoltes;
        private final BigDecimal totalRecolteKg;
        private final int nombreExpeditionsConfirmees;
        private final BigDecimal totalExpedieKg;
        private final BigDecimal chiffreAffaires;
        private final int nombreDepenses;
        private final BigDecimal totalDepenses;
        private final BigDecimal resultatBrut;

        public RapportActivite(LocalDate dateDebut, LocalDate dateFin, int nombreRecoltes,
                BigDecimal totalRecolteKg, int nombreExpeditionsConfirmees,
                BigDecimal totalExpedieKg, BigDecimal chiffreAffaires,
                int nombreDepenses, BigDecimal totalDepenses, BigDecimal resultatBrut) {
            this.dateDebut = dateDebut;
            this.dateFin = dateFin;
            this.nombreRecoltes = nombreRecoltes;
            this.totalRecolteKg = totalRecolteKg;
            this.nombreExpeditionsConfirmees = nombreExpeditionsConfirmees;
            this.totalExpedieKg = totalExpedieKg;
            this.chiffreAffaires = chiffreAffaires;
            this.nombreDepenses = nombreDepenses;
            this.totalDepenses = totalDepenses;
            this.resultatBrut = resultatBrut;
        }

        public LocalDate getDateDebut() {
            return dateDebut;
        }

        public LocalDate getDateFin() {
            return dateFin;
        }

        public int getNombreRecoltes() {
            return nombreRecoltes;
        }

        public BigDecimal getTotalRecolteKg() {
            return totalRecolteKg;
        }

        public int getNombreExpeditionsConfirmees() {
            return nombreExpeditionsConfirmees;
        }

        public BigDecimal getTotalExpedieKg() {
            return totalExpedieKg;
        }

        public BigDecimal getChiffreAffaires() {
            return chiffreAffaires;
        }

        public int getNombreDepenses() {
            return nombreDepenses;
        }

        public BigDecimal getTotalDepenses() {
            return totalDepenses;
        }

        public BigDecimal getResultatBrut() {
            return resultatBrut;
        }
    }
}
