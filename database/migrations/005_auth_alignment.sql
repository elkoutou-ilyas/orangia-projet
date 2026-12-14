-- =====================================================
-- ORANGIA - 005 : ALIGNEMENT AUTHENTIFICATION
-- Base de developpement historique `orangia`
-- =====================================================
-- Cette migration est idempotente et strictement additive
-- (hormis le renommage de la colonne de mot de passe, qui
-- preserve les donnees). Elle aligne une base issue d'un
-- etat anterieur sur le schema attendu par le code :
--   * utilisateur.mot_de_passe_hash (au lieu de mot_de_passe)
--   * journal_action.identifiant_tente
--   * TENTATIVE_CONNEXION (limitation des tentatives)
--   * statuts utilisateur canoniques
--   * un seul compte ADMINISTRATEUR (trigger PostgreSQL)
-- =====================================================

BEGIN;

-- -----------------------------------------------------
-- 1. Colonne du mot de passe : mot_de_passe -> mot_de_passe_hash
-- -----------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'utilisateur'
          AND column_name = 'mot_de_passe'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'utilisateur'
          AND column_name = 'mot_de_passe_hash'
    ) THEN
        ALTER TABLE utilisateur RENAME COLUMN mot_de_passe TO mot_de_passe_hash;
    END IF;
END $$;

-- -----------------------------------------------------
-- 2. Statuts utilisateur canoniques
-- -----------------------------------------------------
-- Retirer l'ancienne contrainte avant de migrer d'eventuels statuts INACTIF.
ALTER TABLE utilisateur DROP CONSTRAINT IF EXISTS chk_utilisateur_statut;
UPDATE utilisateur SET statut = 'DESACTIVE' WHERE statut = 'INACTIF';

ALTER TABLE utilisateur ADD CONSTRAINT chk_utilisateur_statut
    CHECK (statut IN ('ACTIF', 'DESACTIVE', 'SUSPENDU'));

-- -----------------------------------------------------
-- 3. Journal d'audit : identifiant tente (echec de connexion)
-- -----------------------------------------------------
ALTER TABLE journal_action ADD COLUMN IF NOT EXISTS identifiant_tente VARCHAR(100);
ALTER TABLE journal_action ALTER COLUMN id_utilisateur DROP NOT NULL;

-- -----------------------------------------------------
-- 4. Tentatives de connexion (rate limiting)
-- -----------------------------------------------------
CREATE TABLE IF NOT EXISTS TENTATIVE_CONNEXION (
    id_tentative BIGSERIAL PRIMARY KEY,
    identifiant VARCHAR(100) NOT NULL,
    adresse_ip VARCHAR(45),
    user_agent TEXT,
    succes BOOLEAN NOT NULL,
    motif_echec VARCHAR(50),
    date_tentative TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_tentative_identifiant_date
    ON TENTATIVE_CONNEXION (identifiant, date_tentative DESC);

CREATE INDEX IF NOT EXISTS idx_tentative_ip_date
    ON TENTATIVE_CONNEXION (adresse_ip, date_tentative DESC);

-- -----------------------------------------------------
-- 5. Un seul compte ADMINISTRATEUR
-- -----------------------------------------------------
-- Le trigger verrouille la ligne ROLE correspondante afin de
-- serialiser deux creations concurrentes, puis refuse toute
-- insertion/promotion s'il existe deja un Administrateur.
CREATE OR REPLACE FUNCTION fn_utilisateur_admin_unique()
RETURNS TRIGGER AS $$
DECLARE
    v_admin_role_id BIGINT;
BEGIN
    SELECT id_role INTO v_admin_role_id FROM role WHERE nom_role = 'ADMINISTRATEUR';

    IF v_admin_role_id IS NULL THEN
        RETURN NEW;
    END IF;

    IF NEW.id_role = v_admin_role_id THEN
        PERFORM 1 FROM role WHERE id_role = v_admin_role_id FOR UPDATE;

        IF EXISTS (
            SELECT 1 FROM utilisateur
            WHERE id_role = v_admin_role_id
              AND id_utilisateur <> COALESCE(NEW.id_utilisateur, -1)
        ) THEN
            RAISE EXCEPTION 'Un seul compte Administrateur est autorise.'
                USING ERRCODE = '23505';
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_utilisateur_admin_unique ON utilisateur;
CREATE TRIGGER trg_utilisateur_admin_unique
    BEFORE INSERT OR UPDATE OF id_role ON utilisateur
    FOR EACH ROW EXECUTE FUNCTION fn_utilisateur_admin_unique();

COMMIT;
