-- =====================================================
-- ORANGIA — SEED (002_seed.sql) - v2
-- SANS AUCUN UTILISATEUR (création via l'application)
-- À exécuter APRÈS 001_schema.sql
-- PostgreSQL 14+
-- =====================================================

BEGIN;

-- =====================================================
-- 1. ROLES (4 rôles statiques)
-- =====================================================
INSERT INTO ROLE (nom_role, description) VALUES
('ADMINISTRATEUR', 'Administration générale du système'),
('RESPONSABLE',    'Responsable de ferme'),
('RH',             'Gestion des ressources humaines'),
('COMPTABLE',      'Gestion financière');

-- =====================================================
-- 2. PARAMETRES SYSTEME (valeurs par défaut)
-- =====================================================
INSERT INTO PARAMETRE_SYSTEME (cle, valeur, description) VALUES
('HEURE_DEBUT_TRAVAIL',              '07:30', 'Heure officielle de début de travail'),
('HEURE_FIN_TRAVAIL',                '14:30', 'Heure officielle de fin de travail'),
('PRIME_CABRAN',                     '800',   'Prime mensuelle Cabran (DH)'),
('NOMBRE_ABSENCES_MAX_PRIME_CABRAN', '2',     'Nombre max absences injustifiées pour conserver prime'),
('BACKUP_DIRECTORY',                 '~/Orangia/backups/', 'Répertoire des sauvegardes'),
('DUREE_RETENTION_SAUVEGARDE_JOURS', '7',     'Durée de conservation des sauvegardes (jours)')
ON CONFLICT (cle) DO NOTHING;

-- =====================================================
-- 3. FERMES (3 fermes de démonstration)
-- =====================================================
INSERT INTO FERME (code_ferme, nom_ferme, localisation, superficie, statut) VALUES
('FRM-001', 'Ferme Agadir',    'Agadir',     120.00, 'ACTIVE'),
('FRM-002', 'Ferme Taroudant', 'Taroudant',   80.50, 'ACTIVE'),
('FRM-003', 'Ferme Marrakech', 'Marrakech',   95.00, 'ACTIVE');

-- =====================================================
-- 4. PARCELLES (2 par ferme)
-- =====================================================
INSERT INTO PARCELLE (id_ferme, code_parcelle, nom_parcelle, superficie,
                      variete_orange, nombre_arbres, annee_plantation, statut)
SELECT f.id_ferme, x.code, x.nom, x.sup, x.variete, x.arbres, x.annee, 'ACTIVE'
FROM FERME f
CROSS JOIN (VALUES
    ('FRM-001', 'PAR-001', 'Parcelle Nord',   12.50, 'Navel',      450, 2019),
    ('FRM-001', 'PAR-002', 'Parcelle Sud',    15.00, 'Maroc Late', 600, 2018),
    ('FRM-002', 'PAR-003', 'Parcelle Est',    10.00, 'Navel',      380, 2020),
    ('FRM-002', 'PAR-004', 'Parcelle Ouest',   9.50, 'Maroc Late', 320, 2021),
    ('FRM-003', 'PAR-005', 'Parcelle Centre', 11.00, 'Navel',      420, 2019),
    ('FRM-003', 'PAR-006', 'Parcelle Colline', 8.00, 'Maroc Late', 280, 2022)
) AS x(fk_ferme, code, nom, sup, variete, arbres, annee)
WHERE f.code_ferme = x.fk_ferme;

-- =====================================================
-- 5. OUVRIERS (2 par ferme)
-- =====================================================
INSERT INTO OUVRIER (code_ouvrier, nom, prenom, cin, date_naissance,
                     telephone, adresse, date_embauche, poste,
                     categorie_ouvrier, type_contrat, statut) VALUES
('OUV-001', 'AIT ALI',  'Mohamed', 'AB123456', '1985-03-15', '0600000011', 'Agadir',    '2022-01-15', 'Ouvrier agricole',  'NORMAL',  'PERMANENT',   'ACTIF'),
('OUV-002', 'EL FASSI', 'Youssef', 'CD234567', '1980-07-22', '0600000012', 'Agadir',    '2020-05-10', 'Chef d''équipe',    'CABRAN',  'PERMANENT',   'ACTIF'),
('OUV-003', 'AMRANI',   'Hassan',  'EF345678', '1990-11-08', '0600000013', 'Taroudant', '2023-02-01', 'Ouvrier agricole',  'NAIB',    'TEMPORAIRE',  'ACTIF'),
('OUV-004', 'BENANI',   'Aicha',   'GH456789', '1992-04-12', '0600000014', 'Taroudant', '2022-09-15', 'Ouvrière agricole', 'NORMAL',  'PERMANENT',   'ACTIF'),
('OUV-005', 'CHAKIR',   'Omar',    'IJ567890', '1988-09-30', '0600000015', 'Marrakech', '2021-06-20', 'Ouvrier agricole',  'NORMAL',  'JOURNALIER',  'ACTIF'),
('OUV-006', 'DAHMANI',  'Khadija', 'KL678901', '1995-01-25', '0600000016', 'Marrakech', '2023-10-05', 'Ouvrière agricole', 'NORMAL',  'TEMPORAIRE',  'ACTIF');

-- =====================================================
-- 6. AFFECTATIONS (cree_par = NULL - sera lié via l'UI)
-- =====================================================
INSERT INTO AFFECTATION_OUVRIER (id_ouvrier, id_ferme, date_debut, date_fin, motif, cree_par)
SELECT o.id_ouvrier, f.id_ferme, x.debut, NULL, 'Affectation initiale (seed)', NULL
FROM OUVRIER o
CROSS JOIN (VALUES
    ('OUV-001', 'FRM-001', (CURRENT_DATE - INTERVAL '180 days')::DATE),
    ('OUV-002', 'FRM-001', (CURRENT_DATE - INTERVAL '180 days')::DATE),
    ('OUV-003', 'FRM-002', (CURRENT_DATE - INTERVAL '120 days')::DATE),
    ('OUV-004', 'FRM-002', (CURRENT_DATE - INTERVAL '120 days')::DATE),
    ('OUV-005', 'FRM-003', (CURRENT_DATE - INTERVAL '90 days')::DATE),
    ('OUV-006', 'FRM-003', (CURRENT_DATE - INTERVAL '90 days')::DATE)
) AS x(code_ouvrier, code_ferme, debut)
JOIN FERME f ON f.code_ferme = x.code_ferme
WHERE o.code_ouvrier = x.code_ouvrier;

-- =====================================================
-- 7. TARIFS OUVRIERS
-- =====================================================
INSERT INTO TARIF_OUVRIER (id_ouvrier, mode_remuneration, montant, date_debut, date_fin)
SELECT o.id_ouvrier, x.mode, x.montant, x.debut, NULL
FROM OUVRIER o
CROSS JOIN (VALUES
    ('OUV-001', 'JOURNALIER', 120.00,  (CURRENT_DATE - INTERVAL '180 days')::DATE),
    ('OUV-002', 'MENSUEL',   3500.00,  (CURRENT_DATE - INTERVAL '180 days')::DATE),
    ('OUV-003', 'MENSUEL',   4000.00,  (CURRENT_DATE - INTERVAL '120 days')::DATE),
    ('OUV-004', 'JOURNALIER', 130.00,  (CURRENT_DATE - INTERVAL '120 days')::DATE),
    ('OUV-005', 'JOURNALIER', 125.00,  (CURRENT_DATE - INTERVAL '90 days')::DATE),
    ('OUV-006', 'HORAIRE',     18.00,  (CURRENT_DATE - INTERVAL '90 days')::DATE)
) AS x(code_ouvrier, mode, montant, debut)
WHERE o.code_ouvrier = x.code_ouvrier;

-- =====================================================
-- 8. CLIENTS
-- =====================================================
INSERT INTO CLIENT (code_client, nom_client, telephone, email, adresse, ville, statut, notes) VALUES
('CLI-001', 'Marjane Agadir', '0528000001', 'contact@marjane-agadir.ma', 'Zone Industrielle', 'Agadir',    'ACTIF', 'Client régulier'),
('CLI-002', 'Souk El Had',    '0528000002', 'contact@soukelhad.ma',      'Centre Ville',      'Taroudant', 'ACTIF', NULL),
('CLI-003', 'Marché Central', '0528000003', 'contact@marche-central.ma', 'Avenue Hassan II',  'Marrakech', 'ACTIF', 'Livraison hebdomadaire');

-- =====================================================
-- 9. VERIFICATION FINALE
-- =====================================================
DO $$
DECLARE
    v_count INT;
BEGIN
    SELECT COUNT(*) INTO v_count FROM ROLE;
    IF v_count <> 4 THEN RAISE EXCEPTION 'Attendu 4 rôles, trouvé %', v_count; END IF;

    SELECT COUNT(*) INTO v_count FROM UTILISATEUR;
    IF v_count <> 0 THEN
        RAISE EXCEPTION 'Aucun utilisateur ne doit être présent (trouvé %)', v_count;
    END IF;

    SELECT COUNT(*) INTO v_count FROM FERME;
    IF v_count <> 3 THEN RAISE EXCEPTION 'Attendu 3 fermes, trouvé %', v_count; END IF;

    SELECT COUNT(*) INTO v_count FROM OUVRIER;
    IF v_count <> 6 THEN RAISE EXCEPTION 'Attendu 6 ouvriers, trouvé %', v_count; END IF;

    RAISE NOTICE '✓ Seed (bootstrap) chargé avec succès';
    RAISE NOTICE '  - 4 rôles, 6 paramètres, 3 fermes, 6 parcelles, 6 ouvriers';
    RAISE NOTICE '  - 6 affectations, 6 tarifs, 3 clients';
    RAISE NOTICE '  - 0 utilisateur (création via UI au premier lancement)';
    RAISE NOTICE '  - Prochaine étape : lancer l''application et créer le compte Administrateur';
END $$;

COMMIT;
