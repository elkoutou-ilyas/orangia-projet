# Registre des Migrations — Orangia
> Maintenu par : Membre 1 | Dernière mise à jour : 29 Nov 2026

---

## ⚠️ Règle fondamentale

Une migration est marquée **✅ EXÉCUTÉE** uniquement si son exécution a été
prouvée (retour PostgreSQL, screenshot, ou confirmation écrite du responsable).
Ne pas déclarer exécutée une migration sans preuve vérifiable.

---

## 📋 État des migrations

| Fichier | Objectif | Ordre | État | Preuve / Note |
|---------|----------|-------|------|---------------|
| `001_schema.sql` | Création de toutes les tables du schéma Orangia | 1 | ⬜ À VÉRIFIER | Exécution non confirmée — à valider |
| `002_seed.sql` | Données initiales (rôles, utilisateurs, paramètres) | 2 | ⬜ À VÉRIFIER | Exécution non confirmée — à valider |
| `003_views.sql` | Création de la vue `V_STOCK_FERME` | 3 | ⬜ À VÉRIFIER | Exécution non confirmée — à valider |
| `004_auth_audit.sql` | Colonnes/tables auth, tentatives de connexion et journal d'audit | 4 | ⬜ À VÉRIFIER | Exécution non confirmée — à valider |

---

## 📌 Comment marquer une migration comme exécutée

1. Exécuter le fichier SQL sur la base cible (`orangia` ou `orangia_test`)
2. Vérifier que PostgreSQL retourne **`CREATE TABLE`** / **`INSERT`** sans erreur
3. Mettre à jour ce registre : changer l'état en ✅ et noter la date + qui l'a fait

### Exemple de mise à jour :
```
| `001_schema.sql` | ... | 1 | ✅ EXÉCUTÉ | 29/11/2026 — Membre 1 — PostgreSQL OK |
```

---

## 🔧 Commandes d'exécution

```bash
# Connexion à la base orangia (développement)
psql -U postgres -d orangia -f database/001_schema.sql
psql -U postgres -d orangia -f database/002_seed.sql

# Connexion à la base orangia_test (tests JUnit)
psql -U postgres -p 5433 -d orangia_test -f database/001_schema.sql
psql -U postgres -p 5433 -d orangia_test -f database/002_seed.sql
```

---

## 📂 Fichiers SQL disponibles

- [`database/migrations/001_schema.sql`](../database/migrations/001_schema.sql)
- [`database/migrations/002_seed.sql`](../database/migrations/002_seed.sql)
- [`database/migrations/003_views.sql`](../database/migrations/003_views.sql)
- [`database/migrations/004_auth_audit.sql`](../database/migrations/004_auth_audit.sql)
