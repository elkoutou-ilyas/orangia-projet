package com.orangia.service;

import com.orangia.dao.interfaces.FermeDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.model.Ferme;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;
import com.orangia.validation.FermeValidator;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class FermeService {

    private final Connection connection;
    private final FermeDAO fermeDAO;
    private final UtilisateurDAO utilisateurDAO;

    public FermeService(Connection connection, FermeDAO fermeDAO, UtilisateurDAO utilisateurDAO) {
        this.connection = Objects.requireNonNull(connection, "La connexion JDBC est obligatoire.");
        this.fermeDAO = Objects.requireNonNull(fermeDAO, "FermeDAO est obligatoire.");
        this.utilisateurDAO = Objects.requireNonNull(utilisateurDAO, "UtilisateurDAO est obligatoire.");
    }

    public Ferme creerFerme(Ferme ferme, Role role) {
        requireAdmin(role);
        FermeValidator.validateForCreate(ferme);

        boolean codeExiste = fermeDAO.findAll().stream()
                .anyMatch(f -> f.getCodeFerme() != null && f.getCodeFerme().equalsIgnoreCase(ferme.getCodeFerme().trim()));
        if (codeExiste) {
            throw new IllegalStateException("Une ferme avec le code " + ferme.getCodeFerme() + " existe déjà.");
        }

        ferme.setCodeFerme(ferme.getCodeFerme().trim());
        ferme.setNomFerme(ferme.getNomFerme().trim());
        ferme.setLocalisation(ferme.getLocalisation().trim());
        return fermeDAO.save(ferme);
    }

    public Ferme modifierFerme(Ferme ferme, Role role) {
        requireAdmin(role);
        FermeValidator.validateForUpdate(ferme);

        Ferme existante = fermeDAO.findById(ferme.getIdFerme())
                .orElseThrow(() -> new IllegalArgumentException("Ferme introuvable : " + ferme.getIdFerme()));

        boolean doublonCode = fermeDAO.findAll().stream()
                .anyMatch(f -> !Objects.equals(f.getIdFerme(), ferme.getIdFerme())
                        && f.getCodeFerme() != null
                        && f.getCodeFerme().equalsIgnoreCase(ferme.getCodeFerme().trim()));
        if (doublonCode) {
            throw new IllegalStateException("Le code de ferme " + ferme.getCodeFerme() + " est déjà utilisé.");
        }

        ferme.setDateCreation(existante.getDateCreation());
        return fermeDAO.update(ferme);
    }

    public boolean desactiverFerme(Long idFerme, Role role) {
        requireAdmin(role);
        Objects.requireNonNull(idFerme, "L'identifiant de la ferme est obligatoire.");
        fermeDAO.findById(idFerme)
                .orElseThrow(() -> new IllegalArgumentException("Ferme introuvable : " + idFerme));
        return fermeDAO.deactivate(idFerme);
    }

    public List<Ferme> consulterFermes(Role role, Long idFermeUtilisateur) {
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        return switch (role) {
            case ADMINISTRATEUR, RH, COMPTABLE -> fermeDAO.findAll();
            case RESPONSABLE -> {
                if (idFermeUtilisateur == null) {
                    throw new IllegalStateException("Aucune ferme associée au Responsable.");
                }
                yield fermeDAO.findById(idFermeUtilisateur).map(List::of).orElse(List.of());
            }
        };
    }

    public void attribuerResponsablePrincipal(Long idFerme, Long idNouveauResponsable, Role role) {
        requireAdmin(role);
        Objects.requireNonNull(idFerme, "L'identifiant de la ferme est obligatoire.");
        Objects.requireNonNull(idNouveauResponsable, "L'identifiant du Responsable est obligatoire.");

        Ferme ferme = fermeDAO.findById(idFerme)
                .orElseThrow(() -> new IllegalArgumentException("Ferme introuvable : " + idFerme));
        if (!"ACTIVE".equals(ferme.getStatut())) {
            throw new IllegalStateException("Impossible d'affecter un Responsable à une ferme inactive.");
        }

        boolean previousAutoCommit = true;
        Throwable transactionFailure = null;
        try {
            previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            Utilisateur candidat = utilisateurDAO.findById(idNouveauResponsable, connection)
                    .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable : " + idNouveauResponsable));

            if (candidat.getRole() != Role.RESPONSABLE || !"ACTIF".equals(candidat.getStatut())) {
                throw new IllegalStateException("L'utilisateur sélectionné doit être un RESPONSABLE actif.");
            }

            Optional<Utilisateur> actuel = utilisateurDAO.findResponsableActifByFermeId(idFerme, connection);
            if (actuel.isPresent() && !Objects.equals(actuel.get().getIdUtilisateur(), idNouveauResponsable)) {
                utilisateurDAO.assignFerme(actuel.get().getIdUtilisateur(), null, connection);
            }

            utilisateurDAO.assignFerme(idNouveauResponsable, idFerme, connection);
            connection.commit();
        } catch (SQLException e) {
            RuntimeException failure = new RuntimeException(
                    "Erreur transactionnelle lors de l'attribution du Responsable.", e);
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

    private void requireAdmin(Role role) {
        if (role != Role.ADMINISTRATEUR) {
            throw new SecurityException("Accès refusé : opération réservée à l'ADMINISTRATEUR.");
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
