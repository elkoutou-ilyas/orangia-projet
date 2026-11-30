package com.orangia.service;

import com.orangia.dao.impl.DemandeDepenseDAOImpl;
import com.orangia.dao.impl.DepenseDAOImpl;
import com.orangia.dao.impl.DocumentDAOImpl;
import com.orangia.dao.impl.ExpeditionDAOImpl;
import com.orangia.dao.impl.FichePresenceDAOImpl;
import com.orangia.dao.impl.PaiementExpeditionDAOImpl;
import com.orangia.dao.impl.UtilisateurDAOImpl;
import com.orangia.dao.interfaces.DemandeDepenseDAO;
import com.orangia.dao.interfaces.DepenseDAO;
import com.orangia.dao.interfaces.DocumentDAO;
import com.orangia.dao.interfaces.ExpeditionDAO;
import com.orangia.dao.interfaces.FichePresenceDAO;
import com.orangia.dao.interfaces.PaiementExpeditionDAO;
import com.orangia.dao.interfaces.UtilisateurDAO;
import com.orangia.exception.AuthenticationException;
import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Depense;
import com.orangia.model.Document;
import com.orangia.model.Expedition;
import com.orangia.model.FichePresence;
import com.orangia.model.PaiementExpedition;
import com.orangia.model.Role;
import com.orangia.model.Utilisateur;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Règles métier et stockage contrôlé des documents (table {@code DOCUMENT}).
 *
 * <p>Les fichiers sont copiés dans un répertoire distinct du code source
 * ({@code ~/orangia/documents} par défaut) ; la base ne conserve que les
 * métadonnées et le chemin de stockage. Aucune suppression physique n'est
 * exposée : les documents liés à des opérations historiques sont conservés.</p>
 *
 * <p>Les autorisations dépendent de l'entité associée : le Responsable est
 * limité à sa ferme et n'accède jamais aux dépenses/paiements, le Comptable a
 * une portée financière globale, RH gère les documents RH, et
 * l'Administrateur est seulement supervisateur en lecture.</p>
 */
public class DocumentService {

    private static final String STATUT_ACTIF = "ACTIF";

    private static final Set<String> TYPES_OPERATION_AUTORISES = Set.of(
            "EXPEDITION", "FICHE_PRESENCE", "DEMANDE_CORRECTION",
            "DEMANDE_DEPENSE", "DEPENSE", "PAIEMENT_EXPEDITION",
            "PAIEMENT_SALAIRE", "CIN_OUVRIER", "CONTRAT_OUVRIER",
            "PHOTO_PROFIL", "RAPPORT_GENERE");

    private static final Set<String> EXTENSIONS_AUTORISEES =
            Set.of("pdf", "png", "jpg", "jpeg", "csv");

    private static final Set<String> TYPES_RESPONSABLE = Set.of(
            "EXPEDITION", "DEMANDE_DEPENSE", "FICHE_PRESENCE");

    private static final Set<String> TYPES_RH = Set.of(
            "FICHE_PRESENCE", "DEMANDE_CORRECTION", "CIN_OUVRIER",
            "CONTRAT_OUVRIER", "PHOTO_PROFIL", "PAIEMENT_SALAIRE",
            "RAPPORT_GENERE");

    private static final Map<String, String> MIME_PAR_EXTENSION = Map.of(
            "pdf", "application/pdf",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "csv", "text/csv");

    private final DocumentDAO documentDAO;
    private final UtilisateurDAO utilisateurDAO;
    private final ExpeditionDAO expeditionDAO;
    private final DemandeDepenseDAO demandeDAO;
    private final DepenseDAO depenseDAO;
    private final PaiementExpeditionDAO paiementDAO;
    private final FichePresenceDAO ficheDAO;
    private final Path repertoireStockage;

    public DocumentService() {
        this(Paths.get(System.getProperty("user.home"), "orangia", "documents"));
    }

