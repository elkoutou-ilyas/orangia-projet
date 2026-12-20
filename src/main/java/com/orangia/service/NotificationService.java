package com.orangia.service;

import com.orangia.dao.interfaces.NotificationDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Notification;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class NotificationService {

    public record DestinataireOption(
            Long idUtilisateur,
            String nomComplet,
            Role role,
            Long idFerme,
            String identifiant
    ) {
    }

    private final NotificationDAO notificationDAO;
    private final UtilisateurDAO utilisateurDAO;

    public NotificationService(NotificationDAO notificationDAO) {
        this(notificationDAO, null);
    }

    public NotificationService(NotificationDAO notificationDAO, UtilisateurDAO utilisateurDAO) {
        if (notificationDAO == null) {
            throw new IllegalArgumentException(
                    "NotificationDAO ne peut pas être null.");
        }
        this.notificationDAO = notificationDAO;
        this.utilisateurDAO = utilisateurDAO;
    }

    /**
     * Liste les utilisateurs actifs pouvant recevoir une notification.
     */
    public List<DestinataireOption> listerDestinatairesDisponibles(Long idUtilisateurCourant) {
        if (utilisateurDAO == null) {
            return List.of();
        }
        try {
            return utilisateurDAO.findAll().stream()
                    .filter(u -> "ACTIF".equalsIgnoreCase(u.getStatut()))
                    .filter(u -> idUtilisateurCourant == null || !idUtilisateurCourant.equals(u.getIdUtilisateur()))
                    .map(u -> {
                        String prenom = u.getPrenom() == null ? "" : u.getPrenom().trim();
                        String nom = u.getNom() == null ? "" : u.getNom().trim();
                        String complet = (prenom + " " + nom).trim();
                        if (complet.isEmpty()) {
                            complet = Objects.toString(u.getIdentifiant(), "Utilisateur #" + u.getIdUtilisateur());
                        }
                        return new DestinataireOption(
                                u.getIdUtilisateur(),
                                complet,
                                u.getRole(),
                                u.getIdFerme(),
                                u.getIdentifiant()
                        );
                    })
                    .sorted(Comparator
                            .comparing((DestinataireOption d) -> d.role() == null ? "" : d.role().name())
                            .thenComparing(DestinataireOption::nomComplet, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors du chargement des destinataires.", e);
        }
    }

    /**
     * Créer une notification système ou directe pour un utilisateur.
     */
    public Notification creerNotification(
            Long idUtilisateur,
            String titre,
            String message,
            String typeNotification) {
        return creerNotification(null, idUtilisateur, titre, message, typeNotification);
    }

    /**
     * Créer une notification adressée à un utilisateur avec traçabilité de l'expéditeur.
     */
    public Notification creerNotification(
            Long idExpediteur,
            Long idUtilisateur,
            String titre,
            String message,
            String typeNotification) {

        if (idUtilisateur == null || idUtilisateur <= 0) {
            throw new IllegalArgumentException(
                    "Identifiant utilisateur invalide.");
        }
        if (idExpediteur != null && idExpediteur <= 0) {
            throw new IllegalArgumentException(
                    "Identifiant expéditeur invalide.");
        }

        validerContenu(titre, message, typeNotification);

        Notification notification = new Notification();
        notification.setIdUtilisateur(idUtilisateur);
        notification.setIdExpediteur(idExpediteur);
        notification.setTitre(titre.trim());
        notification.setMessage(message.trim());
        notification.setTypeNotification(typeNotification.trim().toUpperCase(java.util.Locale.ROOT));
        notification.setLu(false);

        return notificationDAO.save(notification);
    }

    /**
     * Envoie une notification créée par un utilisateur à un ou plusieurs destinataires.
     */
    public List<Notification> envoyerNotification(
            Long idExpediteur,
            List<Long> destinatairesIds,
            String titre,
            String message,
            String typeNotification) {

        verifierIdentifiant(idExpediteur, "expéditeur");
        if (destinatairesIds == null || destinatairesIds.isEmpty()) {
            throw new IllegalArgumentException("Sélectionnez au moins un destinataire.");
        }
        validerContenu(titre, message, typeNotification);

        Set<Long> uniques = new LinkedHashSet<>();
        for (Long id : destinatairesIds) {
            if (id != null && id > 0) {
                uniques.add(id);
            }
        }
        if (uniques.isEmpty()) {
            throw new IllegalArgumentException("Aucun destinataire valide sélectionné.");
        }

        List<Notification> envoyees = new ArrayList<>(uniques.size());
        for (Long idDestinataire : uniques) {
            envoyees.add(creerNotification(idExpediteur, idDestinataire, titre, message, typeNotification));
        }
        return envoyees;
    }

    /**
     * Rechercher une notification par son identifiant.
     */
    public Optional<Notification> rechercherParId(Long idNotification) {
        verifierIdentifiant(idNotification, "notification");
        return notificationDAO.findById(idNotification);
    }

    /**
     * Afficher toutes les notifications reçues par un utilisateur.
     */
    public List<Notification> listerParUtilisateur(Long idUtilisateur) {
        verifierIdentifiant(idUtilisateur, "utilisateur");
        return notificationDAO.findByDestinataireId(idUtilisateur);
    }

    /**
     * Afficher les notifications non lues d'un utilisateur.
     */
    public List<Notification> listerNonLues(Long idUtilisateur) {
        verifierIdentifiant(idUtilisateur, "utilisateur");
        return notificationDAO.findUnreadByDestinataireId(idUtilisateur);
    }

    /**
     * Afficher les notifications envoyées par un utilisateur.
     */
    public List<Notification> listerEnvoyeesParUtilisateur(Long idExpediteur) {
        verifierIdentifiant(idExpediteur, "expéditeur");
        return notificationDAO.findByExpediteurId(idExpediteur);
    }

    /**
     * Marquer une notification comme lue.
     */
    public void marquerCommeLue(
            Long idNotification,
            Long idUtilisateur) {

        verifierIdentifiant(idNotification, "notification");
        verifierIdentifiant(idUtilisateur, "utilisateur");

        Notification notification = notificationDAO
                .findById(idNotification)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Notification introuvable."));

        if (!idUtilisateur.equals(notification.getIdUtilisateur())) {
            throw new SecurityException(
                    "Cette notification ne vous appartient pas.");
        }

        if (!notification.isLu()) {
            notificationDAO.markAsRead(idNotification);
        }
    }

    /**
     * Marquer toutes les notifications non lues d'un utilisateur comme lues.
     */
    public void marquerToutesCommeLues(Long idUtilisateur) {
        verifierIdentifiant(idUtilisateur, "utilisateur");
        notificationDAO.markAllAsRead(idUtilisateur);
    }

    /**
     * Compter les notifications non lues.
     */
    public int compterNonLues(Long idUtilisateur) {
        return listerNonLues(idUtilisateur).size();
    }

    private void validerContenu(String titre, String message, String typeNotification) {
        if (titre == null || titre.isBlank()) {
            throw new IllegalArgumentException("Le titre est obligatoire.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Le message est obligatoire.");
        }
        if (typeNotification == null || typeNotification.isBlank()) {
            throw new IllegalArgumentException("Le type de notification est obligatoire.");
        }
    }

    private void verifierIdentifiant(Long id, String nom) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Identifiant " + nom + " invalide.");
        }
    }
}
