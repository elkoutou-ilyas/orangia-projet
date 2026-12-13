-- =====================================================
-- ORANGIA - 007_conte_rh.sql
-- Compte RH de test (pour accès espace RH)
-- À exécuter sur la MÊME base que db.properties (actuellement: orangia-project)
--
-- Identifiants de connexion (TEST) :
--   Identifiant : rh.user
--   Mot de passe: Rh123456
--   (pas de code admin pour RH)
-- =====================================================

BEGIN;

DO $$
DECLARE
    v_role_id BIGINT;
    v_user_id BIGINT;
    v_has_hash BOOLEAN;
BEGIN
    SELECT id_role INTO v_role_id FROM ROLE WHERE nom_role = 'RH';
    IF v_role_id IS NULL THEN
        RAISE EXCEPTION 'Role RH introuvable. Exécuter 001_schema.sql puis 002_seed.sql.';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='utilisateur' AND column_name='mot_de_passe_hash'
    ) INTO v_has_hash;
    IF NOT v_has_hash THEN
        RAISE EXCEPTION 'Schéma UTILISATEUR non reconnu (mot_de_passe_hash manquant).';
    END IF;

    SELECT u.id_utilisateur INTO v_user_id
    FROM UTILISATEUR u
    WHERE u.id_role = v_role_id OR UPPER(u.identifiant) IN ('RH','RH.USER')
    ORDER BY (CASE WHEN UPPER(u.identifiant)='RH.USER' THEN 0 ELSE 1 END), u.id_utilisateur
    LIMIT 1;

    IF v_user_id IS NULL THEN
        INSERT INTO UTILISATEUR (
            id_role, id_ferme, identifiant, mot_de_passe_hash, code_acces_hash,
            nom, prenom, telephone, email, statut
        ) VALUES (
            v_role_id, NULL, 'rh.user',
            'pbkdf2_sha256$v1$120000$fx21Hnv0Tbiaym8/PS76Mw$dUEKGCcLMNcGPiHpkKk2p10QZUsnqzqlCx9WYdMBWQA',
            NULL,
            'EL RH', 'Orangia', NULL, 'rh@orangia.local', 'ACTIF'
        );
        RAISE NOTICE 'Compte RH créé: identifiant=rh.user mot_de_passe=Rh123456';
    ELSE
        UPDATE UTILISATEUR
        SET identifiant='rh.user',
            mot_de_passe_hash='pbkdf2_sha256$v1$120000$fx21Hnv0Tbiaym8/PS76Mw$dUEKGCcLMNcGPiHpkKk2p10QZUsnqzqlCx9WYdMBWQA',
            code_acces_hash=NULL,
            nom=COALESCE(NULLIF(nom,''),'EL RH'),
            prenom=COALESCE(NULLIF(prenom,''),'Orangia'),
            email=COALESCE(NULLIF(email,''),'rh@orangia.local'),
            statut='ACTIF',
            id_ferme=NULL
        WHERE id_utilisateur=v_user_id;
        RAISE NOTICE 'Compte RH existant réinitialisé (id=%): identifiant=rh.user mot_de_passe=Rh123456', v_user_id;
    END IF;
END $$;

COMMIT;
