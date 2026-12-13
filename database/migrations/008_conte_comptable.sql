-- =====================================================
-- ORANGIA - 008_conte_comptable.sql
-- Compte Comptable de test (pour accès espace Comptable)
-- À exécuter sur la MÊME base que db.properties (actuellement: orangia-project)
--
-- Identifiants de connexion (TEST) :
--   Identifiant : compta.user
--   Mot de passe: Compta123456
--   (pas de code admin pour Comptable)
-- =====================================================

BEGIN;

DO $$
DECLARE
    v_role_id BIGINT;
    v_user_id BIGINT;
    v_has_hash BOOLEAN;
BEGIN
    SELECT id_role INTO v_role_id FROM ROLE WHERE nom_role = 'COMPTABLE';
    IF v_role_id IS NULL THEN
        RAISE EXCEPTION 'Role COMPTABLE introuvable. Exécuter 001_schema.sql puis 002_seed.sql.';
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
    WHERE u.id_role = v_role_id OR UPPER(u.identifiant) IN ('COMPTABLE','COMPTA','COMPTA.USER')
    ORDER BY (CASE WHEN UPPER(u.identifiant)='COMPTA.USER' THEN 0 ELSE 1 END), u.id_utilisateur
    LIMIT 1;

    IF v_user_id IS NULL THEN
        INSERT INTO UTILISATEUR (
            id_role, id_ferme, identifiant, mot_de_passe_hash, code_acces_hash,
            nom, prenom, telephone, email, statut
        ) VALUES (
            v_role_id, NULL, 'compta.user',
            'pbkdf2_sha256$v1$120000$Wg+WSzdhzYviYxxcEQSxIw$1u/UFxVDP4NVM1M+GNE5NFSF7cjCvlxAvknSooLgteM',
            NULL,
            'EL COMPTABLE', 'Orangia', NULL, 'compta@orangia.local', 'ACTIF'
        );
        RAISE NOTICE 'Compte Comptable créé: identifiant=compta.user mot_de_passe=Compta123456';
    ELSE
        UPDATE UTILISATEUR
        SET identifiant='compta.user',
            mot_de_passe_hash='pbkdf2_sha256$v1$120000$Wg+WSzdhzYviYxxcEQSxIw$1u/UFxVDP4NVM1M+GNE5NFSF7cjCvlxAvknSooLgteM',
            code_acces_hash=NULL,
            nom=COALESCE(NULLIF(nom,''),'EL COMPTABLE'),
            prenom=COALESCE(NULLIF(prenom,''),'Orangia'),
            email=COALESCE(NULLIF(email,''),'compta@orangia.local'),
            statut='ACTIF',
            id_ferme=NULL
        WHERE id_utilisateur=v_user_id;
        RAISE NOTICE 'Compte Comptable existant réinitialisé (id=%): identifiant=compta.user mot_de_passe=Compta123456', v_user_id;
    END IF;
END $$;

COMMIT;
