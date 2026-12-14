# Audit final et préparation de livraison

Audit documentaire et code statique du dépôt à la date de clôture Phase 6. Il ne remplace pas une recette graphique ou une validation sur PostgreSQL. Les exigences sont issues des quatre [spécifications officielles](descreption-de-project/).

La matrice ci-dessous couvre les principaux domaines métier. Elle n'est pas une transcription exhaustive de chaque sous-exigence de chaque PDF; le passage clause par clause avec les responsables métier reste à faire en atelier de recette. Une fonction non vérifiée est marquée comme telle plutôt que déclarée conforme.

## Traçabilité fonctionnelle

| Exigence | Comportement implémenté / preuve | Tests | État |
|---|---|---|---|
| Authentification, rôle, session et limitation de tentatives | `AuthService`, hashers, session et `RoleAccess` contrôlent les flux. | `AuthServiceTest`, `AuthServiceRoleSpaceTest`, tests `security/*`; intégrations ignorées. | **IMPLEMENTED AND TESTED** côté service; JDBC/GUI non runtime vérifiés. |
| Gestion des comptes et séparation des rôles | Services utilisateurs, `AuthorizationService`, matrice `RoleAccess`. | `UtilisateurServiceTest`, `AccessControlTest`, `RoleAccessTest`; `AdminIntegrationTest` ignoré. | **IMPLEMENTED AND TESTED** côté unit/service. |
| Isolement de la ferme Responsable | Services déduisent la ferme de l'acteur; roster filtré par affectation active et date. | `OuvrierServiceTest`, `CorrectionServiceTest`, règles RH. | **IMPLEMENTED AND TESTED** avec doubles/mocks; aucune intégration PostgreSQL. |
| Présences et workflow RH | Création/soumission par Responsable, verrouillage de fiche; RH valide/retourne. | `PresenceServiceTest`, `FichePresenceServiceTest`, `RHRequirementsPendingTest`. | **IMPLEMENTED AND TESTED** côté service; écran JavaFX non vérifié. |
| Demandes de correction | Vérification rôle/ferme/valeurs; un seul statut `EN_ATTENTE` par présence prévu côté DAO/index. | `CorrectionServiceTest`; course d'écriture couverte par test concurrent simulé. | **PARTIALLY IMPLEMENTED** jusqu'à l'exécution et validation de migration 012 sur base jetable. |
| Ouvriers, affectations et paie RH | Services couvrent affectations, tarifs, règles de salaire et paiement. | `AffectationServiceTest`, `TarifServiceTest`, `SalaireServiceTest`, `PaiementServiceTest`. | **IMPLEMENTED AND TESTED** côté service; PostgreSQL/GUI non vérifiés. |
| Récoltes et stock | `V_STOCK_FERME` agrège récoltes enregistrées moins expéditions effectives; service en lecture contrôlée. | `RecolteServiceTest`, `StockServiceTest`. | **IMPLEMENTED AND TESTED** contre DAO simulés; vue non vérifiée en PostgreSQL. |
| Expéditions et comptabilité | Séparation Responsable opérationnel / Comptable confirmation, prix et paiements; solde encadré. | `ExpeditionServiceTest`, `ExpeditionFacturationTest`, `PaiementExpeditionServiceTest`. | **IMPLEMENTED AND TESTED** côté service; intégration réelle non vérifiée. |
| Dépenses | Responsable demande; Comptable traite la demande et enregistre la dépense réalisée. | `DemandeDepenseServiceTest`, `DepenseServiceTest`. | **IMPLEMENTED AND TESTED** côté service. |
| Documents | Vérification rôle/entité, chemin contrôlé, extensions limitées, stockage fichier séparé. | `DocumentServiceTest` (16 tests passent dans la suite vérifiée). | **IMPLEMENTED AND TESTED** sur système de fichiers temporaire; GUI non vérifiée. |
| Rapports et exports | Services rapport et export PDF/CSV présents. | `RapportServiceTest`, `RapportRHServiceTest`, `CsvGeneratorTest`. | **IMPLEMENTED AND TESTED** dans les scénarios testés; rendu PDF/GUI non vérifié. |
| Audit | Services et DAO consignent actions et résultats; vues de rapports existent. | `AuditServiceTest`, `JournalActionServiceTest`; DAO PostgreSQL ignorés. | **IMPLEMENTED AND TESTED** côté service. |
| Sauvegarde / restauration | Exécution encapsulée, rôle admin, confirmation, vérification fichier et cible protégée, rétention configurable. | `SauvegardeServiceTest` utilise processus mocké; pas de dump ni restore réel. | **IMPLEMENTED AND TESTED** en simulation; PostgreSQL/outils réels non vérifiés. |
| Paramètres et horaires | Paramètres système et validation dans services; modification rétroactive doit être vérifiée par recette métier. | `ParametreSystemeServiceTest`, `UtilisateurAndParametreServiceTest`. | **PARTIALLY IMPLEMENTED** au niveau preuve complète; aucune recette PostgreSQL/GUI. |

