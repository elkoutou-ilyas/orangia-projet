-- =====================================================
-- ORANGIA — VIEWS (003_views.sql / V018)
-- À exécuter APRÈS 001_schema.sql et 002_seed.sql
-- PostgreSQL 14+
-- =====================================================
-- Ce fichier :
--   1. Supprime les anciennes views (si elles existent)
--   2. Recrée les 7 views de base
--   3. Ajoute 5 views utilitaires pour les Dashboards
-- =====================================================

BEGIN;

-- =====================================================
-- 0. SUPPRESSION DES ANCIENNES VIEWS
-- =====================================================
DROP VIEW IF EXISTS V_STOCK_FERME CASCADE;
DROP VIEW IF EXISTS V_RECOLTES_PAR_FERME CASCADE;
DROP VIEW IF EXISTS V_EXPEDITIONS_PAR_FERME CASCADE;
DROP VIEW IF EXISTS V_SOLDE_CLIENT CASCADE;
DROP VIEW IF EXISTS V_SALAIRE_RESTANT CASCADE;
DROP VIEW IF EXISTS V_DEPENSES_PAR_FERME CASCADE;
DROP VIEW IF EXISTS V_PRESENCES_JOUR CASCADE;
DROP VIEW IF EXISTS V_EXPEDITION_PAIEMENT_STATUT CASCADE;
DROP VIEW IF EXISTS V_SALAIRE_PAIEMENT_STATUT CASCADE;
DROP VIEW IF EXISTS V_DASHBOARD_ADMIN CASCADE;
DROP VIEW IF EXISTS V_DASHBOARD_COMPTABLE CASCADE;
DROP VIEW IF EXISTS V_DASHBOARD_RH CASCADE;

-- =====================================================
-- 1. V_STOCK_FERME — Stock par ferme
-- =====================================================
-- Logique :
--   stock = SUM(récoltes ENREGISTREE)
--         - SUM(expéditions avec quantité effective)
--
-- Quantité effective :
--   - CONFIRMEE (is_current=TRUE)               → quantite_kg
--   - REVISION_EN_ATTENTE / ANNULATION_EN_ATTENTE
--     → quantité de la version précédente CONFIRMEE
--   - Autres (BROUILLON, EN_ATTENTE, etc.)      → 0
-- =====================================================
CREATE VIEW V_STOCK_FERME AS
WITH recoltes AS (
    SELECT
        p.id_ferme,
        COALESCE(SUM(r.quantite_kg), 0) AS total_recoltes
    FROM RECOLTE r
    JOIN PARCELLE p ON p.id_parcelle = r.id_parcelle
    WHERE r.statut = 'ENREGISTREE'
    GROUP BY p.id_ferme
),
expeditions_effective AS (
    -- Expéditions confirmées courantes
    SELECT id_ferme, quantite_kg
    FROM EXPEDITION
    WHERE statut = 'CONFIRMEE' AND is_current = TRUE

    UNION ALL

    -- Révisions / annulations en attente : on garde la quantité
    -- de la version précédente CONFIRMEE
    SELECT prev.id_ferme, prev.quantite_kg
    FROM EXPEDITION curr
    JOIN EXPEDITION prev ON prev.id_expedition = curr.id_version_precedente
    WHERE curr.is_current = TRUE
      AND curr.statut IN ('REVISION_EN_ATTENTE','ANNULATION_EN_ATTENTE')
      AND prev.statut = 'CONFIRMEE'
),
expeditions AS (
    SELECT
        id_ferme,
        COALESCE(SUM(quantite_kg), 0) AS total_expeditions
    FROM expeditions_effective
    GROUP BY id_ferme
)
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    f.statut                                       AS statut_ferme,
    COALESCE(r.total_recoltes, 0)                  AS total_recoltes,
    COALESCE(e.total_expeditions, 0)               AS total_expeditions,
    COALESCE(r.total_recoltes, 0)
      - COALESCE(e.total_expeditions, 0)           AS stock_disponible
FROM FERME f
LEFT JOIN recoltes    r ON r.id_ferme = f.id_ferme
LEFT JOIN expeditions e ON e.id_ferme = f.id_ferme;

-- =====================================================
-- 2. V_RECOLTES_PAR_FERME — Récoltes agrégées
-- =====================================================
CREATE VIEW V_RECOLTES_PAR_FERME AS
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    COUNT(r.id_recolte)                                AS nombre_recoltes,
    COALESCE(SUM(r.quantite_kg), 0)                    AS quantite_totale_kg,
    COALESCE(AVG(r.quantite_kg), 0)::NUMERIC(12,2)     AS quantite_moyenne_kg
FROM FERME f
LEFT JOIN PARCELLE p ON p.id_ferme = f.id_ferme
LEFT JOIN RECOLTE  r ON r.id_parcelle = p.id_parcelle
                     AND r.statut = 'ENREGISTREE'
