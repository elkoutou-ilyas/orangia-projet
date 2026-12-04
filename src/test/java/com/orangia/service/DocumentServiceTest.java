package com.orangia.service;

import com.orangia.exception.AuthorizationException;
import com.orangia.exception.BusinessException;
import com.orangia.exception.DatabaseException;
import com.orangia.model.DemandeDepense;
import com.orangia.model.Depense;
import com.orangia.model.Document;
import com.orangia.model.PaiementExpedition;
import com.orangia.model.Role;
import com.orangia.service.support.InMemoryDaos.FakeDemandeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeDepenseDAO;
import com.orangia.service.support.InMemoryDaos.FakeDocumentDAO;
import com.orangia.service.support.InMemoryDaos.FakeExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakeFichePresenceDAO;
import com.orangia.service.support.InMemoryDaos.FakePaiementExpeditionDAO;
import com.orangia.service.support.InMemoryDaos.FakeUtilisateurDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static com.orangia.service.support.TestData.FERME_A;
import static com.orangia.service.support.TestData.FERME_B;
import static com.orangia.service.support.TestData.expedition;
import static com.orangia.service.support.TestData.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sprint 4 - Membre 6 : association des documents aux entités, stockage contrôlé et permissions. */
class DocumentServiceTest {

    private FakeUtilisateurDAO users;
    private FakeDocumentDAO documents;
    private FakeExpeditionDAO expeditions;
    private FakeDemandeDepenseDAO demandes;
    private FakeDepenseDAO depenses;
    private FakePaiementExpeditionDAO paiements;

    private Long comptable;
    private Long responsableA;
    private Long rh;
    private Long admin;
    private Long expA;
    private Long expB;
    private Long demandeA;
    private Long depenseId;
    private Long paiementId;

    private Path stockage;
    private Path sources;
    private DocumentService service;

    @BeforeEach
    void setUp(@TempDir Path tmp) throws IOException {
        users = new FakeUtilisateurDAO();
        documents = new FakeDocumentDAO();
        expeditions = new FakeExpeditionDAO();
        demandes = new FakeDemandeDepenseDAO();
        depenses = new FakeDepenseDAO();
        paiements = new FakePaiementExpeditionDAO();

        stockage = tmp.resolve("stockage");
        sources = tmp.resolve("sources");
        Files.createDirectories(sources);

        service = new DocumentService(documents, users, expeditions, demandes, depenses,
                paiements, new FakeFichePresenceDAO(), stockage);

        comptable = users.add(user(Role.COMPTABLE, null, "ACTIF")).getIdUtilisateur();
        responsableA = users.add(user(Role.RESPONSABLE, FERME_A, "ACTIF")).getIdUtilisateur();
        rh = users.add(user(Role.RH, null, "ACTIF")).getIdUtilisateur();
        admin = users.add(user(Role.ADMINISTRATEUR, null, "ACTIF")).getIdUtilisateur();

        expA = expeditions.save(expedition(FERME_A, 1L, "CONFIRMEE", "100")).getIdExpedition();
        expB = expeditions.save(expedition(FERME_B, 1L, "CONFIRMEE", "100")).getIdExpedition();

        DemandeDepense dem = new DemandeDepense();
        dem.setIdFerme(FERME_A);
        dem.setStatut("EN_ATTENTE");
        demandeA = demandes.save(dem).getIdDemande();

        Depense dep = new Depense();
        dep.setIdFerme(FERME_A);
        depenseId = depenses.save(dep).getIdDepense();

        PaiementExpedition pay = new PaiementExpedition();
        pay.setIdExpedition(expA);
        paiementId = paiements.save(pay).getIdPaiement();
    }

    private Path fichier(String nom) throws IOException {
        Path p = sources.resolve(nom);
        Files.write(p, "contenu de test".getBytes(StandardCharsets.UTF_8));
        return p;
    }

