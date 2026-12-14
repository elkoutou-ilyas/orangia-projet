# Tests et assurance qualité

## Organisation

- `src/test/java/com/orangia/security` : hash, sessions, permissions et authentification.
- `.../service` : règles métier par service, souvent avec DAO en mémoire/mockés.
- `.../validation` : validations de données.
- `.../database` : transaction et configuration de test.
- `.../dao` et `.../integration` : tests JDBC PostgreSQL nécessitant une base locale jetable.
- `.../util` : exports et exécution JavaFX background.

JUnit 5 exécute la suite via Maven Surefire. Mockito remplace les processus et DAO pour les tests unitaires concernés. Aucun pourcentage de couverture n'a été produit.

## Commandes

```powershell
mvn test
```

Exécuter un groupe sans toucher PostgreSQL :

```powershell
mvn "-Dtest=CorrectionServiceTest,SauvegardeServiceTest,DocumentServiceTest" test
```

Les tests d'intégration destructifs ne doivent être activés qu'après création d'une base locale **jetable** nommée `orangia_test_disposable*`, vérification du port/URL dans `src/test/resources/db.properties` et activation temporaire `ORANGIA_TEST_ALLOW_RESET=true`. Le garde-fou vérifie que l'URL est PostgreSQL et pointe sur une boucle locale; `reset()` exige également l'opt-in avant son `TRUNCATE`. Les tests retournent des assumptions/skips sans tenter la connexion quand les conditions manquent.

La suite `FermeParcelleIntegrationTest` vérifie aussi le nom avant sa connexion dans `@BeforeAll`; sans la cible jetable, JUnit interrompt le conteneur et indique zéro test exécuté. Ne pas modifier ces protections pour augmenter le nombre de tests exécutés.

## Dernier résultat vérifié

La sortie Maven la plus récente fournie le 13/12/2026 indique : après un `mvn clean compile` qui a échoué pendant le goal `clean` sur `target/phase5-tmp/hsperfdata_DELL PRO`, `mvn test` a recompilé 180 sources principales et 70 sources de test (Java release 21), puis terminé **BUILD SUCCESS : 440 tests, 382 réussis, 0 échec, 0 erreur, 58 ignorés**. L'échec de `clean` n'était pas un échec de compilation; la compilation et la suite ont abouti dans la commande suivante. Les 58 tests ignorés sont détaillés dans le rapport d'audit final. `ORANGIA_TEST_ALLOW_RESET` n'était pas activé; les garde-fous ont maintenu les tests PostgreSQL ignorés.

Tests ciblés précédemment exécutés pour les classes touchées par le cleanup : **24 tests, 0 échec, 0 erreur, 0 ignoré; BUILD SUCCESS**. Classes : `DocumentServiceTest` (16), `SauvegardeServiceTest` (7), `CsvGeneratorTest` (1). Un autre run ciblé de 23 tests sûrs (`TestDatabaseConfigurationTest`, `CorrectionServiceTest`, `OuvrierServiceTest`, `SauvegardeServiceTest`) a également réussi.

### Cause du résultat sandbox précédent

Dans le sandbox Windows, l'ACL de la racine de travail comprend un refus de suppression des sous-répertoires. Le cleanup de JUnit `@TempDir` a donc échoué pendant la résolution/nettoyage (`AccessDeniedException` dans `WindowsPath.toRealPath`) pour ces 24 tests, alors que les assertions avaient zéro échec. Les mêmes classes ont réussi hors sandbox avec leur cleanup normal. Aucun contournement par sleep, désactivation du cleanup ou suppression de couverture n'a été appliqué. Ceci est une restriction du bac à sable observée, pas un leak de stream démontré dans l'application.

La suite complète passe avec ces 58 tests ignorés parce que la base PostgreSQL jetable n'est pas configurée/autorisé. Le rapport Surefire compte aussi `FermeParcelleIntegrationTest` avec zéro test après son garde-fou `@BeforeAll`.

## Couverture fonctionnelle vérifiée

Tests unitaires/service exécutés incluent auth/autorisation, isolation Responsable, présences et corrections, calcul et paiements RH, récoltes/stock, expéditions/facturation/paiements, gestion des documents, audit, sauvegarde/restauration simulée, tâches JavaFX et transactions. Les tests DAO et intégrations PostgreSQL restent ignorés; ils ne prouvent donc pas l'état réel d'un schéma.

Contrôles statiques exécutés : 46 FXML valides, références contrôleur/handler/stylesheets résolues; 19 CSS sans ressource `url()` manquante; `git diff --check` sans erreur.

## Limites QA

- Migration 012 non exécutée et contrainte de concurrence PostgreSQL non validée sur serveur.
- Aucun vrai dump/restore, aucun test de migration et aucune intégration JDBC validée.
- Aucun lancement GUI; les tests JavaFX runner n'initialisent pas une vraie scène/application.
- Les résultats Surefire détaillés se trouvent dans `target/surefire-reports/` après un run; `target/` est généré et ignoré par Git.