GROUP BY f.id_ferme, f.code_ferme, f.nom_ferme;

-- =====================================================
-- 3. V_EXPEDITIONS_PAR_FERME — Expéditions agrégées
-- =====================================================
CREATE VIEW V_EXPEDITIONS_PAR_FERME AS
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    COUNT(e.id_expedition) FILTER (WHERE e.statut = 'CONFIRMEE')                  AS nombre_confirmees,
    COUNT(e.id_expedition) FILTER (WHERE e.statut = 'EN_ATTENTE_CONFIRMATION')    AS nombre_en_attente,
    COUNT(e.id_expedition) FILTER (WHERE e.statut = 'ANNULEE')                    AS nombre_annulees,
    COALESCE(SUM(e.quantite_kg)  FILTER (WHERE e.statut = 'CONFIRMEE'), 0)        AS quantite_expediee_kg,
    COALESCE(SUM(e.montant_total) FILTER (WHERE e.statut = 'CONFIRMEE'), 0)       AS montant_total_confirme
FROM FERME f
LEFT JOIN EXPEDITION e ON e.id_ferme = f.id_ferme AND e.is_current = TRUE
GROUP BY f.id_ferme, f.code_ferme, f.nom_ferme;

-- =====================================================
-- 4. V_SOLDE_CLIENT — Solde par client
-- =====================================================
-- montant_paye net = PAIEMENT - REMBOURSEMENT - ANNULATION_FINANCIERE
-- Calcul sur les expéditions CONFIRMEE et is_current = TRUE
-- =====================================================
CREATE VIEW V_SOLDE_CLIENT AS
WITH facture AS (
    SELECT
        e.id_client,
        COALESCE(SUM(e.montant_total), 0) AS montant_facture,
        COUNT(e.id_expedition)            AS nombre_expeditions
    FROM EXPEDITION e
    WHERE e.statut = 'CONFIRMEE' AND e.is_current = TRUE
    GROUP BY e.id_client
),
paiement AS (
    SELECT
        e.id_client,
        COALESCE(SUM(CASE
            WHEN p.type_operation = 'PAIEMENT' THEN p.montant
            WHEN p.type_operation IN ('REMBOURSEMENT','ANNULATION_FINANCIERE') THEN -p.montant
            ELSE 0
        END), 0) AS montant_net_paye
    FROM EXPEDITION e
    JOIN PAIEMENT_EXPEDITION p ON p.id_expedition = e.id_expedition
    WHERE e.statut = 'CONFIRMEE' AND e.is_current = TRUE
    GROUP BY e.id_client
)
SELECT
    c.id_client,
    c.code_client,
    c.nom_client,
    c.statut                                        AS statut_client,
    COALESCE(f.montant_facture, 0)                  AS montant_facture,
    COALESCE(p.montant_net_paye, 0)                 AS montant_paye,
    COALESCE(f.montant_facture, 0)
      - COALESCE(p.montant_net_paye, 0)             AS reste_a_payer,
    COALESCE(f.nombre_expeditions, 0)               AS nombre_expeditions
FROM CLIENT c
LEFT JOIN facture  f ON f.id_client = c.id_client
LEFT JOIN paiement p ON p.id_client = c.id_client;

-- =====================================================
-- 5. V_SALAIRE_RESTANT — Reste à payer par salaire
-- =====================================================
CREATE VIEW V_SALAIRE_RESTANT AS
SELECT
    s.id_salaire,
    s.id_ouvrier,
    s.id_ferme,
    s.periode_debut,
    s.periode_fin,
    s.montant_total,
    COALESCE(ps.total_paye, 0)                          AS total_paye,
    s.montant_total - COALESCE(ps.total_paye, 0)        AS reste_a_payer,
    CASE
        WHEN COALESCE(ps.total_paye, 0) = 0           THEN 'EN_ATTENTE'
        WHEN COALESCE(ps.total_paye, 0) >= s.montant_total THEN 'PAYE'
        ELSE 'PARTIEL'
    END AS statut_paiement
FROM SALAIRE s
LEFT JOIN (
    SELECT id_salaire, SUM(montant_paye) AS total_paye
    FROM PAIEMENT_SALAIRE
    GROUP BY id_salaire
) ps ON ps.id_salaire = s.id_salaire;

-- =====================================================
-- 6. V_DEPENSES_PAR_FERME — Dépenses agrégées
-- =====================================================
CREATE VIEW V_DEPENSES_PAR_FERME AS
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    COUNT(d.id_depense) FILTER (WHERE d.statut = 'ENREGISTREE') AS nombre_depenses,
    COUNT(d.id_depense) FILTER (WHERE d.statut = 'ANNULEE')     AS nombre_depenses_annulees,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE'), 0) AS montant_total_depenses,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'MAIN_OEUVRE'), 0) AS montant_main_oeuvre,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'MATERIEL'), 0)    AS montant_materiel,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'CARBURANT'), 0)   AS montant_carburant,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'IRRIGATION'), 0)  AS montant_irrigation,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'ELECTRICITE'), 0) AS montant_electricite
