package com.orangia.security;

import com.orangia.exception.AuthenticationException;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Gestionnaire de la session applicative courante.
 *
 * <p>La session est représentée par un objet immuable {@link UserSession} qui ne
 * contient jamais ni mot de passe, ni code alphanumérique, ni leurs hashes.</p>
 */
public class SessionManager {

    private volatile UserSession currentSession;

    /**
     * Représentation immuable et sans secrets de l'utilisateur authentifié.
     */
    public record UserSession(
            Long idUtilisateur,
            String identifiant,
            Role role,
            Long idFerme,
            String statut,
            String nom,
            String prenom,
            OffsetDateTime dateConnexion
    ) {
        public UserSession {
            Objects.requireNonNull(idUtilisateur, "idUtilisateur obligatoire");
            Objects.requireNonNull(identifiant, "identifiant obligatoire");
            Objects.requireNonNull(role, "role obligatoire");
            Objects.requireNonNull(statut, "statut obligatoire");
            Objects.requireNonNull(dateConnexion, "dateConnexion obligatoire");
        }
    }

    /**
     * Ouvre une session à partir d'un compte déjà authentifié et validé.
     * Aucun secret ni hash n'est copié dans la session.
     */
    public synchronized UserSession openSession(Utilisateur utilisateur, OffsetDateTime dateConnexion) {
        if (utilisateur == null) {
            throw new IllegalArgumentException("Utilisateur obligatoire pour ouvrir une session.");
        }
        UserSession session = new UserSession(
                utilisateur.getIdUtilisateur(),
                utilisateur.getIdentifiant(),
                utilisateur.getRole(),
                utilisateur.getIdFerme(),
                utilisateur.getStatut(),
                utilisateur.getNom(),
                utilisateur.getPrenom(),
                dateConnexion != null ? dateConnexion : OffsetDateTime.now()
        );
        this.currentSession = session;
        return session;
    }

    public Optional<UserSession> getCurrentSession() {
        return Optional.ofNullable(currentSession);
    }

    public UserSession requireSession() {
        UserSession session = this.currentSession;
        if (session == null) {
            throw new AuthenticationException("Aucune session utilisateur active. Veuillez vous connecter.");
        }
        return session;
    }

    public boolean isAuthenticated() {
        return this.currentSession != null;
    }

    public synchronized void invalidate() {
        this.currentSession = null;
    }
}
