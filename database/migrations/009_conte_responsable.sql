-- =====================================================
-- ORANGIA - 009_conte_responsable.sql
-- Compte Responsable de test (pour accès espace Responsable)
-- À exécuter sur la MÊME base que db.properties (actuellement: orangia-project)
--
-- Identifiants de connexion (TEST) :
--   Identifiant : resp.user
--   Mot de passe: Resp123456
--   (pas de code admin pour Responsable)
--
-- Note: le Responsable doit être lié à une ferme (id_ferme).
--       Le script affecte la première ferme ACTIVE si aucune n'est trouvée.
-- =====================================================

BEGIN;

DO $$
DECLARE
    v_role_id BIGINT;
    v_user_id BIGINT;
    v_ferme_id BIGINT;
    v_has_hash BOOLEAN;
BEGIN
    SELECT id_role INTO v_role_id FROM ROLE WHERE nom_role = 'RESPONSABLE';
    IF v_role_id IS NULL THEN
        RAISE EXCEPTION 'Role RESPONSABLE introuvable. Exécuter 001_schema.sql puis 002_seed.sql.';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='utilisateur' AND column_name='mot_de_passe_hash'
    ) INTO v_has_hash;
    IF NOT v_has_hash THEN
        RAISE EXCEPTION 'Schéma UTILISATEUR non reconnu (mot_de_passe_hash manquant).';
    END IF;

    SELECT id_ferme INTO v_ferme_id
    FROM FERME
    WHERE statut = 'ACTIVE'
    ORDER BY id_ferme
    LIMIT 1;

    IF v_ferme_id IS NULL THEN
        RAISE EXCEPTION 'Aucune ferme ACTIVE trouvée. Exécuter 002_seed.sql (fermes).';
    END IF;

    SELECT u.id_utilisateur INTO v_user_id
    FROM UTILISATEUR u
    WHERE u.id_role = v_role_id OR UPPER(u.identifiant) IN ('RESPONSABLE','RESP','RESP.USER')
    ORDER BY (CASE WHEN UPPER(u.identifiant)='RESP.USER' THEN 0 ELSE 1 END), u.id_utilisateur
    LIMIT 1;

    IF v_user_id IS NULL THEN
        INSERT INTO UTILISATEUR (
            id_role, id_ferme, identifiant, mot_de_passe_hash, code_acces_hash,
            nom, prenom, telephone, email, statut
        ) VALUES (
            v_role_id, v_ferme_id, 'resp.user',
            'pbkdf2_sha256$v1$120000$3GWFhzFYLbNCocVQBq64BA$goU9vzhDg7fwmP0HB9VjGi/4z1p0Bbr1WS9INcWbChQ',
            NULL,
            'EL RESPONSABLE', 'Orangia', NULL, 'resp@orangia.local', 'ACTIF'
        );
        RAISE NOTICE 'Compte Responsable créé: identifiant=resp.user mot_de_passe=Resp123456 (ferme_id=%)', v_ferme_id;
    ELSE
        UPDATE UTILISATEUR
        SET identifiant='resp.user',
            mot_de_passe_hash='pbkdf2_sha256$v1$120000$3GWFhzFYLbNCocVQBq64BA$goU9vzhDg7fwmP0HB9VjGi/4z1p0Bbr1WS9INcWbChQ',
            code_acces_hash=NULL,
            nom=COALESCE(NULLIF(nom,''),'EL RESPONSABLE'),
            prenom=COALESCE(NULLIF(prenom,''),'Orangia'),
            email=COALESCE(NULLIF(email,''),'resp@orangia.local'),
            statut='ACTIF',
            id_ferme=COALESCE(id_ferme, v_ferme_id)
        WHERE id_utilisateur=v_user_id;
        RAISE NOTICE 'Compte Responsable existant réinitialisé (id=%): identifiant=resp.user mot_de_passe=Resp123456', v_user_id;
    END IF;
END $$;

COMMIT;