    public DocumentService(Path repertoireStockage) {
        this(new DocumentDAOImpl(), new UtilisateurDAOImpl(), new ExpeditionDAOImpl(),
                new DemandeDepenseDAOImpl(), new DepenseDAOImpl(),
                new PaiementExpeditionDAOImpl(), new FichePresenceDAOImpl(),
                repertoireStockage);
    }

    public DocumentService(DocumentDAO documentDAO, UtilisateurDAO utilisateurDAO,
                           ExpeditionDAO expeditionDAO, DemandeDepenseDAO demandeDAO,
                           DepenseDAO depenseDAO, PaiementExpeditionDAO paiementDAO,
                           FichePresenceDAO ficheDAO, Path repertoireStockage) {
        this.documentDAO = Objects.requireNonNull(documentDAO, "documentDAO");
        this.utilisateurDAO = Objects.requireNonNull(utilisateurDAO, "utilisateurDAO");
        this.expeditionDAO = Objects.requireNonNull(expeditionDAO, "expeditionDAO");
        this.demandeDAO = Objects.requireNonNull(demandeDAO, "demandeDAO");
        this.depenseDAO = Objects.requireNonNull(depenseDAO, "depenseDAO");
        this.paiementDAO = Objects.requireNonNull(paiementDAO, "paiementDAO");
        this.ficheDAO = Objects.requireNonNull(ficheDAO, "ficheDAO");
        this.repertoireStockage = Objects.requireNonNull(
                repertoireStockage, "repertoireStockage").toAbsolutePath().normalize();
    }

    /**
     * Copie un fichier dans le stockage contrôlé et enregistre ses métadonnées.
     */
    public Document attachDocument(Long idUtilisateur, Path fichierSource,
                                   String typeDocument, String typeOperation,
                                   Long idOperation) {
        Utilisateur acteur = requireUser(idUtilisateur);
        String type = normaliserTypeOperation(typeOperation);
        requireId(idOperation, "Identifiant entité");
        verifierAcces(acteur, type, idOperation, true);

        if (fichierSource == null || !Files.isRegularFile(fichierSource)) {
            throw new BusinessException("Fichier source introuvable.");
        }
        String nomOriginal = fichierSource.getFileName().toString();
        String extension = extraireExtension(nomOriginal);
        String libelleDocument = requireText(typeDocument, "Type de document");
        if (libelleDocument.length() > 100) {
            throw new BusinessException("Type de document trop long.");
        }

        Path destination = construireCheminDestination(type, idOperation, extension);
        long taille;
        try {
            taille = Files.size(fichierSource);
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire la taille du fichier.", e);
        }

        Document document = new Document();
        document.setIdDocument(null);
        document.setTypeDocument(libelleDocument);
        document.setNomFichier(nomOriginal);
        document.setCheminFichier(destination.toString());
        document.setExtension(extension);
        document.setTypeMime(MIME_PAR_EXTENSION.get(extension));
        document.setTailleOctets(taille);
        document.setTypeOperation(type);
        document.setIdOperation(idOperation);
        document.setAjoutePar(acteur.getIdUtilisateur());
        document.setDateCreation(LocalDateTime.now());

        try {
            Files.createDirectories(destination.getParent());
            Files.copy(fichierSource, destination);
        } catch (IOException e) {
            throw new BusinessException("Erreur lors du stockage du document.", e);
        }

        try {
            return documentDAO.save(document);
        } catch (RuntimeException e) {
            try {
                Files.deleteIfExists(destination);
            } catch (IOException ignored) {
                // Le fichier orphelin sera traité par une tâche de nettoyage.
            }
            throw e;
        }
    }

    /**
     * Consulte un document et vérifie que son entité associée est autorisée.
     */
    public Optional<Document> getDocumentById(Long idUtilisateur, Long idDocument) {
        Utilisateur acteur = requireUser(idUtilisateur);
        requireId(idDocument, "Identifiant document");
        Optional<Document> document = documentDAO.findById(idDocument);
        if (document.isPresent()) {
            verifierAcces(acteur, document.get().getTypeOperation(),
                    document.get().getIdOperation(), false);
        }
        return document;
    }

