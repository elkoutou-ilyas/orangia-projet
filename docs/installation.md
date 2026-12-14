# Installation et configuration Windows

Ce guide décrit une installation locale. Il ne donne pas l'autorisation de modifier une base déjà existante. Pour chaque commande SQL, vérifiez la base dans l'URL et dans la commande avant exécution.

## Prérequis

1. JDK 21 avec `JAVA_HOME` configuré et `java -version` retournant Java 21.
2. Maven 3.9.x recommandé, accessible par `mvn -version`.
3. PostgreSQL local compatible avec les scripts; port utilisé par les exemples du dépôt : **5432**.
4. Pour les sauvegardes applicatives, outils `pg_dump` et `pg_restore` compatibles avec la version majeure du serveur; configurez leur chemin via `ORANGIA_PG_DUMP` et `ORANGIA_PG_RESTORE` si absents du `PATH`.
5. Accès Maven Central au premier téléchargement des dépendances, ou dépôt Maven local déjà rempli.

Le plugin JavaFX configuré dans `pom.xml` est `org.openjfx:javafx-maven-plugin:0.0.8`; les versions JavaFX, PostgreSQL JDBC, bcrypt, JUnit et autres sont définies dans ce POM.

## Récupérer le projet

```powershell
git clone <URL_DU_DEPOT>
Set-Location <DOSSIER_DU_DEPOT>
java -version
mvn -version
```

## Initialiser une nouvelle base locale

Les commandes ci-dessous sont destinées à une base **nouvelle et jetable**. N'utilisez pas `orangia` ni la base existante `orangia_test`. Si le nom existe déjà, arrêtez-vous et vérifiez avec le responsable avant toute action.

```powershell
createdb -h localhost -p 5432 -U postgres orangia-project
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/001_schema.sql
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/002_seed.sql
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/003_views.sql
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/004_auth_audit.sql
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/010_correction_presence_detail.sql
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/011_sauvegarde_restauration.sql
psql -h localhost -p 5432 -U postgres -d orangia-project -f database/migrations/012_pending_correction_unique.sql
```

Cette séquence doit être revue sur la version du dépôt avant utilisation. `005_auth_alignment.sql` est une migration d'alignement historique, pas une étape aveugle d'une base neuve. Les scripts 006–009 sont des comptes de test codés en dur qui peuvent créer ou réinitialiser des comptes; ne les exécutez jamais sur une base partagée ou de production. Le registre indique leur statut actuel.

La séquence initiale 001–004 et les migrations 010–012 n'ont pas été intégralement validées par une installation PostgreSQL neuve dans cette revue. Utilisez d'abord un environnement jetable et conservez les sorties pour mettre à jour le registre.

## Configurer JDBC

`DatabaseConfig` charge la ressource classpath `db.properties`; `.env` n'est pas chargé automatiquement. Modifiez les fichiers locaux suivants avec URL, utilisateur et mot de passe locaux :

- Application : `src/main/resources/db.properties` (exemple `localhost:5432/orangia-project`).
- Tests PostgreSQL : `src/test/resources/db.properties` (nom obligatoire `orangia_test_disposable*`, localhost, port 5432).

Les mots de passe versionnés sont des placeholders. Remplacez-les avant connexion; ne mettez pas de vrais secrets dans Git, captures, rapports ou logs. Le fichier `.env.example` est informatif uniquement.

## Préparer les tests PostgreSQL

Créer une base dédiée différente des bases protégées, puis appliquer le schéma requis sur cette seule base après revue. Configurez les propriétés de test avec le nom `orangia_test_disposable` et le mot de passe local. Avant Maven, vérifiez l'URL :

```powershell
Get-Content src/test/resources/db.properties
$env:ORANGIA_TEST_ALLOW_RESET = 'true'
mvn test
Remove-Item Env:\ORANGIA_TEST_ALLOW_RESET
```

N'activez l'opt-in qu'après avoir confirmé un nom `orangia_test_disposable*` et une cible loopback (`localhost`, `127.0.0.1` ou `::1`). `TestDatabase` vérifie les deux conditions avant ses connexions/reset. Les tests ne sont pas sûrs pour les bases `orangia` ou `orangia_test`.

## Compiler, tester, démarrer

```powershell
mvn test
mvn javafx:run
```

Le premier lancement peut télécharger les dépendances. L'application démarre une sauvegarde automatique dès son ouverture, puis toutes les 24 heures. Vérifiez avant lancement la base JDBC, le dossier `BACKUP_DIRECTORY` et les exécutables PostgreSQL. Pour les étapes détaillées de QA et les tests ignorés, voir [tests-qa.md](tests-qa.md).

## Dépannage

| Symptôme | Vérification |
|---|---|
| `db.properties` absent | Vérifier qu'il est présent dans les ressources chargées par Maven. |
| Refus de connexion JDBC | Vérifier service PostgreSQL, host, **port 5432**, nom de base, utilisateur et mot de passe. |
| `pg_dump` ou `pg_restore` absent | Installer les outils clients avec l'administrateur système ou définir leurs variables de chemin; ne pas installer d'outil dans le cadre de ce guide sans autorisation. |
| Migrations échouées | Arrêter; vérifier l'état de la base et les dépendances des scripts, ne pas relancer sur des données partagées. |
| Tests PostgreSQL ignorés | Vérifier base locale `orangia_test_disposable*`, schéma, propriétés de test et opt-in temporaire. |
| `AccessDeniedException` au cleanup JUnit dans un sandbox | Le cleanup des dossiers `@TempDir` peut être bloqué par ACL; exécuter les tests dans un environnement de test autorisé où JUnit peut supprimer ses seuls dossiers temporaires. Ne pas désactiver le cleanup. |
| Fenêtre JavaFX ne démarre pas | Vérifier JDK 21, les dépendances JavaFX Maven et les erreurs d'initialisation JDBC; l'application démarre également le scheduler de sauvegarde. |
