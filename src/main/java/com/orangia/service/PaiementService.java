package com.orangia.service;

import com.orangia.dao.interfaces.PaiementSalaireDAO;
import com.orangia.dao.interfaces.SalaireDAO;
import com.orangia.model.PaiementSalaire;
import com.orangia.model.Salaire;
import com.orangia.model.Role;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

public class PaiementService {

    private final Connection connection;
    private final SalaireDAO salaireDAO;
    private final PaiementSalaireDAO paiementSalaireDAO;

    public PaiementService(Connection connection, SalaireDAO salaireDAO, PaiementSalaireDAO paiementSalaireDAO) {
        this.connection = Objects.requireNonNull(connection, "La connexion JDBC est obligatoire.");
        this.salaireDAO = Objects.requireNonNull(salaireDAO, "SalaireDAO est obligatoire.");
        this.paiementSalaireDAO = Objects.requireNonNull(paiementSalaireDAO, "PaiementSalaireDAO est obligatoire.");
    }

    public PaiementSalaire enregistrerPaiementSalaire(PaiementSalaire paiement, Role role) {
        requireRH(role);
        Objects.requireNonNull(paiement, "Le paiement de salaire ne peut pas être nul.");
        Objects.requireNonNull(paiement.getIdSalaire(), "L'identifiant du salaire est obligatoire.");
        Objects.requireNonNull(paiement.getDatePaiement(), "La date de paiement est obligatoire.");

        if (paiement.getMontantPaye() == null || paiement.getMontantPaye().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Le montant payé doit être strictement supérieur à 0.");
        }

        boolean previousAutoCommit = true;
        Throwable transactionFailure = null;
        try {
            previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            Salaire salaire = salaireDAO.findById(paiement.getIdSalaire())
                    .orElseThrow(() -> new IllegalArgumentException("Salaire introuvable : " + paiement.getIdSalaire()));

            BigDecimal montantTotal = salaire.getMontantTotal() != null ? salaire.getMontantTotal() : BigDecimal.ZERO;
            BigDecimal dejaPaye = paiementSalaireDAO.getTotalPayeBySalaireId(paiement.getIdSalaire());
            BigDecimal nouveauTotal = dejaPaye.add(paiement.getMontantPaye());

            if (nouveauTotal.compareTo(montantTotal) > 0) {
                throw new IllegalStateException("Le montant payé dépasse le reste à payer du salaire.");
            }

            if (paiement.getModePaiement() != null
                    && paiement.getModePaiement().toUpperCase(java.util.Locale.ROOT).contains("VIREMENT")) {
                if (paiement.getStatutPaiement() == null || paiement.getStatutPaiement().isBlank()) {
                    paiement.setStatutPaiement("VIREMENT_EFFECTUE");
                }
                if (paiement.getDateVirement() == null) {
                    paiement.setDateVirement(java.time.OffsetDateTime.now());
                }
                if (paiement.getReferenceVirement() == null || paiement.getReferenceVirement().isBlank()) {
                    String refVir = "VIR-" + paiement.getDatePaiement().toString().replace("-", "")
                            + "-S" + paiement.getIdSalaire();
                    paiement.setReferenceVirement(refVir);
                    if (paiement.getReference() == null || paiement.getReference().isBlank()) {
                        paiement.setReference(refVir);
                    }
                }
            } else if (paiement.getStatutPaiement() == null || paiement.getStatutPaiement().isBlank()) {
                paiement.setStatutPaiement("CONFIRME");
            }

            PaiementSalaire saved = paiementSalaireDAO.save(paiement);
            connection.commit();
            com.orangia.util.DashboardRefreshBus.notifyDataChanged();
            return saved;
        } catch (SQLException e) {
            RuntimeException failure = new RuntimeException(
                    "Erreur transactionnelle lors de l'enregistrement du paiement de salaire.", e);
            transactionFailure = failure;
            rollback(failure);
            throw failure;
        } catch (RuntimeException e) {
            transactionFailure = e;
            rollback(e);
            throw e;
        } finally {
            restoreAutoCommit(previousAutoCommit, transactionFailure);
        }
    }

    public BigDecimal calculerResteAPayer(Long idSalaire, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idSalaire, "L'identifiant du salaire est obligatoire.");

        Salaire salaire = salaireDAO.findById(idSalaire)
                .orElseThrow(() -> new IllegalArgumentException("Salaire introuvable : " + idSalaire));

        BigDecimal montantTotal = salaire.getMontantTotal() != null ? salaire.getMontantTotal() : BigDecimal.ZERO;
        BigDecimal totalPaye = paiementSalaireDAO.getTotalPayeBySalaireId(idSalaire);
        BigDecimal reste = montantTotal.subtract(totalPaye);
        return reste.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : reste;
    }

    public List<PaiementSalaire> consulterPaiementsParSalaire(Long idSalaire, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idSalaire, "L'identifiant du salaire est obligatoire.");
        return paiementSalaireDAO.findBySalaireId(idSalaire);
    }

    public List<Salaire> listerSalairesParFerme(Long idFerme, Role role) {
        requireRHOrAdmin(role);
        Objects.requireNonNull(idFerme, "L'identifiant de la ferme est obligatoire.");
        return salaireDAO.findByFermeId(idFerme);
    }

    private void requireRH(Role role) {
        if (role != Role.RH) {
            throw new SecurityException("Accès refusé : opération réservée à l'Agent RH.");
        }
    }

    private void requireRHOrAdmin(Role role) {
        if (role != Role.RH && role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé : consultation réservée à RH ou ADMINISTRATEUR.");
        }
    }

    private void rollback(Throwable primaryFailure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            primaryFailure.addSuppressed(rollbackFailure);
        }
    }

    private void restoreAutoCommit(boolean previousAutoCommit, Throwable primaryFailure) {
        try {
            connection.setAutoCommit(previousAutoCommit);
        } catch (SQLException restoreFailure) {
            try {
                connection.close();
            } catch (SQLException closeFailure) {
                restoreFailure.addSuppressed(closeFailure);
            }
            if (primaryFailure != null) {
                primaryFailure.addSuppressed(restoreFailure);
            } else {
                throw new IllegalStateException(
                        "L'opération est terminée, mais l'état auto-commit n'a pas pu être restauré.",
                        restoreFailure);
            }
        }
    }
}