FROM FERME f
LEFT JOIN DEPENSE d ON d.id_ferme = f.id_ferme
GROUP BY f.id_ferme, f.code_ferme, f.nom_ferme;

-- =====================================================
-- 7. V_PRESENCES_JOUR — Statistiques par jour et par ferme
-- =====================================================
CREATE VIEW V_PRESENCES_JOUR AS
SELECT
    fp.id_ferme,
    fp.date_fiche                                     AS date_presence,
    COUNT(*)                                          AS total_enregistrements,
    COUNT(*) FILTER (WHERE p.statut_presence = 'PRESENT') AS presents,
    COUNT(*) FILTER (WHERE p.statut_presence = 'ABSENT')  AS absents,
    COUNT(*) FILTER (WHERE p.statut_presence = 'RETARD')  AS retards,
    COUNT(*) FILTER (WHERE p.statut_presence = 'PARTIEL') AS partiels,
    COUNT(*) FILTER (WHERE p.statut_presence = 'CONGE')   AS conges,
    COUNT(*) FILTER (WHERE p.absence_justifiee = TRUE)    AS absences_justifiees
FROM FICHE_PRESENCE fp
JOIN PRESENCE p ON p.id_fiche = fp.id_fiche
GROUP BY fp.id_ferme, fp.date_fiche;

-- =====================================================
-- 8. V_EXPEDITION_PAIEMENT_STATUT — Statut par expédition
-- =====================================================
CREATE VIEW V_EXPEDITION_PAIEMENT_STATUT AS
SELECT
    e.id_expedition,
    e.reference,
    e.id_ferme,
    e.id_client,
    e.date_expedition,
    e.statut                                            AS statut_expedition,
    e.montant_total,
    COALESCE(p.montant_net, 0)                          AS montant_paye,
    e.montant_total - COALESCE(p.montant_net, 0)        AS montant_restant,
    CASE
        WHEN e.statut <> 'CONFIRMEE'                     THEN NULL
        WHEN COALESCE(p.montant_net, 0) = 0              THEN 'EN_ATTENTE'
        WHEN COALESCE(p.montant_net, 0) >= e.montant_total THEN 'PAYE'
        ELSE 'PARTIEL'
    END AS statut_paiement
FROM EXPEDITION e
LEFT JOIN (
    SELECT
        id_expedition,
        COALESCE(SUM(CASE
            WHEN type_operation = 'PAIEMENT' THEN montant
            WHEN type_operation IN ('REMBOURSEMENT','ANNULATION_FINANCIERE') THEN -montant
            ELSE 0
        END), 0) AS montant_net
    FROM PAIEMENT_EXPEDITION
    GROUP BY id_expedition
) p ON p.id_expedition = e.id_expedition
WHERE e.is_current = TRUE;

-- =====================================================
-- 9. V_SALAIRE_PAIEMENT_STATUT — Statut paiement par salaire
-- =====================================================
CREATE VIEW V_SALAIRE_PAIEMENT_STATUT AS
SELECT
    s.id_salaire,
    s.id_ouvrier,
    s.id_ferme,
    s.periode_debut,
    s.periode_fin,
    s.montant_total,
    COALESCE(p.total_paye, 0)                           AS montant_paye,
    s.montant_total - COALESCE(p.total_paye, 0)         AS montant_restant,
    CASE
        WHEN COALESCE(p.total_paye, 0) = 0            THEN 'EN_ATTENTE'
        WHEN COALESCE(p.total_paye, 0) >= s.montant_total THEN 'PAYE'
        ELSE 'PARTIEL'
    END AS statut_paiement
FROM SALAIRE s
LEFT JOIN (
    SELECT id_salaire, SUM(montant_paye) AS total_paye
    FROM PAIEMENT_SALAIRE
    GROUP BY id_salaire
) p ON p.id_salaire = s.id_salaire;

-- =====================================================
-- 10. V_DASHBOARD_ADMIN — KPI globaux (1 ligne)
-- =====================================================
CREATE VIEW V_DASHBOARD_ADMIN AS
SELECT
    (SELECT COUNT(*) FROM FERME WHERE statut = 'ACTIVE')              AS nombre_fermes,
    (SELECT COUNT(*) FROM OUVRIER WHERE statut = 'ACTIF')             AS nombre_ouvriers,
    (SELECT COUNT(*) FROM UTILISATEUR WHERE statut = 'ACTIF')         AS nombre_utilisateurs_actifs,
    (SELECT COALESCE(SUM(quantite_kg), 0)
       FROM RECOLTE WHERE statut = 'ENREGISTREE')                     AS total_recoltes_kg,
    (SELECT COALESCE(SUM(quantite_kg), 0)
       FROM EXPEDITION
       WHERE statut = 'CONFIRMEE' AND is_current = TRUE)              AS total_expeditions_kg,
    (SELECT COALESCE(SUM(montant), 0)
       FROM DEPENSE WHERE statut = 'ENREGISTREE')                     AS total_depenses,
    (SELECT COUNT(*) FROM DEMANDE_DEPENSE
       WHERE statut = 'EN_ATTENTE')                                   AS demandes_depense_en_attente,
    (SELECT COALESCE(SUM(stock_disponible), 0)
       FROM V_STOCK_FERME)                                            AS stock_global;

