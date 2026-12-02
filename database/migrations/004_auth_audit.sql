-- =====================================================
-- ORANGIA — MIGRATION 004 : SPRINT 3 (AUDIT & PARAMÈTRES)
-- À valider et exécuter par le Chef de projet sur orangia_test puis orangia
-- Ne modifie aucune migration déjà appliquée.
-- =====================================================

BEGIN;

-- 1. Colonne module sur JOURNAL_ACTION (utilisée par JournalActionDAOImpl et AuditService)
ALTER TABLE JOURNAL_ACTION
    ADD COLUMN IF NOT EXISTS module VARCHAR(100);

-- 2. Index d'audit pour les filtres combinés (module, entité, ferme, date)
CREATE INDEX IF NOT EXISTS idx_journal_module
    ON JOURNAL_ACTION(module);

CREATE INDEX IF NOT EXISTS idx_journal_operation
    ON JOURNAL_ACTION(type_operation, id_operation);

CREATE INDEX IF NOT EXISTS idx_journal_ferme
    ON JOURNAL_ACTION(id_ferme);

CREATE INDEX IF NOT EXISTS idx_journal_date
    ON JOURNAL_ACTION(date_action DESC);

-- 3. Paramètre JOURS_REPOS (dimanche = 7 par défaut selon norme ISO 1..7)
INSERT INTO PARAMETRE_SYSTEME (cle, valeur, description)
VALUES (
    'JOURS_REPOS',
    '7',
    'Jours de repos hebdomadaires (ISO 1=Lundi..7=Dimanche, séparés par des virgules)'
)
ON CONFLICT (cle) DO NOTHING;

COMMIT;
