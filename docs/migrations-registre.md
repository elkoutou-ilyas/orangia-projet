# Registre des Migrations — Orangia
> Maintenu par : Moncif Zouhair | Dernière mise à jour : 08 Dec 2026

---

##  Règle fondamentale

Une migration est marquée **✅ EXÉCUTÉE** uniquement si son exécution a été
prouvée (retour PostgreSQL, screenshot, ou confirmation écrite du responsable).
Ne pas déclarer exécutée une migration sans preuve vérifiable.

---

##  État des migrations

| Fichier | Objectif | Ordre | État | Preuve / Note |
|---------|----------|-------|------|---------------|
| `001_schema.sql` | Création de toutes les tables du schéma Orangia | 1 | ✅ EXÉCUTÉE | 08/12/2026 — base `orangia-project` — PostgreSQL OK (`COMMIT`) |
| `002_seed.sql` | Données initiales (rôles, utilisateurs, paramètres) | 2 | ✅ EXÉCUTÉE | 08/12/2026 — base `orangia-project` — `ON CONFLICT (cle) DO NOTHING` ajouté (BACKUP_DIRECTORY déjà créé par 001) |
| `003_views.sql` | Création de la vue `V_STOCK_FERME` | 3 | ✅ EXÉCUTÉE | 08/12/2026 — base `orangia-project` — 12 vues créées |
| `004_auth_audit.sql` | Colonnes/tables auth, tentatives de connexion et journal d'audit | 4 | ✅ EXÉCUTÉE | 08/12/2026 — base `orangia-project` — `journal_action.module` + index OK |
| `005_auth_alignment.sql` | Alignement auth d'une base historique : `mot_de_passe_hash`, `identifiant_tente`, `TENTATIVE_CONNEXION`, statuts, Administrateur unique | 5 | ✅ EXÉCUTÉE | 08/12/2026 — base `orangia` — `COMMIT`, `tentative_connexion` créée, trigger `trg_utilisateur_admin_unique` actif |
| `006_conte_admine.sql` | Compte Administrateur de démonstration | 6 | À VÉRIFIER | Fichier présent; aucune preuve d'exécution consignée |
| `007_conte_rh.sql` | Compte RH de démonstration | 7 | À VÉRIFIER | Fichier présent; aucune preuve d'exécution consignée |
| `008_conte_comptable.sql` | Compte Comptable de démonstration | 8 | À VÉRIFIER | Fichier présent; aucune preuve d'exécution consignée |
| `009_conte_responsable.sql` | Compte Responsable de démonstration | 9 | À VÉRIFIER | Fichier présent; aucune preuve d'exécution consignée |
| `010_correction_presence_detail.sql` | Valeurs demandées et instantané initial pour les corrections de présence | 10 | NON EXÉCUTÉE | Ajoutée au dépôt; validation PostgreSQL nécessaire |
| `011_sauvegarde_restauration.sql` | Historique des tentatives de restauration | 11 | NON EXÉCUTÉE | Ajoutée au dépôt; validation PostgreSQL nécessaire |
| `012_pending_correction_unique.sql` | Unicité des demandes de correction de présence en attente | 12 | NON EXÉCUTÉE | Refuse l'application si des doublons existants doivent d'abord être examinés |

---

##  Comment marquer une migration comme exécutée

1. Valider d'abord le fichier SQL sur une base locale jetable dédiée (par exemple `orangia_test_disposable`), jamais sur `orangia_test`.
2. Vérifier que PostgreSQL retourne **`CREATE TABLE`** / **`INSERT`** sans erreur
3. Mettre à jour ce registre : changer l'état en ✅ et noter la date + qui l'a fait

### Exemple de mise à jour :
```
| `001_schema.sql` | ... | 1 | ✅ EXÉCUTÉ | 29/11/2026 — Membre 1 — PostgreSQL OK |
```

---

##  Commandes d'exécution

```bash
# Base de développement configurée dans src/main/resources/db.properties
psql -U postgres -p 5432 -d "orangia-project" -f database/migrations/001_schema.sql
psql -U postgres -p 5432 -d "orangia-project" -f database/migrations/002_seed.sql
psql -U postgres -p 5432 -d "orangia-project" -f database/migrations/003_views.sql
psql -U postgres -p 5432 -d "orangia-project" -f database/migrations/004_auth_audit.sql

# Base de validation JUnit locale, dédiée et jetable (ne pas utiliser orangia_test)
createdb -U postgres orangia_test_disposable
psql -U postgres -p 5432 -d orangia_test_disposable -f database/migrations/001_schema.sql
psql -U postgres -p 5432 -d orangia_test_disposable -f database/migrations/002_seed.sql
psql -U postgres -p 5432 -d orangia_test_disposable -f database/migrations/003_views.sql
psql -U postgres -p 5432 -d orangia_test_disposable -f database/migrations/004_auth_audit.sql
```

Les tests JDBC qui réinitialisent les données exigent `ORANGIA_TEST_ALLOW_RESET=true` et
vérifient que l'URL vise une base locale `orangia_test_disposable*`. N'activez cette
variable que pour une base jetable vérifiée. Les bases `orangia` et `orangia_test` sont
protégées et ne doivent pas servir à ces tests.



## Avertissement sur les comptes de démonstration

Ne pas publier ni réutiliser des identifiants de démonstration. Les scripts SQL
006–009 contiennent encore des comptes et secrets de démonstration, et peuvent
réinitialiser un compte existant. Ils ne doivent pas être exécutés sur une base
partagée ou de production. Si l'un de ces scripts a déjà été utilisé, faire
réinitialiser les identifiants par le propriétaire de la base.



---

## 📂 Fichiers SQL disponibles

- [`database/migrations/001_schema.sql`](../database/migrations/001_schema.sql)
- [`database/migrations/002_seed.sql`](../database/migrations/002_seed.sql)
- [`database/migrations/003_views.sql`](../database/migrations/003_views.sql)
- [`database/migrations/004_auth_audit.sql`](../database/migrations/004_auth_audit.sql)
- [`database/migrations/005_auth_alignment.sql`](../database/migrations/005_auth_alignment.sql)