-- =====================================================
-- 11. V_DASHBOARD_COMPTABLE — KPI comptables (1 ligne)
-- =====================================================
CREATE VIEW V_DASHBOARD_COMPTABLE AS
SELECT
    (SELECT COALESCE(SUM(quantite_kg), 0)
       FROM RECOLTE WHERE statut = 'ENREGISTREE')                     AS total_recoltes_kg,
    (SELECT COALESCE(SUM(stock_disponible), 0)
       FROM V_STOCK_FERME)                                            AS stock_global,
    (SELECT COUNT(*) FROM EXPEDITION
       WHERE statut = 'EN_ATTENTE_CONFIRMATION'
         AND is_current = TRUE)                                       AS expeditions_en_attente,
    (SELECT COALESCE(SUM(montant_total), 0)
       FROM EXPEDITION
       WHERE statut = 'CONFIRMEE' AND is_current = TRUE)              AS montant_ventes_confirmees,
    (SELECT COALESCE(SUM(reste_a_payer), 0)
       FROM V_SOLDE_CLIENT)                                           AS paiements_en_attente,
    (SELECT COALESCE(SUM(montant), 0)
       FROM DEPENSE WHERE statut = 'ENREGISTREE')                     AS total_depenses,
    (SELECT COUNT(*) FROM DEMANDE_DEPENSE
       WHERE statut = 'EN_ATTENTE')                                   AS demandes_depense_en_attente;

-- =====================================================
-- 12. V_DASHBOARD_RH — KPI RH (1 ligne)
-- =====================================================
CREATE VIEW V_DASHBOARD_RH AS
SELECT
    (SELECT COUNT(*) FROM OUVRIER WHERE statut = 'ACTIF')             AS total_ouvriers_actifs,
    (SELECT COUNT(*) FROM OUVRIER WHERE statut = 'INACTIF')           AS total_ouvriers_inactifs,
    (SELECT COUNT(*) FROM PRESENCE
       WHERE date_presence = CURRENT_DATE
         AND statut_presence = 'PRESENT')                             AS presents_aujourdhui,
    (SELECT COUNT(*) FROM PRESENCE
       WHERE date_presence = CURRENT_DATE
         AND statut_presence = 'ABSENT')                              AS absents_aujourdhui,
    (SELECT COUNT(*) FROM PRESENCE
       WHERE date_presence = CURRENT_DATE
         AND statut_presence = 'RETARD')                              AS retards_aujourdhui,
    (SELECT COUNT(*) FROM FICHE_PRESENCE
       WHERE statut IN ('TRANSMISE','EN_TRAITEMENT'))                 AS fiches_en_attente,
    (SELECT COALESCE(SUM(montant_total), 0)
       FROM SALAIRE
       WHERE periode_debut >= DATE_TRUNC('month', CURRENT_DATE)::DATE) AS masse_salariale_mois_courant,
    (SELECT COALESCE(SUM(reste_a_payer), 0)
       FROM V_SALAIRE_RESTANT
       WHERE statut_paiement <> 'PAYE')                               AS salaires_impayes;

-- =====================================================
-- 13. VERIFICATION FINALE
-- =====================================================
DO $$
DECLARE
    v_count INT;
BEGIN
    SELECT COUNT(*) INTO v_count
    FROM information_schema.views
    WHERE table_schema = 'public'
      AND table_name IN (
        'v_stock_ferme','v_recoltes_par_ferme','v_expeditions_par_ferme',
        'v_solde_client','v_salaire_restant','v_depenses_par_ferme',
        'v_presences_jour','v_expedition_paiement_statut',
        'v_salaire_paiement_statut','v_dashboard_admin',
        'v_dashboard_comptable','v_dashboard_rh'
      );
    IF v_count < 12 THEN
        RAISE EXCEPTION 'Attendu 12 views, trouvé %', v_count;
    END IF;

    RAISE NOTICE '✓ 12 views créées avec succès';
    RAISE NOTICE '  - 7 views de base';
    RAISE NOTICE '  - 3 views dashboard (Admin / Comptable / RH)';
    RAISE NOTICE '  - 2 views statut paiement (Expédition / Salaire)';
END $$;

