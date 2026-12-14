# Base de données ORANGIA — schéma du dépôt

Ce document résume les scripts présents. Les fichiers SQL sont la source faisant foi; il ne certifie pas l'état d'une instance PostgreSQL. Consulter le [registre de migrations](migrations-registre.md) avant toute exécution. **Ne jamais exécuter les tests destructifs, une migration ou une restauration sur `orangia` ou l'existante `orangia_test`.**

## Connexion

`DatabaseConfig` lit `db.properties` depuis les ressources du classpath. En développement : [`src/main/resources/db.properties`](../src/main/resources/db.properties). En tests : [`src/test/resources/db.properties`](../src/test/resources/db.properties). Ces fichiers contiennent des valeurs de configuration d'exemple, pas des secrets à réutiliser. La config de test vise `localhost:5432/orangia_test_disposable`; le port reste 5432 dans toutes les URL actuelles.

## Tables présentes dans `001_schema.sql`

| Domaine | Tables |
|---|---|
| Référentiel / comptes | `ROLE`, `FERME`, `UTILISATEUR`, `PARCELLE` |
| Ressources humaines | `OUVRIER`, `AFFECTATION_OUVRIER`, `TARIF_OUVRIER`, `FICHE_PRESENCE`, `PRESENCE`, `DEMANDE_CORRECTION`, `SALAIRE`, `PAIEMENT_SALAIRE` |
| Opérations / finance | `RECOLTE`, `CLIENT`, `EXPEDITION`, `PAIEMENT_EXPEDITION`, `DEMANDE_DEPENSE`, `DEPENSE` |
| Transverse / administration | `DOCUMENT`, `NOTIFICATION`, `JOURNAL_ACTION`, `PARAMETRE_SYSTEME`, `SAUVEGARDE`, `TENTATIVE_CONNEXION` |

Migration 011 ajoute `RESTAURATION_SAUVEGARDE`. Les tables relient notamment utilisateur↔rôle/ferme, parcelle↔ferme, affectation/tarif↔ouvrier, fiche↔ferme, présence↔fiche/ouvrier, correction↔présence/utilisateurs/document, salaire↔ouvrier/ferme/tarif, paiement salaire↔salaire, récolte↔parcelle, expédition↔ferme/client/utilisateurs, paiement expédition↔expédition, dépenses↔ferme/demande et notification/audit/paramètre↔utilisateur. Les contraintes et noms exacts sont dans [`001_schema.sql`](../database/migrations/001_schema.sql) et les migrations ultérieures.

## Contraintes, index et vues

Le schéma utilise clés primaires et étrangères, `NOT NULL`, contraintes `CHECK`, contraintes uniques et index de recherche. Exemples présents : CIN ouvrier unique, référence paiement unique, unicité de salaire pour la période, expédition courante par l'index partiel `ux_expedition_current`, statuts contrôlés et quantités/montants validés. Migration 012 ajoute l'index partiel `uq_demande_correction_pending_presence` sur les demandes `EN_ATTENTE`; il n'est pas encore installé dans les bases.

`003_views.sql` crée 12 vues : `V_STOCK_FERME`, `V_RECOLTES_PAR_FERME`, `V_EXPEDITIONS_PAR_FERME`, `V_SOLDE_CLIENT`, `V_SALAIRE_RESTANT`, `V_DEPENSES_PAR_FERME`, `V_PRESENCES_JOUR`, `V_EXPEDITION_PAIEMENT_STATUT`, `V_SALAIRE_PAIEMENT_STATUT`, `V_DASHBOARD_ADMIN`, `V_DASHBOARD_COMPTABLE`, `V_DASHBOARD_RH`.

### Calcul du stock

`V_STOCK_FERME` calcule le total des récoltes au statut `ENREGISTREE`, puis soustrait les expéditions effectives. Une expédition `CONFIRMEE` courante compte sa quantité; une révision ou annulation en attente conserve la quantité de la version précédente confirmée; les brouillons et états non confirmés ne diminuent pas le stock. Le stock est par ferme et n'est pas saisi directement. Les définitions complètes sont dans [`003_views.sql`](../database/migrations/003_views.sql); le DAO les lit via `StockDAOImpl`.

## Migrations et ordre

| Identifiant | Rôle | Statut selon le registre |
|---|---|---|
| 001–004 | Schéma initial, seeds, vues, audit/auth | Marquées exécutées dans le registre sur les bases indiquées dans celui-ci; cette documentation ne les revalide pas. |
| 005 | Alignement d'une base historique d'authentification | Marquée exécutée sur `orangia`; spécifique à un état historique, pas une étape aveugle d'installation neuve. |
| 006–009 | Comptes de démonstration par rôle | À vérifier; les scripts peuvent créer ou réinitialiser des comptes et contiennent des données de démo. Ne pas les exécuter en production. |
| 010 | Champs détaillés des demandes de correction | Non exécutée selon le registre. |
| 011 | Historique des restaurations | Non exécutée selon le registre. |
| 012 | Unicité concurrente des corrections en attente | Non exécutée; préflight qui refuse les doublons existants, puis index unique partiel. |

Pour un schéma neuf, examiner les dépendances et le contenu SQL avant d'exécuter les scripts sur une base locale jetable; ne pas appliquer 005 sans confirmer son prérequis historique. Les scripts de comptes 006–009 ne sont pas nécessaires aux tests unitaires et leurs comptes ne doivent pas être utilisés en production. Voir [installation](installation.md) et [règles de sécurité tests](tests-qa.md).

## Données et précautions

`002_seed.sql` crée les rôles, paramètres, fermes, parcelles et ouvriers de démonstration; il ne crée pas de compte utilisateur. `002_seed.sql` définit aussi le paramètre de rétention à sept jours. `006`–`009` contiennent des comptes de test et peuvent réinitialiser des comptes existants. Ne jamais publier leurs identifiants ni exécuter ces scripts sur des données réelles. L'historique des opérations est conservé; ne pas supprimer de données pour rendre une migration applicable. Migration 012 s'arrête si elle détecte plusieurs demandes en attente pour une présence.

Le registre documente comment valider une migration sur une base locale dédiée `orangia_test_disposable*`. Les bases `orangia` et `orangia_test` restent protégées.