## Architecture et qualité technique

- Compilation Java 21 : phases Maven `compile` et `testCompile` vérifiées; dans le dernier run elles indiquaient `Nothing to compile` (les sources avaient été compilées lors du run antérieur).
- Suite Maven complète : BUILD SUCCESS, 440 tests découverts, 382 passés, 0 échec, 0 erreur, 58 ignorés.
- FXML : 46 fichiers parseables; contrôleurs, handlers et feuilles de style référencées existants.
- CSS : 19 feuilles, aucune ressource `url()` manquante. Cela ne constitue pas un parsing/runtime JavaFX.
- Transaction manager test : commit/rollback et exceptions de nettoyage; DAO utilisent principalement try-with-resources.
- JavaFX : `DatabaseTaskRunner` teste la soumission et fermeture différée. Tous les contrôleurs/chemins ne sont pas prouvés non bloquants; validation statique et runtime supplémentaires requises.
- `git diff --check` ne remonte aucune erreur.

## Sécurité et base

- Hash PBKDF2 avec sels pour mot de passe et code administrateur; sessions et permissions centralisées.
- Cible Responsable vérifiée au service. Les vues seules ne constituent pas la protection.
- Restauration refuse les URL pointant sur les noms de base `orangia` ou `orangia_test`.
- Les tests JDBC destructifs exigent nom `orangia_test_disposable*`, host local et `ORANGIA_TEST_ALLOW_RESET=true` avant accès/reset.
- La configuration JDBC classpath versionnée n'est pas adaptée à un secret réel; les valeurs sont des placeholders et le fichier `.env` n'est pas lu par l'application.
- Scripts de démo 006–009 peuvent créer ou réinitialiser des comptes avec des secrets connus dans le SQL. Ils sont **interdits en environnement partagé/production**; ne pas réutiliser leurs comptes.
- Migration 012 est présente mais **NON EXÉCUTÉE**. Les migrations 010/011 sont aussi marquées non exécutées. L'état historique marqué « exécuté » dans le registre n'a pas été retesté.

## Dépôt et configuration

- `target/` est ignoré et aucun fichier `target/` n'est versionné.
- **822 fichiers sous `.m2/` sont déjà suivis par Git** (cache Maven local). `.gitignore` exclut maintenant `.m2/` pour éviter de nouveaux ajouts, mais l'exclusion ne retire pas les fichiers déjà suivis. Leur retrait de l'index n'est pas effectué dans cette livraison afin de préserver le contenu/versionnement existant; une décision et un changement Git distincts du propriétaire sont requis.
- `.env.example` n'est pas interprété par l'application; les propriétés de classpath `db.properties` restent le mécanisme utilisé. Les fichiers d'exemple portent désormais des placeholders, pas de mot de passe à utiliser.
- Aucun fichier GitHub workflow ou CODEOWNERS n'a été audité comme présent. Aucun réglage GitHub distant n'a été modifié.
- Les versions de dépendance sont centralisées dans `pom.xml`; Maven Wrapper absent, il faut Maven installé.

## Sécurité des tests et cause du blocage Windows