COMMIT;-- =====================================================
-- ORANGIA — VIEWS (003_views.sql / V018)
-- À exécuter APRÈS 001_schema.sql et 002_seed.sql
-- PostgreSQL 14+
-- =====================================================
-- Ce fichier :
--   1. Supprime les anciennes views (si elles existent)
--   2. Recrée les 7 views de base
--   3. Ajoute 5 views utilitaires pour les Dashboards
-- =====================================================

BEGIN;

-- =====================================================
-- 0. SUPPRESSION DES ANCIENNES VIEWS
-- =====================================================
DROP VIEW IF EXISTS V_STOCK_FERME CASCADE;
DROP VIEW IF EXISTS V_RECOLTES_PAR_FERME CASCADE;
DROP VIEW IF EXISTS V_EXPEDITIONS_PAR_FERME CASCADE;
DROP VIEW IF EXISTS V_SOLDE_CLIENT CASCADE;
DROP VIEW IF EXISTS V_SALAIRE_RESTANT CASCADE;
DROP VIEW IF EXISTS V_DEPENSES_PAR_FERME CASCADE;
DROP VIEW IF EXISTS V_PRESENCES_JOUR CASCADE;
DROP VIEW IF EXISTS V_EXPEDITION_PAIEMENT_STATUT CASCADE;
DROP VIEW IF EXISTS V_SALAIRE_PAIEMENT_STATUT CASCADE;
DROP VIEW IF EXISTS V_DASHBOARD_ADMIN CASCADE;
DROP VIEW IF EXISTS V_DASHBOARD_COMPTABLE CASCADE;
DROP VIEW IF EXISTS V_DASHBOARD_RH CASCADE;

-- =====================================================
-- 1. V_STOCK_FERME — Stock par ferme
-- =====================================================
-- Logique :
--   stock = SUM(récoltes ENREGISTREE)
--         - SUM(expéditions avec quantité effective)
--
-- Quantité effective :
--   - CONFIRMEE (is_current=TRUE)               → quantite_kg
--   - REVISION_EN_ATTENTE / ANNULATION_EN_ATTENTE
--     → quantité de la version précédente CONFIRMEE
--   - Autres (BROUILLON, EN_ATTENTE, etc.)      → 0
-- =====================================================
CREATE VIEW V_STOCK_FERME AS
WITH recoltes AS (
    SELECT
        p.id_ferme,
        COALESCE(SUM(r.quantite_kg), 0) AS total_recoltes
    FROM RECOLTE r
    JOIN PARCELLE p ON p.id_parcelle = r.id_parcelle
    WHERE r.statut = 'ENREGISTREE'
    GROUP BY p.id_ferme
),
expeditions_effective AS (
    -- Expéditions confirmées courantes
    SELECT id_ferme, quantite_kg
    FROM EXPEDITION
    WHERE statut = 'CONFIRMEE' AND is_current = TRUE

    UNION ALL

    -- Révisions / annulations en attente : on garde la quantité
    -- de la version précédente CONFIRMEE
    SELECT prev.id_ferme, prev.quantite_kg
    FROM EXPEDITION curr
    JOIN EXPEDITION prev ON prev.id_expedition = curr.id_version_precedente
    WHERE curr.is_current = TRUE
      AND curr.statut IN ('REVISION_EN_ATTENTE','ANNULATION_EN_ATTENTE')
      AND prev.statut = 'CONFIRMEE'
),
expeditions AS (
    SELECT
        id_ferme,
        COALESCE(SUM(quantite_kg), 0) AS total_expeditions
    FROM expeditions_effective
    GROUP BY id_ferme
)
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    f.statut                                       AS statut_ferme,
    COALESCE(r.total_recoltes, 0)                  AS total_recoltes,
    COALESCE(e.total_expeditions, 0)               AS total_expeditions,
    COALESCE(r.total_recoltes, 0)
      - COALESCE(e.total_expeditions, 0)           AS stock_disponible
FROM FERME f
LEFT JOIN recoltes    r ON r.id_ferme = f.id_ferme
LEFT JOIN expeditions e ON e.id_ferme = f.id_ferme;

-- =====================================================
-- 2. V_RECOLTES_PAR_FERME — Récoltes agrégées
-- =====================================================
CREATE VIEW V_RECOLTES_PAR_FERME AS
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    COUNT(r.id_recolte)                                AS nombre_recoltes,
    COALESCE(SUM(r.quantite_kg), 0)                    AS quantite_totale_kg,
    COALESCE(AVG(r.quantite_kg), 0)::NUMERIC(12,2)     AS quantite_moyenne_kg
FROM FERME f
LEFT JOIN PARCELLE p ON p.id_ferme = f.id_ferme
LEFT JOIN RECOLTE  r ON r.id_parcelle = p.id_parcelle
                     AND r.statut = 'ENREGISTREE'
GROUP BY f.id_ferme, f.code_ferme, f.nom_ferme;

