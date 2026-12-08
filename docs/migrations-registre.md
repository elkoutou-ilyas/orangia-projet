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

---

##  Comment marquer une migration comme exécutée

1. Exécuter le fichier SQL sur la base cible (`orangia` ou `orangia_test`)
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
psql -U postgres -d "orangia-project" -f database/001_schema.sql
psql -U postgres -d "orangia-project" -f database/002_seed.sql
psql -U postgres -d "orangia-project" -f database/003_views.sql
psql -U postgres -d "orangia-project" -f database/004_auth_audit.sql

# Connexion à la base orangia_test (tests JUnit)
psql -U postgres -p 5432 -d orangia_test -f database/001_schema.sql
psql -U postgres -p 5432 -d orangia_test -f database/002_seed.sql
psql -U postgres -p 5432 -d orangia_test -f database/003_views.sql
psql -U postgres -p 5432 -d orangia_test -f database/004_auth_audit.sql
```



 # 🔐 Connexion Administrateur — ORANGIA

| Champ | Valeur |
|---|---|
| Identifiant | `admin` |
| Mot de passe | `admin123` |
| Code d'accès | `admin123` |



---

## 📂 Fichiers SQL disponibles

- [`database/migrations/001_schema.sql`](../database/migrations/001_schema.sql)
- [`database/migrations/002_seed.sql`](../database/migrations/002_seed.sql)
- [`database/migrations/003_views.sql`](../database/migrations/003_views.sql)
- [`database/migrations/004_auth_audit.sql`](../database/migrations/004_auth_audit.sql)
- [`database/migrations/005_auth_alignment.sql`](../database/migrations/005_auth_alignment.sql)