    /**
     * Consulte tous les documents visibles pour l'utilisateur.
     */
    public List<Document> getAllDocuments(Long idUtilisateur) {
        Utilisateur acteur = requireUser(idUtilisateur);
        return filtrerDocuments(acteur, documentDAO.findAll());
    }

    /**
     * Consulte les documents d'un type métier dans le périmètre autorisé.
     */
    public List<Document> getDocumentsByType(Long idUtilisateur, String typeDocument) {
        Utilisateur acteur = requireUser(idUtilisateur);
        String type = requireText(typeDocument, "Type de document");
        return filtrerDocuments(acteur, documentDAO.findByType(type));
    }

    /**
     * Consulte les documents rattachés à une entité métier.
     */
    public List<Document> getDocumentsForEntity(Long idUtilisateur, String typeOperation,
                                                Long idOperation) {
        Utilisateur acteur = requireUser(idUtilisateur);
        String type = normaliserTypeOperation(typeOperation);
        requireId(idOperation, "Identifiant entité");
        verifierAcces(acteur, type, idOperation, false);
        return filtrerDocuments(acteur, documentDAO.findByEntite(type, idOperation));
    }

    /**
     * Retourne le chemin du fichier pour consultation, après contrôle du périmètre.
     */
    public Optional<Path> getDocumentPath(Long idUtilisateur, Long idDocument) {
        Optional<Document> document = getDocumentById(idUtilisateur, idDocument);
        if (document.isEmpty() || document.get().getCheminFichier() == null) {
            return Optional.empty();
        }
        Path chemin = Paths.get(document.get().getCheminFichier())
                .toAbsolutePath().normalize();
        if (!chemin.startsWith(repertoireStockage) || !Files.isRegularFile(chemin)) {
            throw new BusinessException("Fichier de document introuvable ou hors stockage.");
        }
        return Optional.of(chemin);
    }

    // ------------------------------------------------------------------
    // Autorisation par entité
    // ------------------------------------------------------------------

    private void verifierAcces(Utilisateur acteur, String typeOperation,
                               Long idOperation, boolean ecriture) {
        Role role = acteur.getRole();
        if (role == null) {
            throw new AuthorizationException("Rôle utilisateur invalide.");
        }
        if (role == Role.ADMINISTRATEUR) {
            if (ecriture) {
                throw new AuthorizationException(
                        "L'Administrateur est superviseur en lecture seule.");
            }
            return;
        }
        if (role == Role.COMPTABLE) {
            if (ecriture) {
                verifierEntiteExiste(typeOperation, idOperation);
            }
            return;
        }
        if (role == Role.RESPONSABLE) {
            if (!TYPES_RESPONSABLE.contains(typeOperation)) {
                throw new AuthorizationException(
                        "Accès refusé à ce type de document pour le Responsable.");
            }
            verifierFermeResponsable(acteur, typeOperation, idOperation, ecriture);
            return;
        }
        if (role == Role.RH) {
            if (!TYPES_RH.contains(typeOperation)) {
                throw new AuthorizationException(
                        "Accès refusé à ce type de document pour RH.");
            }
            if (ecriture && "FICHE_PRESENCE".equals(typeOperation)) {
                verifierEntiteExiste(typeOperation, idOperation);
            }
            return;
        }
        throw new AuthorizationException("Rôle non autorisé aux documents.");
    }

