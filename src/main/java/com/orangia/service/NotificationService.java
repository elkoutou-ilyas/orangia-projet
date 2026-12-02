
package com.orangia.service;

import com.orangia.dao.interfaces.NotificationDAO;
import com.orangia.model.Notification;

import java.util.List;
import java.util.Optional;

public class NotificationService {

    private final NotificationDAO notificationDAO;

    public NotificationService(NotificationDAO notificationDAO) {
        if (notificationDAO == null) {
            throw new IllegalArgumentException(
                    "NotificationDAO ne peut pas être null.");
        }
        this.notificationDAO = notificationDAO;
    }

    /**
     * Créer une notification pour un utilisateur.
     */
    public Notification creerNotification(
            Long idUtilisateur,
            String titre,
            String message,
            String typeNotification) {

        if (idUtilisateur == null || idUtilisateur <= 0) {
            throw new IllegalArgumentException(
                    "Identifiant utilisateur invalide.");
        }

        if (titre == null || titre.isBlank()) {
            throw new IllegalArgumentException(
                    "Le titre est obligatoire.");
        }

        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException(
                    "Le message est obligatoire.");
        }

        if (typeNotification == null || typeNotification.isBlank()) {
            throw new IllegalArgumentException(
                    "Le type de notification est obligatoire.");
        }

        Notification notification = new Notification();
        notification.setIdUtilisateur(idUtilisateur);
        notification.setTitre(titre.trim());
        notification.setMessage(message.trim());
        notification.setTypeNotification(typeNotification.trim());
        notification.setLu(false);

        return notificationDAO.save(notification);
    }

    /**
     * Rechercher une notification par son identifiant.
     */
    public Optional<Notification> rechercherParId(Long idNotification) {

        verifierIdentifiant(idNotification, "notification");

        return notificationDAO.findById(idNotification);
    }

    /**
     * Afficher toutes les notifications d'un utilisateur.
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
     * Compter les notifications non lues.
     */
    public int compterNonLues(Long idUtilisateur) {

        return listerNonLues(idUtilisateur).size();
    }

    private void verifierIdentifiant(Long id, String nom) {

        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "Identifiant " + nom + " invalide.");
        }
    }
}