-- =====================================================
-- 3. V_EXPEDITIONS_PAR_FERME — Expéditions agrégées
-- =====================================================
CREATE VIEW V_EXPEDITIONS_PAR_FERME AS
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    COUNT(e.id_expedition) FILTER (WHERE e.statut = 'CONFIRMEE')                  AS nombre_confirmees,
    COUNT(e.id_expedition) FILTER (WHERE e.statut = 'EN_ATTENTE_CONFIRMATION')    AS nombre_en_attente,
    COUNT(e.id_expedition) FILTER (WHERE e.statut = 'ANNULEE')                    AS nombre_annulees,
    COALESCE(SUM(e.quantite_kg)  FILTER (WHERE e.statut = 'CONFIRMEE'), 0)        AS quantite_expediee_kg,
    COALESCE(SUM(e.montant_total) FILTER (WHERE e.statut = 'CONFIRMEE'), 0)       AS montant_total_confirme
FROM FERME f
LEFT JOIN EXPEDITION e ON e.id_ferme = f.id_ferme AND e.is_current = TRUE
GROUP BY f.id_ferme, f.code_ferme, f.nom_ferme;

-- =====================================================
-- 4. V_SOLDE_CLIENT — Solde par client
-- =====================================================
-- montant_paye net = PAIEMENT - REMBOURSEMENT - ANNULATION_FINANCIERE
-- Calcul sur les expéditions CONFIRMEE et is_current = TRUE
-- =====================================================
CREATE VIEW V_SOLDE_CLIENT AS
WITH facture AS (
    SELECT
        e.id_client,
        COALESCE(SUM(e.montant_total), 0) AS montant_facture,
        COUNT(e.id_expedition)            AS nombre_expeditions
    FROM EXPEDITION e
    WHERE e.statut = 'CONFIRMEE' AND e.is_current = TRUE
    GROUP BY e.id_client
),
paiement AS (
    SELECT
        e.id_client,
        COALESCE(SUM(CASE
            WHEN p.type_operation = 'PAIEMENT' THEN p.montant
            WHEN p.type_operation IN ('REMBOURSEMENT','ANNULATION_FINANCIERE') THEN -p.montant
            ELSE 0
        END), 0) AS montant_net_paye
    FROM EXPEDITION e
    JOIN PAIEMENT_EXPEDITION p ON p.id_expedition = e.id_expedition
    WHERE e.statut = 'CONFIRMEE' AND e.is_current = TRUE
    GROUP BY e.id_client
)
SELECT
    c.id_client,
    c.code_client,
    c.nom_client,
    c.statut                                        AS statut_client,
    COALESCE(f.montant_facture, 0)                  AS montant_facture,
    COALESCE(p.montant_net_paye, 0)                 AS montant_paye,
    COALESCE(f.montant_facture, 0)
      - COALESCE(p.montant_net_paye, 0)             AS reste_a_payer,
    COALESCE(f.nombre_expeditions, 0)               AS nombre_expeditions
FROM CLIENT c
LEFT JOIN facture  f ON f.id_client = c.id_client
LEFT JOIN paiement p ON p.id_client = c.id_client;

-- =====================================================
-- 5. V_SALAIRE_RESTANT — Reste à payer par salaire
-- =====================================================
CREATE VIEW V_SALAIRE_RESTANT AS
SELECT
    s.id_salaire,
    s.id_ouvrier,
    s.id_ferme,
    s.periode_debut,
    s.periode_fin,
    s.montant_total,
    COALESCE(ps.total_paye, 0)                          AS total_paye,
    s.montant_total - COALESCE(ps.total_paye, 0)        AS reste_a_payer,
    CASE
        WHEN COALESCE(ps.total_paye, 0) = 0           THEN 'EN_ATTENTE'
        WHEN COALESCE(ps.total_paye, 0) >= s.montant_total THEN 'PAYE'
        ELSE 'PARTIEL'
    END AS statut_paiement
FROM SALAIRE s
LEFT JOIN (
    SELECT id_salaire, SUM(montant_paye) AS total_paye
    FROM PAIEMENT_SALAIRE
    GROUP BY id_salaire
) ps ON ps.id_salaire = s.id_salaire;

-- =====================================================
-- 6. V_DEPENSES_PAR_FERME — Dépenses agrégées
-- =====================================================
CREATE VIEW V_DEPENSES_PAR_FERME AS
SELECT
    f.id_ferme,
    f.code_ferme,
    f.nom_ferme,
    COUNT(d.id_depense) FILTER (WHERE d.statut = 'ENREGISTREE') AS nombre_depenses,
    COUNT(d.id_depense) FILTER (WHERE d.statut = 'ANNULEE')     AS nombre_depenses_annulees,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE'), 0) AS montant_total_depenses,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'MAIN_OEUVRE'), 0) AS montant_main_oeuvre,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'MATERIEL'), 0)    AS montant_materiel,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'CARBURANT'), 0)   AS montant_carburant,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'IRRIGATION'), 0)  AS montant_irrigation,
    COALESCE(SUM(d.montant) FILTER (WHERE d.statut = 'ENREGISTREE' AND d.categorie = 'ELECTRICITE'), 0) AS montant_electricite
