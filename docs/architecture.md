# Architecture ORANGIA — état implémenté

Ce document décrit le code actuellement présent dans le dépôt. Les spécifications fonctionnelles sont dans [`descreption-de-project/`](descreption-de-project/); les diagrammes existants sont dans [`diagrammes/`](diagrammes/).

## Technologies et point d'entrée

Le projet utilise Java 21, JavaFX 21, FXML, CSS, Maven, PostgreSQL/JDBC, JUnit 5 et Mockito. Les versions Maven faisant foi sont centralisées dans [`../pom.xml`](../pom.xml). Le point d'entrée est `com.orangia.Main`, une sous-classe de `javafx.application.Application`.

Au démarrage, `Main.start()` configure la fenêtre, affiche l'accueil, démarre le scheduler de sauvegarde automatique, puis affiche la fenêtre. Le scheduler lance immédiatement une sauvegarde du jour et la répète toutes les 24 heures. En conséquence, toute validation visuelle nécessite une cible PostgreSQL et un répertoire de sauvegarde explicitement vérifiés. `stop()` ferme le service de sauvegarde, les scopes d'écran, l'executor et la connexion admin conservée.

## Couches observées

```text
FXML + CSS → contrôleur JavaFX → service métier → interface DAO → DAO JDBC → PostgreSQL
                                 ↘ sécurité / autorisation / transaction / audit
```

- **Vues** : `src/main/resources/com/orangia/view/`, organisées par rôle et écrans communs. Les styles sont des ressources CSS JavaFX.
- **Contrôleurs** : `src/main/java/com/orangia/controller/`. Ils lisent les entrées, délèguent aux services et mettent à jour l'interface.
- **Services** : `.../service/`. Ils valident les règles métier, vérifient les rôles/périmètres, coordonnent DAO et journalisation et demandent des transactions quand plusieurs écritures doivent être atomiques.
- **DAO** : interfaces dans `.../dao/interfaces/`, implémentations JDBC dans `.../dao/impl/`. Ils utilisent les requêtes paramétrées et convertissent les lignes en modèles.
- **Modèles** : `.../model/`, objets transmis entre les couches.
- **Base** : `.../database/` contient `DatabaseConfig`, `DatabaseConnection`, `BaseDAO` et `TransactionManager`.
- **Sécurité** : `.../security/` contient les hashers, sessions, permissions et service d'autorisation.

### Flux représentatifs

1. **Login** : FXML login → contrôleur auth → `AuthService` → `UtilisateurDAO` et `TentativeConnexionDAO` → vérification du mot de passe/code, création de session et journalisation.
2. **Présences Responsable** : écran présences → contrôleur scoped → `FichePresenceService`, `OuvrierService`, `PresenceService` → DAO. Le Responsable est transmis au service; la ferme est dérivée de sa session et la liste est limitée aux ouvriers actifs affectés à cette ferme à la date.
3. **Demande de correction** : contrôleur Responsable → `CorrectionService` → vérification présence/ferme/statut puis DAO; l'écriture et l'audit sont coordonnées dans une transaction lorsque le service est assemblé avec son `TransactionManager`.
4. **Expédition** : contrôleur du rôle → `ExpeditionService`/`StockService` → DAO; le Responsable gère les données opérationnelles, le Comptable confirme et gère les données financières.
5. **Sauvegarde** : contrôleur admin → `SauvegardeService` → DAO de métadonnées et processus `pg_dump`/`pg_restore`, avec timeout, confirmation de restauration, journalisation et validation du dossier de fichiers.

## Connexion, transaction et erreurs

`DatabaseConfig` charge `db.properties` depuis le classpath; `DatabaseConnection` transmet l'URL, l'utilisateur et le mot de passe à `DriverManager`. Il n'existe pas de chargement automatique du fichier `.env`. Le `TransactionManager` ouvre une connexion partagée, désactive l'auto-commit, valide ou rollback, restaure l'auto-commit et ferme la connexion. Les erreurs de rollback/fermeture sont conservées comme exceptions supprimées lorsqu'une erreur initiale existe.

Les DAO utilisent généralement `try-with-resources` pour les connexions, statements et résultats. `BaseDAO` fournit seulement un accès à la connexion; il ne gère pas sa durée de vie. Les erreurs métier, d'autorisation et de base sont distinguées par des exceptions applicatives.

## Authentification, autorisation et audit

- `PasswordHasher` utilise PBKDF2-HMAC-SHA-256 avec sel aléatoire et format versionné.
- `AdminCodeHasher` hache le code administrateur avec PBKDF2 et sel aléatoire.
- `SessionManager`, `AuthorizationService` et `RoleAccess` définissent l'acteur connecté et ses permissions.
- Les services vérifient les opérations sensibles; les vues seules ne sont pas une frontière d'autorisation.
- `JournalActionService` et `JOURNAL_ACTION` assurent la traçabilité des opérations importantes.
- La portée Responsable est limitée à la ferme affectée dans les services concernés.

## Travail JavaFX et cycle de vie

`TaskScopedController` expose `setDatabaseTaskRunner`. `DatabaseTaskRunner` soumet le travail via un executor, désactive temporairement la vue, traite les résultats via les callbacks JavaFX et diffère la fermeture des ressources d'écran jusqu'à la fin des tâches actives. `Main` possède un executor de base de données sérialisé et les vues en cours ont leur propre scope.

Cette architecture est effectivement utilisée dans les contrôleurs qui étendent `BaseResponsable`/`BaseRH` ou implémentent `TaskScopedController`. **La revue ne démontre pas que chaque contrôleur et chaque chemin d'accès base utilise toujours le runner**; un audit runtime complet reste nécessaire. Les DAO et services ne doivent pas être appelés de manière bloquante depuis le thread JavaFX.

## Sauvegarde et restauration

`SauvegardeService` gère sauvegardes automatiques et manuelles, rétention en jours, historique et tentative de restauration. `pg_dump`/`pg_restore` sont lancés sans shell, les mots de passe passent par l'environnement de processus et les diagnostics sont expurgés. La restauration exige un administrateur et une confirmation, valide le fichier et refuse les cibles JDBC `orangia` et `orangia_test`. Les fichiers et métadonnées sont gardés dans le dossier configuré; migration 011 ajoute la table de suivi des restaurations et migration 012 ajoute la contrainte concurrente des corrections, toutes deux non exécutées selon le registre.

## Écarts et limites observés

- `Main` conserve et transmet une connexion admin aux services/DAO Fermes-Parcelles; les autres DAO ouvrent généralement leurs connexions par opération.
- `src/main/resources/db.properties` est actuellement une ressource du dépôt; ne pas y mettre de vrai secret. Les valeurs sont désormais des placeholders locaux.
- Le scheduler automatique démarre à l'ouverture de l'application; le lancement de l'interface n'est pas neutre vis-à-vis de la base configurée.
- La présente documentation décrit les flux observés, mais aucun lancement JavaFX ni test PostgreSQL réel n'a été réalisé dans cette vérification.

Voir aussi [base de données](DB-designe.md), [rôles](roles&permissions.md), [installation](installation.md), [QA](tests-qa.md) et [audit/livraison](audit-livraison.md).