    private void verifierFermeResponsable(Utilisateur acteur, String typeOperation,
                                          Long idOperation, boolean ecriture) {
        if (acteur.getIdFerme() == null || acteur.getIdFerme() <= 0) {
            throw new AuthorizationException("Responsable sans ferme affectée.");
        }
        Long idFerme = switch (typeOperation) {
            case "EXPEDITION" -> expeditionDAO.findById(idOperation)
                    .map(Expedition::getIdFerme).orElse(null);
            case "DEMANDE_DEPENSE" -> demandeDAO.findById(idOperation)
                    .map(DemandeDepense::getIdFerme).orElse(null);
            case "FICHE_PRESENCE" -> ficheDAO.findById(idOperation)
                    .map(FichePresence::getIdFerme).orElse(null);
            default -> null;
        };
        if (idFerme == null) {
            if (ecriture) {
                throw new BusinessException("Entité introuvable : " + idOperation);
            }
            return;
        }
        if (!Objects.equals(idFerme, acteur.getIdFerme())) {
            throw new AuthorizationException("Document hors du périmètre de la ferme.");
        }
    }

    private void verifierEntiteExiste(String typeOperation, Long idOperation) {
        boolean existe = switch (typeOperation) {
            case "EXPEDITION" -> expeditionDAO.findById(idOperation).isPresent();
            case "DEMANDE_DEPENSE" -> demandeDAO.findById(idOperation).isPresent();
            case "DEPENSE" -> depenseDAO.findById(idOperation).isPresent();
            case "PAIEMENT_EXPEDITION" -> paiementDAO.findById(idOperation).isPresent();
            case "FICHE_PRESENCE" -> ficheDAO.findById(idOperation).isPresent();
            default -> true;
        };
        if (!existe) {
            throw new BusinessException(
                    "Entité associée introuvable : " + idOperation);
        }
    }

    private List<Document> filtrerDocuments(Utilisateur acteur, List<Document> documents) {
        List<Document> resultat = new ArrayList<>();
        for (Document document : documents) {
            try {
                verifierAcces(acteur, document.getTypeOperation(),
                        document.getIdOperation(), false);
                resultat.add(document);
            } catch (AuthorizationException ignore) {
                // Document non visible : absent de la liste sans révéler son existence.
            }
        }
        return resultat;
    }

    // ------------------------------------------------------------------
    // Validation et sécurité de chemin
    // ------------------------------------------------------------------

    private Utilisateur requireUser(Long idUtilisateur) {
        if (idUtilisateur == null || idUtilisateur <= 0) {
            throw new AuthenticationException("Utilisateur non authentifié.");
        }
        try {
            Utilisateur acteur = utilisateurDAO.findById(idUtilisateur)
                    .orElseThrow(() -> new AuthenticationException("Session invalide."));
            if (!STATUT_ACTIF.equalsIgnoreCase(acteur.getStatut())) {
                throw new AuthenticationException("Compte utilisateur désactivé.");
            }
            return acteur;
        } catch (SQLException e) {
            throw new DatabaseException(
                    "Erreur lors de la vérification de l'utilisateur", e);
        }
    }

    private static String normaliserTypeOperation(String typeOperation) {
        String type = requireText(typeOperation, "Type d'opération")
                .toUpperCase(Locale.ROOT);
        if (!TYPES_OPERATION_AUTORISES.contains(type)) {
            throw new BusinessException("Type d'opération invalide : " + typeOperation);
        }
        return type;
    }

    private static String extraireExtension(String nomFichier) {
        int point = nomFichier.lastIndexOf('.');
        if (point < 0 || point == nomFichier.length() - 1) {
            throw new BusinessException("Extension du fichier obligatoire.");
        }
        String extension = nomFichier.substring(point + 1).toLowerCase(Locale.ROOT);
        if (!EXTENSIONS_AUTORISEES.contains(extension)) {
            throw new BusinessException("Extension de fichier non autorisée : " + extension);
        }
        return extension;
    }

    private Path construireCheminDestination(String typeOperation, Long idOperation,
                                             String extension) {
        String nom = typeOperation.toLowerCase(Locale.ROOT) + "-" + idOperation + "-"
                + UUID.randomUUID().toString().substring(0, 12) + "." + extension;
        Path destination = repertoireStockage.resolve(typeOperation).resolve(nom)
                .normalize();
        if (!destination.startsWith(repertoireStockage)) {
            throw new BusinessException("Chemin de stockage invalide.");
        }
        return destination;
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
}
