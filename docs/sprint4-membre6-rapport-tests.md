# Sprint 4 — Membre 6 : Tests Comptabilité (rapport)

Branche : `feature/comptabilite` → Pull Request vers `DEV`.

## Couverture par rapport au planning (section Sprint 4 — Membre 6)

| Exigence du planning | Test(s) |
|---|---|
| Création / modification d'un client | `ClientServiceTest` (création*, modification*), `ClientDaoIntegrationTest` |
| Création d'une demande de dépense | `DemandeDepenseServiceTest.creation*` |
| Acceptation ou refus | `DemandeDepenseServiceTest.acceptation`, `refusExigeUnMotif`, `doubleDecisionRefusee` |
| Demande acceptée ≠ dépense automatique | `DemandeDepenseServiceTest.acceptationNeCreePasDeDepense` |
| Enregistrement d'une dépense réelle | `DepenseServiceTest.enregistrementDepense` + validations |
| Enregistrement d'un paiement d'expédition | `PaiementExpeditionServiceTest.paiementPartiel`, `paiementsJusquAuMontantDu` |
| Historique financier | `PaiementExpeditionServiceTest.historiqueFinancier` |
| Vérification des calculs | `totalDesDepensesDUnePeriode`, `getSoldeNet` (BigDecimal) |
| Remboursement / annulation = opérations distinctes | `remboursementEstUneOperationDistincte`, `annulationFinanciere` |
| Total net ≤ montant dû | `depassementRefuse`, `repaiementApresRemboursement` |
| Test de concurrence (2 paiements simultanés) | `PaiementConcurrenceTest` (20 threads × 30 manches) |
| Association des documents aux entités | `DocumentServiceTest.associationAuxEntitesConcernees` |
| Permissions / sécurité d'accès | `ComptabiliteAccessControlTest`, `DocumentServiceTest.responsable*`, `admin*` |
| Intégration : contraintes PK/FK/NOT NULL/UNIQUE/CHECK, commit/rollback | `ClientDaoIntegrationTest` (table CLIENT) |
| Rapports et indicateurs / Dashboard | ⏳ `ComptabiliteModulesEnAttenteTest` (@Disabled : `RapportService`, `DashboardService` absents) |
| Comptable ne modifie pas une récolte / lecture seule récoltes+stock | ⏳ `ComptabiliteModulesEnAttenteTest` (@Disabled : `RecolteService`, `StockService` absents) |

## Résultat d'exécution (poste de rédaction)

- 117 tests exécutés, 0 échec ; 6 @Disabled (voir ci-dessous).
- Les 11 tests d'intégration ont été exécutés sur une vraie base PostgreSQL 16 (`orangia_test`).
- Contrôle de mutation : en retirant le verrou `synchronized(verrou(idExpedition))` de `PaiementExpeditionService`,
  `PaiementConcurrenceTest` échoue (10 paiements attendus, 11 à 13 obtenus) → le test détecte bien la race condition.

## Bugs / points bloquants détectés

1. **`002_seed.sql` échoue après `001_schema.sql`** — la clé `BACKUP_DIRECTORY` est insérée dans les deux fichiers
   (`001_schema.sql` ligne ~591 et `002_seed.sql` ligne 27) → `duplicate key ... parametre_systeme_cle_key`.
   Impossible de préparer `orangia_test` en suivant `migrations-registre.md`.
   Correction proposée : retirer la ligne du seed, ou `ON CONFLICT (cle) DO NOTHING` sur l'INSERT du seed.
2. **`ClientDAOImpl` ignore la colonne `notes`** (INSERT, UPDATE et `map`). `Client.notes` est perdu à l'enregistrement.
   Test prêt : `ClientDaoIntegrationTest.notesDuClientSontPersistees` (@Disabled — retirer l'annotation après correction).
3. **Concurrence limitée à la JVM** : `PaiementExpeditionService` protège le solde avec un verrou en mémoire
   (voir son Javadoc). Deux instances de l'application sur la même base peuvent encore dépasser le montant dû.
   Le planning demande une « transaction protégeant le contrôle du solde » → nécessite une connexion partagée +
   `SELECT ... FOR UPDATE` dans `PaiementExpeditionDAOImpl`.
4. **Configuration de test** : `src/test/resources/db.properties` pointe vers `orangia-project:5432`, alors que le
   planning impose `orangia_test` (port 5433). Les tests d'intégration sont donc *ignorés* tant que ce fichier
   n'est pas corrigé (garde de sécurité : jamais d'écriture hors `orangia_test`).
5. Observation : un Responsable peut créer un client (`addClient`) mais ne peut plus le voir/modifier tant qu'aucune
   expédition de sa ferme ne lui est liée (règle de visibilité de `ClientService`). À confirmer avec le Chef de projet.

## Exécution

```bash
mvn test                                   # tout
mvn test -Dtest=PaiementExpeditionServiceTest
```
Les tests de Service n'ont pas besoin de PostgreSQL (DAO en mémoire : `service/support/InMemoryDaos.java`).
