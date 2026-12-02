package com.orangia.service;

import com.orangia.dao.impl.ClientDAOImpl;
import com.orangia.dao.impl.ExpeditionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.ClientDAO;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Client;
import com.orangia.model.Expedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Règles métier relatives aux clients (table {@code CLIENT}).
 *
 * <p>Le Responsable gère les informations opérationnelles et le Comptable les
 * informations générales et financières. Le modèle {@link Client} ne contenant
 * aucun montant, seules les données opérationnelles sont exposées ici. Pour
 * l'historique, les montants des expéditions sont retirés pour toute requête
 * émanant d'un rôle autre que COMPTABLE.</p>
 *
 * <p>L'identité de l'appelant est vérifiée à partir de {@link UtilisateurDAO}.
 * En l'absence de composant {@code security/SessionManager} dans la branche
 * actuelle, le contrôleur doit transmettre l'utilisateur authentifié de sa
 * session ; le Service ne fait pas confiance à un simple identifiant reçu de
 * l'interface.</p>
 */
public class ClientService {

    private static final String STATUT_ACTIF = "ACTIF";
    private static final String STATUT_INACTIF = "INACTIF";
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final ClientDAO clientDAO;
    private final ExpeditionDAO expeditionDAO;
    private final UtilisateurDAO utilisateurDAO;

    public ClientService() {
        this(new ClientDAOImpl(), new ExpeditionDAOImpl(), new UtilisateurDAOImpl());
    }

    public ClientService(ClientDAO clientDAO, ExpeditionDAO expeditionDAO,
                         UtilisateurDAO utilisateurDAO) {
        this.clientDAO = Objects.requireNonNull(clientDAO, "clientDAO");
        this.expeditionDAO = Objects.requireNonNull(expeditionDAO, "expeditionDAO");
        this.utilisateurDAO = Objects.requireNonNull(utilisateurDAO, "utilisateurDAO");
    }

