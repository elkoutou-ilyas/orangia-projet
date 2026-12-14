-- =====================================================
-- ORANGIA - 006_conte_admine.sql
-- Compte Administrateur de test (pour accès espace Admin)
-- À exécuter sur la MÊME base que db.properties (actuellement: orangia-project)
--
-- Identifiants de connexion (TEST) :
--   Identifiant (login) : orangia.admin
--   Mot de passe        : Orangia123
--   Code admin          : ORANGIA123
--   Nom / Prénom        : EL ADMIN / Orangia
--   Rôle                : ADMINISTRATEUR
--   Statut              : ACTIF
-- =====================================================

BEGIN;

DO $$
DECLARE
    v_role_id  BIGINT;
    v_admin_id BIGINT;
    v_has_hash BOOLEAN;
BEGIN
    SELECT id_role INTO v_role_id
    FROM ROLE
    WHERE nom_role = 'ADMINISTRATEUR';

    IF v_role_id IS NULL THEN
        RAISE EXCEPTION 'Role ADMINISTRATEUR introuvable. Exécuter 001_schema.sql puis 002_seed.sql.';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'utilisateur' AND column_name = 'mot_de_passe_hash'
    ) INTO v_has_hash;

    IF NOT v_has_hash THEN
        RAISE EXCEPTION 'Schéma UTILISATEUR non reconnu (colonne mot_de_passe_hash introuvable). Exécuter les migrations 001-005.';
    END IF;

    SELECT u.id_utilisateur
    INTO v_admin_id
    FROM UTILISATEUR u
    WHERE u.id_role = v_role_id
    ORDER BY u.id_utilisateur
    LIMIT 1;

    IF v_admin_id IS NULL THEN
        INSERT INTO UTILISATEUR (
            id_role, id_ferme, identifiant,
            mot_de_passe_hash, code_acces_hash,
            nom, prenom, telephone, email, statut
        ) VALUES (
            v_role_id,
            NULL,
            'orangia.admin',
            'pbkdf2_sha256$v1$120000$nzK8ZrYXFHC0JBG8a8c4Sg$BOMwlq5U9YB2iqeQGAgZ6LbabbEVCIxw/4+FLy8Wp3Q',
            'orangia_admin_code$v1$150000$HhpgiBY0KfGmE0j+5rtEKA$UPKHAngbX3eUP3eUb2qzAYefeHSrfO4gavzDDpp0j5M',
            'EL ADMIN',
            'Orangia',
            NULL,
            'admin@orangia.local',
            'ACTIF'
        );
        RAISE NOTICE 'Compte Administrateur créé: identifiant=orangia.admin mot_de_passe=Orangia123 code=ORANGIA123';
    ELSE
        -- Admin déjà existant : on réinitialise le compte admin de test (dev) pour garantir un accès connu.
        UPDATE UTILISATEUR
        SET identifiant = 'orangia.admin',
            mot_de_passe_hash = 'pbkdf2_sha256$v1$120000$nzK8ZrYXFHC0JBG8a8c4Sg$BOMwlq5U9YB2iqeQGAgZ6LbabbEVCIxw/4+FLy8Wp3Q',
            code_acces_hash = 'orangia_admin_code$v1$150000$HhpgiBY0KfGmE0j+5rtEKA$UPKHAngbX3eUP3eUb2qzAYefeHSrfO4gavzDDpp0j5M',
            nom = COALESCE(NULLIF(nom, ''), 'EL ADMIN'),
            prenom = COALESCE(NULLIF(prenom, ''), 'Orangia'),
            email = COALESCE(NULLIF(email, ''), 'admin@orangia.local'),
            statut = 'ACTIF',
            id_ferme = NULL
        WHERE id_utilisateur = v_admin_id;

        RAISE NOTICE 'Compte Administrateur existant réinitialisé (id=%): identifiant=orangia.admin mot_de_passe=Orangia123 code=ORANGIA123', v_admin_id;
    END IF;
END $$;

COMMIT;