La dernière suite sandboxée avait 24 erreurs uniquement au cleanup `@TempDir`. L'ACL Windows de l'environnement refuse `DeleteSubdirectoriesAndFiles`; les exceptions venaient de `WindowsPath.toRealPath`, pas d'un stream applicatif encore ouvert. La relance ciblée hors sandbox a réussi 24/24 avec nettoyage normal; la suite entière hors sandbox a aussi réussi. Aucune assertion n'a été supprimée ni aucun cleanup ignoré.

Les 58 tests ignorés sont des DAO/intégrations qui écrivent en PostgreSQL. Ils requièrent une base locale jetable et l'opt-in de reset. `FermeParcelleIntegrationTest` n'a exécuté zéro test car son garde-fou `@BeforeAll` a interrompu la classe. Aucun accès à `orangia` ou à l'existante `orangia_test` n'a été fait.

## Écarts et actions requises

1. Appliquer et vérifier 010–012 uniquement sur une base PostgreSQL jetable; traiter les doublons avant 012. Réexécuter les intégrations.
2. Faire une recette JavaFX avec chaque rôle et une base isolée; le démarrage lance un pg_dump immédiat.
3. Mettre en place une configuration locale secrète réellement hors dépôt avant toute utilisation partagée; le code lit `db.properties` classpath et aucun gestionnaire de secrets n'est intégré.
4. Obtenir du propriétaire une procédure sûre de création initiale du compte Administrateur; ne pas utiliser des identifiants de script de démonstration en production.
5. Vérifier l'état réel des migrations 001–009 sur la base cible avec leur propriétaire; le registre seul n'est pas une preuve fraîche.
6. Décider séparément de la purge du cache Maven `.m2` déjà suivi par Git; ne pas retirer ses fichiers sans revue du propriétaire.

## Checklist de livraison et démonstration

### Préparation technique

- [ ] JDK 21 et Maven disponibles.
- [ ] Base PostgreSQL isolée et schéma/migrations vérifiés; aucune base protégée ciblée.
- [ ] `db.properties` configuré avec secrets privés, non partagés dans les fichiers de livraison.
- [ ] `BACKUP_DIRECTORY` vérifié; outils client PostgreSQL disponibles et de version compatible.
- [ ] `mvn test` terminé sans erreurs; les 58 intégrations restent marquées ignorées tant que la base jetable manque.
- [ ] `mvn javafx:run` vérifié seulement après validation cible/base/scheduler.
- [ ] Compte admin de démonstration provisionné par procédure propriétaire; aucun mot de passe par défaut.

### Séquence de démonstration conseillée

1. **Administrateur** : connexion sécurisée, consultation audit, paramètres, comptes et état des sauvegardes; ne pas lancer de restauration.
2. **Responsable** : ferme assignée, préparer une fiche de présence, enregistrer/transmettre, saisir une demande de correction et montrer la séparation financière.
3. **RH** : examiner la fiche, traiter une correction, consulter personnel/tarif et présenter un calcul ou paiement de salaire de données de démonstration isolées.
4. **Comptable** : examiner une expédition en attente, confirmer selon stock, consulter facturation/paiements/dépenses et rapport financier.
5. Terminer par une revue des historiques et limites, sans effectuer de restauration en direct.

Les écrans ne sont pas encore vérifiés visuellement. Si aucun environnement JavaFX/PostgreSQL isolé n'est disponible, présenter cette séquence comme scénario préparatoire, pas comme recette passée.

## État de préparation

| Domaine | État |
|---|---|
| Compilation et tests non-PostgreSQL | **READY** — dernière suite complète BUILD SUCCESS hors sandbox. |
| Documentation et inventaire statique | **READY WITH LIMITATIONS** — migration/GUI non vérifiées. |
| Configuration locale | **READY WITH LIMITATIONS** — placeholders disponibles; secrets/hôte à configurer. |
| PostgreSQL et migrations | **BLOCKED** pour validation réelle, aucune base jetable disponible/activée. |
| Démarrage JavaFX et démonstration | **BLOCKED** pour validation runtime; le scheduler de sauvegarde doit être maîtrisé. |
| Livraison générale | **READY WITH LIMITATIONS**; pas de qualification production sans DB, GUI, provisionnement admin et secrets dédiés. |