    /**
     * Ajoute un client. Le statut par défaut est ACTIF.
     */
    public Client addClient(Long idUtilisateur, Client client) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE);
        if (client == null) {
            throw new BusinessException("Client obligatoire.");
        }

        Client aEnregistrer = copy(client);
        requireText(aEnregistrer.getCodeClient(), "Code client");
        requireText(aEnregistrer.getNomClient(), "Nom client");
        validateEmail(aEnregistrer.getEmail());

        String statut = aEnregistrer.getStatut();
        if (statut == null || statut.isBlank()) {
            statut = STATUT_ACTIF;
        } else {
            statut = validateStatut(statut);
        }
        aEnregistrer.setStatut(statut);
        aEnregistrer.setIdClient(null);

        return clientDAO.save(aEnregistrer);
    }

    /**
     * Met à jour les informations générales d'un client.
     *
     * <p>Le Responsable ne peut pas modifier le statut : la désactivation passe
     * par {@link #deactivateClient(Long, Long)}. Le Comptable peut le modifier.</p>
     */
    public Client updateClient(Long idUtilisateur, Long idClient, Client modifications) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE);
        requireId(idClient, "Identifiant client");
        if (modifications == null) {
            throw new BusinessException("Modifications obligatoires.");
        }

        Client existant = findClientOrThrow(idClient);
        requireVisibleToResponsable(acteur, existant);
        requireText(modifications.getCodeClient(), "Code client");
        requireText(modifications.getNomClient(), "Nom client");
        validateEmail(modifications.getEmail());

        Client aModifier = copy(existant);
        aModifier.setCodeClient(modifications.getCodeClient().trim());
        aModifier.setNomClient(modifications.getNomClient().trim());
        aModifier.setTelephone(trimToNull(modifications.getTelephone()));
        aModifier.setEmail(trimToNull(modifications.getEmail()));
        aModifier.setAdresse(trimToNull(modifications.getAdresse()));
        aModifier.setVille(trimToNull(modifications.getVille()));
        if (modifications.getNotes() != null) {
            aModifier.setNotes(modifications.getNotes());
        }

        if (acteur.getRole() == Role.COMPTABLE
                && modifications.getStatut() != null
                && !modifications.getStatut().isBlank()) {
            aModifier.setStatut(validateStatut(modifications.getStatut()));
        }

        clientDAO.update(aModifier);
        return aModifier;
    }

    /**
     * Retourne un client par identifiant.
     */
    public Optional<Client> getClientById(Long idUtilisateur, Long idClient) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idClient, "Identifiant client");
        Optional<Client> client = clientDAO.findById(idClient);
        if (client.isPresent() && !isVisibleToResponsable(acteur, client.get())) {
            return Optional.empty();
        }
        return client;
    }

    /**
     * Retourne tous les clients visibles selon le rôle.
     */
    public List<Client> getAllClients(Long idUtilisateur) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        List<Client> resultat = new ArrayList<>();
        for (Client client : clientDAO.findAll()) {
            if (isVisibleToResponsable(acteur, client)) {
                resultat.add(client);
            }
        }
        return resultat;
    }

    /**
     * Recherche des clients par nom, dans le périmètre autorisé.
     */
    public List<Client> searchClients(Long idUtilisateur, String nom) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        String critere = requireText(nom, "Critère de recherche");
        List<Client> resultat = new ArrayList<>();
        for (Client client : clientDAO.findByNom(critere)) {
            if (isVisibleToResponsable(acteur, client)) {
                resultat.add(client);
            }
        }
        return resultat;
    }

    /**
     * Désactive un client sans suppression physique : les clients liés à des
     * opérations historiques sont ainsi conservés.
     */
    public void deactivateClient(Long idUtilisateur, Long idClient) {
        Utilisateur acteur = requireUser(idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE);
        requireId(idClient, "Identifiant client");
        Client existant = findClientOrThrow(idClient);
        requireVisibleToResponsable(acteur, existant);
        clientDAO.deactivate(idClient);
    }

    /**
     * Historique des expéditions d'un client.
     *
     * <p>Le Responsable est limité à sa ferme et ne reçoit jamais les montants.
     * L'Administrateur, en supervision, reçoit également une version sans
     * données financières. Seul le Comptable accède aux montants.</p>
     */
    public List<Expedition> getClientOperationHistory(Long idUtilisateur, Long idClient) {
        Utilisateur acteur = requireUser(
                idUtilisateur, Role.RESPONSABLE, Role.COMPTABLE, Role.ADMINISTRATEUR);
        requireId(idClient, "Identifiant client");
        findClientOrThrow(idClient);

        List<Expedition> resultat = new ArrayList<>();
        for (Expedition expedition : expeditionDAO.findByClientId(idClient)) {
            if (acteur.getRole() == Role.RESPONSABLE
                    && !Objects.equals(expedition.getIdFerme(), acteur.getIdFerme())) {
                continue;
            }
            resultat.add(acteur.getRole() == Role.COMPTABLE
                    ? expedition : withoutFinancialData(expedition));
        }
        return resultat;
    }

    // ------------------------------------------------------------------
    // Sécurité et validation
    // ------------------------------------------------------------------

    private Utilisateur requireUser(Long idUtilisateur, Role... rolesAutorises) {
        if (idUtilisateur == null || idUtilisateur <= 0) {
            throw new AuthenticationException("Utilisateur non authentifié.");
        }
        try {
            Utilisateur acteur = utilisateurDAO.findById(idUtilisateur)
                    .orElseThrow(() -> new AuthenticationException("Session invalide."));
            if (!STATUT_ACTIF.equalsIgnoreCase(acteur.getStatut())) {
                throw new AuthenticationException("Compte utilisateur désactivé.");
            }
            if (acteur.getRole() == null || !isAllowed(acteur.getRole(), rolesAutorises)) {
                throw new AuthorizationException("Accès refusé pour le rôle courant.");
            }
            if (acteur.getRole() == Role.RESPONSABLE && acteur.getIdFerme() == null) {
                throw new AuthorizationException("Responsable sans ferme affectée.");
            }
            return acteur;
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la vérification de l'utilisateur", e);
        }
    }

    private static boolean isAllowed(Role role, Role... rolesAutorises) {
        for (Role autorise : rolesAutorises) {
            if (autorise == role) {
                return true;
            }
        }
        return false;
    }

    private Client findClientOrThrow(Long idClient) {
        return clientDAO.findById(idClient).orElseThrow(
                () -> new BusinessException("Client introuvable : " + idClient));
    }

    /**
     * Un client n'est visible d'un Responsable que s'il apparaît dans au moins
     * une expédition de sa ferme. Les autres rôles ont une portée globale.
     */
    private boolean isVisibleToResponsable(Utilisateur acteur, Client client) {
        if (acteur.getRole() != Role.RESPONSABLE) {
            return true;
        }
        return expeditionDAO.findByClientId(client.getIdClient()).stream()
                .anyMatch(expedition -> Objects.equals(
                        expedition.getIdFerme(), acteur.getIdFerme()));
    }

    private void requireVisibleToResponsable(Utilisateur acteur, Client client) {
        if (!isVisibleToResponsable(acteur, client)) {
            throw new AuthorizationException("Client hors du périmètre de la ferme.");
        }
    }

    private static void requireId(Long id, String libelle) {
        if (id == null || id <= 0) {
            throw new BusinessException(libelle + " obligatoire.");
        }
    }

    private static String requireText(String valeur, String libelle) {
        if (valeur == null || valeur.isBlank()) {
            throw new BusinessException(libelle + " obligatoire.");
        }
        return valeur.trim();
    }

    private static String trimToNull(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        return valeur.trim();
    }

    private static String validateStatut(String statut) {
        String normalise = statut.trim().toUpperCase(Locale.ROOT);
        if (!STATUT_ACTIF.equals(normalise) && !STATUT_INACTIF.equals(normalise)) {
            throw new BusinessException("Statut client invalide : " + statut);
        }
        return normalise;
    }

    private static void validateEmail(String email) {
        if (email != null && !email.isBlank() && !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new BusinessException("Adresse e-mail invalide.");
        }
    }

    private static Client copy(Client source) {
        Client copie = new Client();
        copie.setIdClient(source.getIdClient());
        copie.setCodeClient(source.getCodeClient());
        copie.setNomClient(source.getNomClient());
        copie.setTelephone(source.getTelephone());
        copie.setEmail(source.getEmail());
        copie.setAdresse(source.getAdresse());
        copie.setVille(source.getVille());
        copie.setNotes(source.getNotes());
        copie.setStatut(source.getStatut());
        return copie;
    }

    private static Expedition withoutFinancialData(Expedition source) {
        Expedition copie = new Expedition();
        copie.setIdExpedition(source.getIdExpedition());
        copie.setIdFerme(source.getIdFerme());
        copie.setIdClient(source.getIdClient());
        copie.setReference(source.getReference());
        copie.setDateExpedition(source.getDateExpedition());
        copie.setQuantiteKg(source.getQuantiteKg());
        copie.setStatut(source.getStatut());
        copie.setMotifRefus(source.getMotifRefus());
        copie.setConfirmePar(source.getConfirmePar());
        copie.setMotifAnnulation(source.getMotifAnnulation());
        copie.setAnnulePar(source.getAnnulePar());
        copie.setDateAnnulation(source.getDateAnnulation());
        copie.setCreePar(source.getCreePar());
        copie.setDateCreation(source.getDateCreation());
        copie.setDateModification(source.getDateModification());
        copie.setNumeroVersion(source.getNumeroVersion());
        copie.setIdDocumentBonLivraison(source.getIdDocumentBonLivraison());
        copie.setObservation(source.getObservation());
        return copie;
    }
}