    private long nombreDeFichiersStockes() throws IOException {
        if (!Files.exists(stockage)) {
            return 0;
        }
        try (Stream<Path> s = Files.walk(stockage)) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    // ---------------- Association aux entités ----------------

    @Test
    @DisplayName("Un document est copié dans le stockage contrôlé et ses métadonnées enregistrées")
    void rattachementAvecStockageControle() throws IOException {
        Document doc = service.attachDocument(comptable, fichier("bon.pdf"), "Bon de livraison",
                "expedition", expA);

        assertNotNull(doc.getIdDocument());
        assertEquals("EXPEDITION", doc.getTypeOperation());
        assertEquals(expA, doc.getIdOperation());
        assertEquals("pdf", doc.getExtension());
        assertEquals("application/pdf", doc.getTypeMime());
        assertEquals("bon.pdf", doc.getNomFichier());
        assertEquals(comptable, doc.getAjoutePar());
        assertEquals(Files.size(sources.resolve("bon.pdf")), doc.getTailleOctets().longValue());

        Path copie = Path.of(doc.getCheminFichier());
        assertTrue(Files.isRegularFile(copie));
        assertTrue(copie.toAbsolutePath().normalize().startsWith(stockage.toAbsolutePath().normalize()));
        // le fichier source d'origine reste intact
        assertTrue(Files.isRegularFile(sources.resolve("bon.pdf")));
    }

    @Test
    @DisplayName("Association aux entités : expédition, demande, dépense, paiement")
    void associationAuxEntitesConcernees() throws IOException {
        service.attachDocument(comptable, fichier("a.pdf"), "BL", "EXPEDITION", expA);
        service.attachDocument(comptable, fichier("b.pdf"), "Devis", "DEMANDE_DEPENSE", demandeA);
        service.attachDocument(comptable, fichier("c.png"), "Facture", "DEPENSE", depenseId);
        service.attachDocument(comptable, fichier("d.jpg"), "Reçu", "PAIEMENT_EXPEDITION", paiementId);

        assertEquals(1, service.getDocumentsForEntity(comptable, "EXPEDITION", expA).size());
        assertEquals(1, service.getDocumentsForEntity(comptable, "DEMANDE_DEPENSE", demandeA).size());
        assertEquals(1, service.getDocumentsForEntity(comptable, "DEPENSE", depenseId).size());
        assertEquals(1, service.getDocumentsForEntity(comptable, "PAIEMENT_EXPEDITION", paiementId).size());
        assertEquals(0, service.getDocumentsForEntity(comptable, "EXPEDITION", expB).size());
        assertEquals(4, service.getAllDocuments(comptable).size());
        assertEquals(1, service.getDocumentsByType(comptable, "Facture").size());
    }

    @Test
    void entiteInexistanteRefusee() throws IOException {
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("x.pdf"), "BL", "EXPEDITION", 9999L));
        assertEquals(0, documents.store.size());
        assertEquals(0, nombreDeFichiersStockes());
    }

    @Test
    void typeOperationInvalideRefuse() throws IOException {
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("x.pdf"), "BL", "VOITURE", 1L));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("x.pdf"), "BL", " ", 1L));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("x.pdf"), "BL", "EXPEDITION", null));
    }

    // ---------------- Validation du fichier ----------------

    @Test
    @DisplayName("Extensions interdites (.exe, .sh, sans extension) et fichier absent refusés")
    void validationDuFichier() throws IOException {
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("virus.exe"), "BL", "EXPEDITION", expA));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("script.sh"), "BL", "EXPEDITION", expA));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("sansextension"), "BL", "EXPEDITION", expA));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, sources.resolve("absent.pdf"), "BL", "EXPEDITION", expA));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, null, "BL", "EXPEDITION", expA));
        assertThrows(BusinessException.class,
                () -> service.attachDocument(comptable, fichier("ok.pdf"), "  ", "EXPEDITION", expA));
        assertEquals(0, documents.store.size());
        assertEquals(0, nombreDeFichiersStockes());
    }

    @Test
    void extensionsAutoriseesAcceptees() throws IOException {
        String[] noms = {"a.pdf", "b.png", "c.jpg", "d.jpeg", "e.csv", "F.PDF"};
        for (String nom : noms) {
            Document d = service.attachDocument(comptable, fichier(nom), "Divers", "EXPEDITION", expA);
            assertEquals(nom.substring(nom.lastIndexOf('.') + 1).toLowerCase(), d.getExtension());
        }
    }

    @Test
    @DisplayName("Si l'enregistrement en base échoue, le fichier copié est supprimé (pas d'orphelin)")
    void nettoyageSiEchecBase() throws IOException {
        documents.failOnSave = true;
        assertThrows(DatabaseException.class,
                () -> service.attachDocument(comptable, fichier("bon.pdf"), "BL", "EXPEDITION", expA));
        assertEquals(0, nombreDeFichiersStockes());
    }

    // ---------------- Permissions ----------------

    @Test
    @DisplayName("Un Responsable rattache un document à une expédition de SA ferme uniquement")
    void responsableLimiteASaFerme() throws IOException {
        Document ok = service.attachDocument(responsableA, fichier("bl.pdf"), "BL", "EXPEDITION", expA);
        assertNotNull(ok.getIdDocument());

        assertThrows(AuthorizationException.class,
                () -> service.attachDocument(responsableA, fichier("bl2.pdf"), "BL", "EXPEDITION", expB));
    }

    @Test
    @DisplayName("Un Responsable n'accède jamais aux documents financiers (dépenses, paiements)")
    void responsableSansAccesFinancier() throws IOException {
        service.attachDocument(comptable, fichier("facture.pdf"), "Facture", "DEPENSE", depenseId);
        service.attachDocument(comptable, fichier("recu.pdf"), "Reçu", "PAIEMENT_EXPEDITION", paiementId);
        service.attachDocument(comptable, fichier("bl.pdf"), "BL", "EXPEDITION", expA);

        assertThrows(AuthorizationException.class,
                () -> service.attachDocument(responsableA, fichier("f2.pdf"), "Facture", "DEPENSE", depenseId));
        assertThrows(AuthorizationException.class,
                () -> service.getDocumentsForEntity(responsableA, "PAIEMENT_EXPEDITION", paiementId));

        List<Document> visibles = service.getAllDocuments(responsableA);
        assertEquals(1, visibles.size());
        assertEquals("EXPEDITION", visibles.get(0).getTypeOperation());
    }

    @Test
    void getDocumentByIdVerifieLePerimetre() throws IOException {
        Document facture = service.attachDocument(comptable, fichier("facture.pdf"), "Facture", "DEPENSE", depenseId);
        assertThrows(AuthorizationException.class, () -> service.getDocumentById(responsableA, facture.getIdDocument()));
        assertTrue(service.getDocumentById(comptable, facture.getIdDocument()).isPresent());
        assertTrue(service.getDocumentById(admin, facture.getIdDocument()).isPresent());
    }

    @Test
    @DisplayName("L'Administrateur est superviseur en lecture seule")
    void adminLectureSeule() throws IOException {
        assertThrows(AuthorizationException.class,
                () -> service.attachDocument(admin, fichier("a.pdf"), "BL", "EXPEDITION", expA));
        service.attachDocument(comptable, fichier("b.pdf"), "BL", "EXPEDITION", expA);
        assertEquals(1, service.getAllDocuments(admin).size());
    }

    @Test
    @DisplayName("RH ne peut pas rattacher de document financier")
    void rhSansAccesFinancier() throws IOException {
        assertThrows(AuthorizationException.class,
                () -> service.attachDocument(rh, fichier("a.pdf"), "Facture", "DEPENSE", depenseId));
        assertThrows(AuthorizationException.class,
                () -> service.attachDocument(rh, fichier("b.pdf"), "Reçu", "PAIEMENT_EXPEDITION", paiementId));
    }

    // ---------------- Accès au fichier ----------------

    @Test
    void getDocumentPathRetourneLeFichierStocke() throws IOException {
        Document doc = service.attachDocument(comptable, fichier("bon.pdf"), "BL", "EXPEDITION", expA);

        Optional<Path> chemin = service.getDocumentPath(comptable, doc.getIdDocument());

        assertTrue(chemin.isPresent());
        assertTrue(Files.isRegularFile(chemin.get()));
    }

    @Test
    @DisplayName("SÉCURITÉ : un document dont le chemin pointe hors du stockage est refusé")
    void cheminHorsStockageRefuse() throws IOException {
        Path horsStockage = fichier("secret.pdf");
        Document piege = new Document();
        piege.setTypeDocument("BL");
        piege.setNomFichier("secret.pdf");
        piege.setCheminFichier(horsStockage.toString());
        piege.setTypeOperation("EXPEDITION");
        piege.setIdOperation(expA);
        documents.save(piege);

        assertThrows(BusinessException.class, () -> service.getDocumentPath(comptable, piege.getIdDocument()));
    }

    @Test
    void documentInexistant() {
        assertFalse(service.getDocumentById(comptable, 12345L).isPresent());
        assertFalse(service.getDocumentPath(comptable, 12345L).isPresent());
    }

    @Test
    @DisplayName("Aucune suppression : plusieurs documents sur la même entité sont tous conservés")
    void historiqueDesDocumentsConserve() throws IOException {
        service.attachDocument(comptable, fichier("v1.pdf"), "BL", "EXPEDITION", expA);
        service.attachDocument(comptable, fichier("v2.pdf"), "BL", "EXPEDITION", expA);

        assertEquals(2, service.getDocumentsForEntity(comptable, "EXPEDITION", expA).size());
        assertEquals(2, nombreDeFichiersStockes());
    }
}