FROM FERME f
LEFT JOIN DEPENSE d ON d.id_ferme = f.id_ferme
GROUP BY f.id_ferme, f.code_ferme, f.nom_ferme;

-- =====================================================
-- 7. V_PRESENCES_JOUR — Statistiques par jour et par ferme
-- =====================================================
CREATE VIEW V_PRESENCES_JOUR AS
SELECT
    fp.id_ferme,
    fp.date_fiche                                     AS date_presence,
    COUNT(*)                                          AS total_enregistrements,
    COUNT(*) FILTER (WHERE p.statut_presence = 'PRESENT') AS presents,
    COUNT(*) FILTER (WHERE p.statut_presence = 'ABSENT')  AS absents,
    COUNT(*) FILTER (WHERE p.statut_presence = 'RETARD')  AS retards,
    COUNT(*) FILTER (WHERE p.statut_presence = 'PARTIEL') AS partiels,
    COUNT(*) FILTER (WHERE p.statut_presence = 'CONGE')   AS conges,
    COUNT(*) FILTER (WHERE p.absence_justifiee = TRUE)    AS absences_justifiees
FROM FICHE_PRESENCE fp
JOIN PRESENCE p ON p.id_fiche = fp.id_fiche
GROUP BY fp.id_ferme, fp.date_fiche;

-- =====================================================
-- 8. V_EXPEDITION_PAIEMENT_STATUT — Statut par expédition
-- =====================================================
CREATE VIEW V_EXPEDITION_PAIEMENT_STATUT AS
SELECT
    e.id_expedition,
    e.reference,
    e.id_ferme,
    e.id_client,
    e.date_expedition,
    e.statut                                            AS statut_expedition,
    e.montant_total,
    COALESCE(p.montant_net, 0)                          AS montant_paye,
    e.montant_total - COALESCE(p.montant_net, 0)        AS montant_restant,
    CASE
        WHEN e.statut <> 'CONFIRMEE'                     THEN NULL
        WHEN COALESCE(p.montant_net, 0) = 0              THEN 'EN_ATTENTE'
        WHEN COALESCE(p.montant_net, 0) >= e.montant_total THEN 'PAYE'
        ELSE 'PARTIEL'
    END AS statut_paiement
FROM EXPEDITION e
LEFT JOIN (
    SELECT
        id_expedition,
        COALESCE(SUM(CASE
            WHEN type_operation = 'PAIEMENT' THEN montant
            WHEN type_operation IN ('REMBOURSEMENT','ANNULATION_FINANCIERE') THEN -montant
            ELSE 0
        END), 0) AS montant_net
    FROM PAIEMENT_EXPEDITION
    GROUP BY id_expedition
) p ON p.id_expedition = e.id_expedition
WHERE e.is_current = TRUE;

-- =====================================================
-- 9. V_SALAIRE_PAIEMENT_STATUT — Statut paiement par salaire
-- =====================================================
CREATE VIEW V_SALAIRE_PAIEMENT_STATUT AS
SELECT
    s.id_salaire,
    s.id_ouvrier,
    s.id_ferme,
    s.periode_debut,
    s.periode_fin,
    s.montant_total,
    COALESCE(p.total_paye, 0)                           AS montant_paye,
    s.montant_total - COALESCE(p.total_paye, 0)         AS montant_restant,
    CASE
        WHEN COALESCE(p.total_paye, 0) = 0            THEN 'EN_ATTENTE'
        WHEN COALESCE(p.total_paye, 0) >= s.montant_total THEN 'PAYE'
        ELSE 'PARTIEL'
    END AS statut_paiement
FROM SALAIRE s
LEFT JOIN (
    SELECT id_salaire, SUM(montant_paye) AS total_paye
    FROM PAIEMENT_SALAIRE
    GROUP BY id_salaire
) p ON p.id_salaire = s.id_salaire;

-- =====================================================
-- 10. V_DASHBOARD_ADMIN — KPI globaux (1 ligne)
-- =====================================================
CREATE VIEW V_DASHBOARD_ADMIN AS
SELECT
    (SELECT COUNT(*) FROM FERME WHERE statut = 'ACTIVE')              AS nombre_fermes,
    (SELECT COUNT(*) FROM OUVRIER WHERE statut = 'ACTIF')             AS nombre_ouvriers,
    (SELECT COUNT(*) FROM UTILISATEUR WHERE statut = 'ACTIF')         AS nombre_utilisateurs_actifs,
    (SELECT COALESCE(SUM(quantite_kg), 0)
       FROM RECOLTE WHERE statut = 'ENREGISTREE')                     AS total_recoltes_kg,
    (SELECT COALESCE(SUM(quantite_kg), 0)
       FROM EXPEDITION
       WHERE statut = 'CONFIRMEE' AND is_current = TRUE)              AS total_expeditions_kg,
    (SELECT COALESCE(SUM(montant), 0)
       FROM DEPENSE WHERE statut = 'ENREGISTREE')                     AS total_depenses,
    (SELECT COUNT(*) FROM DEMANDE_DEPENSE
       WHERE statut = 'EN_ATTENTE')                                   AS demandes_depense_en_attente,
    (SELECT COALESCE(SUM(stock_disponible), 0)
       FROM V_STOCK_FERME)                                            AS stock_global;

