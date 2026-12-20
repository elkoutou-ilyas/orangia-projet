-- =====================================================================
-- ORANGIA — Migration 013 : Types de rémunération RH, pointage horaire,
--                           taux horaire système et paiements RIB
-- PostgreSQL 14+ (idempotente)
-- =====================================================================

BEGIN;

-- ---------------------------------------------------------------------
-- 1. OUVRIER : type de rémunération, salaire mensuel fixe (Cabran/Mensuel),
--              taux journalier individuel, méthode de paiement & RIB
-- ---------------------------------------------------------------------
ALTER TABLE OUVRIER
    ADD COLUMN IF NOT EXISTS type_remuneration VARCHAR(20) NOT NULL DEFAULT 'JOURNALIER',
    ADD COLUMN IF NOT EXISTS salaire_mensuel_fixe NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS taux_journalier NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS mode_paiement_defaut VARCHAR(30) NOT NULL DEFAULT 'ESPECE',
    ADD COLUMN IF NOT EXISTS rib_bancaire VARCHAR(34);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_ouvrier_type_remuneration') THEN
        ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_type_remuneration
            CHECK (type_remuneration IN ('JOURNALIER', 'HORAIRE', 'MENSUEL'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_ouvrier_salaire_mensuel_fixe') THEN
        ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_salaire_mensuel_fixe
            CHECK (salaire_mensuel_fixe IS NULL OR salaire_mensuel_fixe >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_ouvrier_taux_journalier') THEN
        ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_taux_journalier
            CHECK (taux_journalier IS NULL OR taux_journalier >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_ouvrier_mode_paiement') THEN
        ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_mode_paiement
            CHECK (mode_paiement_defaut IN ('ESPECE', 'VIREMENT_RIB'));
    END IF;
END $$;

-- Align existing workers from their latest active TARIF_OUVRIER (if any)
UPDATE OUVRIER o
SET type_remuneration = t.mode_remuneration,
    salaire_mensuel_fixe = CASE WHEN t.mode_remuneration = 'MENSUEL' THEN t.montant ELSE o.salaire_mensuel_fixe END,
    taux_journalier = CASE WHEN t.mode_remuneration = 'JOURNALIER' THEN t.montant ELSE o.taux_journalier END
FROM (
    SELECT DISTINCT ON (id_ouvrier) id_ouvrier, mode_remuneration, montant
    FROM TARIF_OUVRIER
    WHERE mode_remuneration IN ('JOURNALIER', 'HORAIRE', 'MENSUEL')
    ORDER BY id_ouvrier, date_debut DESC, id_tarif DESC
) t
WHERE o.id_ouvrier = t.id_ouvrier
  AND (o.salaire_mensuel_fixe IS NULL AND o.taux_journalier IS NULL);

-- ---------------------------------------------------------------------
-- 2. PRESENCE : suivi des heures travaillées & indicateur horaire complet
-- ---------------------------------------------------------------------
ALTER TABLE PRESENCE
    ADD COLUMN IF NOT EXISTS heures_travaillees NUMERIC(5,2),
    ADD COLUMN IF NOT EXISTS horaire_complet BOOLEAN NOT NULL DEFAULT FALSE;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_presence_heures_travaillees') THEN
        ALTER TABLE PRESENCE ADD CONSTRAINT chk_presence_heures_travaillees
            CHECK (heures_travaillees IS NULL OR (heures_travaillees >= 0 AND heures_travaillees <= 24));
    END IF;
END $$;

-- ---------------------------------------------------------------------
-- 3. PAIEMENT_SALAIRE : traçabilité RIB & confirmation de virement
-- ---------------------------------------------------------------------
ALTER TABLE PAIEMENT_SALAIRE
    ADD COLUMN IF NOT EXISTS rib_beneficiaire VARCHAR(34),
    ADD COLUMN IF NOT EXISTS statut_paiement VARCHAR(30) NOT NULL DEFAULT 'CONFIRME',
    ADD COLUMN IF NOT EXISTS date_virement TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS reference_virement VARCHAR(100);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_paiement_salaire_statut') THEN
        ALTER TABLE PAIEMENT_SALAIRE ADD CONSTRAINT chk_paiement_salaire_statut
            CHECK (statut_paiement IN ('EN_ATTENTE', 'CONFIRME', 'VIREMENT_EFFECTUE'));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_ouvrier_type_remuneration ON OUVRIER(type_remuneration);
CREATE INDEX IF NOT EXISTS idx_ouvrier_mode_paiement ON OUVRIER(mode_paiement_defaut);
CREATE INDEX IF NOT EXISTS idx_paiement_salaire_statut ON PAIEMENT_SALAIRE(statut_paiement);
CREATE INDEX IF NOT EXISTS idx_presence_date_statut ON PRESENCE(date_presence, statut_presence);

-- ---------------------------------------------------------------------
-- 4. PARAMETRE_SYSTEME : taux horaire, taux journalier & heures requises
-- ---------------------------------------------------------------------
INSERT INTO PARAMETRE_SYSTEME (cle, valeur, description) VALUES
    ('TAUX_HORAIRE',         '13',  'Taux horaire standard appliqué aux ouvriers horaires (DH/h)'),
    ('TAUX_JOURNALIER',      '120', 'Taux journalier par défaut pour les ouvriers journaliers (DH/jour)'),
    ('HEURES_TRAVAIL_JOUR',  '7',   'Nombre d''heures de travail requises par journée normale')
ON CONFLICT (cle) DO NOTHING;

-- ---------------------------------------------------------------------
-- 5. Vues analytiques journalières (optionnelles pour requêtes rapides)
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW V_POINTAGE_RH_DETAIL AS
SELECT
    p.id_presence,
    p.id_fiche,
    f.id_ferme,
    fe.nom_ferme,
    p.id_ouvrier,
    o.code_ouvrier,
    o.nom,
    o.prenom,
    o.categorie_ouvrier,
    o.type_remuneration,
    o.mode_paiement_defaut,
    o.rib_bancaire,
    p.date_presence,
    p.statut_presence,
    p.heure_arrivee,
    p.heure_depart,
    p.heure_debut_appliquee,
    p.heure_fin_appliquee,
    p.heures_travaillees,
    p.horaire_complet,
    f.statut AS statut_fiche
FROM PRESENCE p
JOIN FICHE_PRESENCE f ON f.id_fiche = p.id_fiche
JOIN FERME fe ON fe.id_ferme = f.id_ferme
JOIN OUVRIER o ON o.id_ouvrier = p.id_ouvrier;

COMMIT;