-- =====================================================
-- 11. V_DASHBOARD_COMPTABLE — KPI comptables (1 ligne)
-- =====================================================
CREATE VIEW V_DASHBOARD_COMPTABLE AS
SELECT
    (SELECT COALESCE(SUM(quantite_kg), 0)
       FROM RECOLTE WHERE statut = 'ENREGISTREE')                     AS total_recoltes_kg,
    (SELECT COALESCE(SUM(stock_disponible), 0)
       FROM V_STOCK_FERME)                                            AS stock_global,
    (SELECT COUNT(*) FROM EXPEDITION
       WHERE statut = 'EN_ATTENTE_CONFIRMATION'
         AND is_current = TRUE)                                       AS expeditions_en_attente,
    (SELECT COALESCE(SUM(montant_total), 0)
       FROM EXPEDITION
       WHERE statut = 'CONFIRMEE' AND is_current = TRUE)              AS montant_ventes_confirmees,
    (SELECT COALESCE(SUM(reste_a_payer), 0)
       FROM V_SOLDE_CLIENT)                                           AS paiements_en_attente,
    (SELECT COALESCE(SUM(montant), 0)
       FROM DEPENSE WHERE statut = 'ENREGISTREE')                     AS total_depenses,
    (SELECT COUNT(*) FROM DEMANDE_DEPENSE
       WHERE statut = 'EN_ATTENTE')                                   AS demandes_depense_en_attente;

-- =====================================================
-- 12. V_DASHBOARD_RH — KPI RH (1 ligne)
-- =====================================================
CREATE VIEW V_DASHBOARD_RH AS
SELECT
    (SELECT COUNT(*) FROM OUVRIER WHERE statut = 'ACTIF')             AS total_ouvriers_actifs,
    (SELECT COUNT(*) FROM OUVRIER WHERE statut = 'INACTIF')           AS total_ouvriers_inactifs,
    (SELECT COUNT(*) FROM PRESENCE
       WHERE date_presence = CURRENT_DATE
         AND statut_presence = 'PRESENT')                             AS presents_aujourdhui,
    (SELECT COUNT(*) FROM PRESENCE
       WHERE date_presence = CURRENT_DATE
         AND statut_presence = 'ABSENT')                              AS absents_aujourdhui,
    (SELECT COUNT(*) FROM PRESENCE
       WHERE date_presence = CURRENT_DATE
         AND statut_presence = 'RETARD')                              AS retards_aujourdhui,
    (SELECT COUNT(*) FROM FICHE_PRESENCE
       WHERE statut IN ('TRANSMISE','EN_TRAITEMENT'))                 AS fiches_en_attente,
    (SELECT COALESCE(SUM(montant_total), 0)
       FROM SALAIRE
       WHERE periode_debut >= DATE_TRUNC('month', CURRENT_DATE)::DATE) AS masse_salariale_mois_courant,
    (SELECT COALESCE(SUM(reste_a_payer), 0)
       FROM V_SALAIRE_RESTANT
       WHERE statut_paiement <> 'PAYE')                               AS salaires_impayes;

-- =====================================================
-- 13. VERIFICATION FINALE
-- =====================================================
DO $$
DECLARE
    v_count INT;
BEGIN
    SELECT COUNT(*) INTO v_count
    FROM information_schema.views
    WHERE table_schema = 'public'
      AND table_name IN (
        'v_stock_ferme','v_recoltes_par_ferme','v_expeditions_par_ferme',
        'v_solde_client','v_salaire_restant','v_depenses_par_ferme',
        'v_presences_jour','v_expedition_paiement_statut',
        'v_salaire_paiement_statut','v_dashboard_admin',
        'v_dashboard_comptable','v_dashboard_rh'
      );
    IF v_count < 12 THEN
        RAISE EXCEPTION 'Attendu 12 views, trouvé %', v_count;
    END IF;

    RAISE NOTICE '✓ 12 views créées avec succès';
    RAISE NOTICE '  - 7 views de base';
    RAISE NOTICE '  - 3 views dashboard (Admin / Comptable / RH)';
    RAISE NOTICE '  - 2 views statut paiement (Expédition / Salaire)';
END $$;

COMMIT;