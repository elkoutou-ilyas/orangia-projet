-- =====================================================
-- ORANGIA — MIGRATIONS COMPLÈTES (V001 → V017)
-- Fichier unique à exécuter en une seule fois
-- PostgreSQL 14+
-- =====================================================
-- Sommaire :
--   V001 : Init schema (tables de base)
--   V002 : Utilisateur (auth hardening + photo)
--   V003 : Expedition (statut unifié + versioning)
--   V004 : Paiement expedition (operations + observation)
--   V005 : Recolte (motif annulation)
--   V006 : Fiche presence (statuts)
--   V007 : Demande depense (motif refus)
--   V008 : Depense (fournisseur + annulation)
--   V009 : Ouvrier (cin, poste, contrat, naissance)
--   V010 : Salaire (unicite periode)
--   V011 : Parametre systeme (date modif)
--   V012 : Journal action (anciennes/nouvelles valeurs)
--   V013 : Sauvegarde (table manquante)
--   V014 : Tentative connexion (rate limiting)
--   V015 : Client (notes)
--   V016 : Checks enum (toutes tables)
--   V017 : Index document polymorphe
-- =====================================================

BEGIN;

-- =====================================================
-- ===== V001 : INIT SCHEMA ============================
-- =====================================================

-- ---- AUTHENTIFICATION ----
CREATE TABLE ROLE (
    id_role BIGSERIAL PRIMARY KEY,
    nom_role VARCHAR(50) NOT NULL UNIQUE,
    description TEXT
);

CREATE TABLE FERME (
    id_ferme BIGSERIAL PRIMARY KEY,
    code_ferme VARCHAR(30) NOT NULL UNIQUE,
    nom_ferme VARCHAR(100) NOT NULL,
    localisation VARCHAR(255) NOT NULL,
    superficie NUMERIC(10,2) NOT NULL CHECK (superficie > 0),
    statut VARCHAR(20) NOT NULL,
    date_creation TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE UTILISATEUR (
    id_utilisateur BIGSERIAL PRIMARY KEY,
    id_role BIGINT NOT NULL,
    id_ferme BIGINT NULL,
    identifiant VARCHAR(100) NOT NULL UNIQUE,
    mot_de_passe TEXT NOT NULL,
    code_acces_hash TEXT NULL,
    nom VARCHAR(100) NOT NULL,
    prenom VARCHAR(100) NOT NULL,
    telephone VARCHAR(20),
    email VARCHAR(150),
    statut VARCHAR(20) NOT NULL,
    date_creation TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    derniere_connexion TIMESTAMPTZ,
    CONSTRAINT fk_utilisateur_role FOREIGN KEY (id_role) REFERENCES ROLE(id_role),
    CONSTRAINT fk_utilisateur_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme)
);

-- ---- PARCELLES ----
CREATE TABLE PARCELLE (
    id_parcelle BIGSERIAL PRIMARY KEY,
    id_ferme BIGINT NOT NULL,
    code_parcelle VARCHAR(30) NOT NULL,
    nom_parcelle VARCHAR(100) NOT NULL,
    superficie NUMERIC(10,2) NOT NULL CHECK (superficie > 0),
    variete_orange VARCHAR(100),
    nombre_arbres INTEGER CHECK (nombre_arbres >= 0),
    annee_plantation INTEGER,
    statut VARCHAR(20) NOT NULL,
    CONSTRAINT fk_parcelle_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT uk_parcelle UNIQUE (id_ferme, code_parcelle)
);

-- ---- OUVRIERS ----
CREATE TABLE OUVRIER (
    id_ouvrier BIGSERIAL PRIMARY KEY,
    code_ouvrier VARCHAR(30) NOT NULL UNIQUE,
    nom VARCHAR(100) NOT NULL,
    prenom VARCHAR(100) NOT NULL,
    telephone VARCHAR(20),
    adresse TEXT,
    date_embauche DATE NOT NULL,
    categorie_ouvrier VARCHAR(20) NOT NULL,
    statut VARCHAR(20) NOT NULL
);

CREATE TABLE AFFECTATION_OUVRIER (
    id_affectation BIGSERIAL PRIMARY KEY,
    id_ouvrier BIGINT NOT NULL,
    id_ferme BIGINT NOT NULL,
    date_debut DATE NOT NULL,
    date_fin DATE,
    motif TEXT,
    cree_par BIGINT,
    CONSTRAINT fk_affectation_ouvrier FOREIGN KEY (id_ouvrier) REFERENCES OUVRIER(id_ouvrier),
    CONSTRAINT fk_affectation_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT fk_affectation_createur FOREIGN KEY (cree_par) REFERENCES UTILISATEUR(id_utilisateur)
);

CREATE TABLE TARIF_OUVRIER (
    id_tarif BIGSERIAL PRIMARY KEY,
    id_ouvrier BIGINT NOT NULL,
    mode_remuneration VARCHAR(20) NOT NULL,
    montant NUMERIC(12,2) NOT NULL CHECK (montant >= 0),
    date_debut DATE NOT NULL,
    date_fin DATE,
    CONSTRAINT fk_tarif_ouvrier FOREIGN KEY (id_ouvrier) REFERENCES OUVRIER(id_ouvrier)
);

-- ---- PRESENCES ----
CREATE TABLE FICHE_PRESENCE (
    id_fiche BIGSERIAL PRIMARY KEY,
    id_ferme BIGINT NOT NULL,
    date_fiche DATE NOT NULL,
    statut VARCHAR(20) NOT NULL,
    transmis_par BIGINT,
    valide_par BIGINT,
    observation TEXT,
    CONSTRAINT fk_fiche_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT fk_fiche_transmis FOREIGN KEY (transmis_par) REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT fk_fiche_valide FOREIGN KEY (valide_par) REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT uk_fiche_jour UNIQUE (id_ferme, date_fiche)
);

CREATE TABLE PRESENCE (
    id_presence BIGSERIAL PRIMARY KEY,
    id_fiche BIGINT NOT NULL,
    id_ouvrier BIGINT NOT NULL,
    date_presence DATE NOT NULL,
    statut_presence VARCHAR(20) NOT NULL,
    heure_arrivee TIME,
    heure_depart TIME,
    heure_debut_appliquee TIME,
    heure_fin_appliquee TIME,
    absence_justifiee BOOLEAN DEFAULT FALSE,
    justification_acceptee BOOLEAN DEFAULT FALSE,
    observation TEXT,
    CONSTRAINT fk_presence_fiche FOREIGN KEY (id_fiche) REFERENCES FICHE_PRESENCE(id_fiche),
    CONSTRAINT fk_presence_ouvrier FOREIGN KEY (id_ouvrier) REFERENCES OUVRIER(id_ouvrier),
    CONSTRAINT uk_presence_jour UNIQUE (id_ouvrier, date_presence)
);

-- ---- DOCUMENTS ----
CREATE TABLE DOCUMENT (
    id_document BIGSERIAL PRIMARY KEY,
    nom_fichier VARCHAR(255) NOT NULL,
    chemin_fichier TEXT NOT NULL,
    extension VARCHAR(10),
    type_mime VARCHAR(100),
    taille_octets BIGINT,
    type_operation VARCHAR(50),
    id_operation BIGINT,
    ajoute_par BIGINT,
    CONSTRAINT fk_document_user FOREIGN KEY (ajoute_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- CORRECTIONS ----
CREATE TABLE DEMANDE_CORRECTION (
    id_demande_correction BIGSERIAL PRIMARY KEY,
    id_presence BIGINT NOT NULL,
    demande_par BIGINT NOT NULL,
    motif VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    document_id BIGINT,
    statut VARCHAR(20) NOT NULL,
    traitee_par BIGINT,
    commentaire_rh TEXT,
    CONSTRAINT fk_correction_presence FOREIGN KEY (id_presence) REFERENCES PRESENCE(id_presence),
    CONSTRAINT fk_correction_demandeur FOREIGN KEY (demande_par) REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT fk_correction_document FOREIGN KEY (document_id) REFERENCES DOCUMENT(id_document),
    CONSTRAINT fk_correction_rh FOREIGN KEY (traitee_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- SALAIRES ----
CREATE TABLE SALAIRE (
    id_salaire BIGSERIAL PRIMARY KEY,
    id_ouvrier BIGINT NOT NULL,
    id_ferme BIGINT NOT NULL,
    id_tarif BIGINT NOT NULL,
    periode_debut DATE NOT NULL,
    periode_fin DATE NOT NULL,
    montant_base NUMERIC(12,2) NOT NULL,
    montant_prime NUMERIC(12,2) NOT NULL DEFAULT 0,
    montant_total NUMERIC(12,2) NOT NULL,
    detail_calcul JSONB,
    CONSTRAINT fk_salaire_ouvrier FOREIGN KEY (id_ouvrier) REFERENCES OUVRIER(id_ouvrier),
    CONSTRAINT fk_salaire_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT fk_salaire_tarif FOREIGN KEY (id_tarif) REFERENCES TARIF_OUVRIER(id_tarif)
);

CREATE TABLE PAIEMENT_SALAIRE (
    id_paiement_salaire BIGSERIAL PRIMARY KEY,
    id_salaire BIGINT NOT NULL,
    montant_paye NUMERIC(12,2) NOT NULL,
    date_paiement DATE NOT NULL,
    mode_paiement VARCHAR(30),
    reference VARCHAR(100),
    enregistre_par BIGINT,
    CONSTRAINT fk_paiement_salaire FOREIGN KEY (id_salaire) REFERENCES SALAIRE(id_salaire),
    CONSTRAINT fk_paiement_salaire_user FOREIGN KEY (enregistre_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- RECOLTES ----
CREATE TABLE RECOLTE (
    id_recolte BIGSERIAL PRIMARY KEY,
    id_parcelle BIGINT NOT NULL,
    reference VARCHAR(40) NOT NULL UNIQUE,
    date_recolte DATE NOT NULL,
    quantite_kg NUMERIC(12,2) NOT NULL CHECK (quantite_kg > 0),
    qualite VARCHAR(20),
    statut VARCHAR(20) NOT NULL,
    observation TEXT,
    cree_par BIGINT,
    CONSTRAINT fk_recolte_parcelle FOREIGN KEY (id_parcelle) REFERENCES PARCELLE(id_parcelle),
    CONSTRAINT fk_recolte_user FOREIGN KEY (cree_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- CLIENTS ----
CREATE TABLE CLIENT (
    id_client BIGSERIAL PRIMARY KEY,
    code_client VARCHAR(30) NOT NULL UNIQUE,
    nom_client VARCHAR(150) NOT NULL,
    telephone VARCHAR(20),
    email VARCHAR(150),
    adresse TEXT,
    ville VARCHAR(100),
    statut VARCHAR(20) NOT NULL
);

-- ---- EXPEDITIONS ----
CREATE TABLE EXPEDITION (
    id_expedition BIGSERIAL PRIMARY KEY,
    id_ferme BIGINT NOT NULL,
    id_client BIGINT NOT NULL,
    reference VARCHAR(40) NOT NULL UNIQUE,
    date_expedition DATE NOT NULL,
    quantite_kg NUMERIC(12,2) NOT NULL CHECK (quantite_kg > 0),
    quantite_facturee NUMERIC(12,2) CHECK (quantite_facturee >= 0),
    prix_unitaire NUMERIC(12,2) CHECK (prix_unitaire >= 0),
    montant_total NUMERIC(16,2) CHECK (montant_total >= 0),
    statut_expedition VARCHAR(30) NOT NULL,
    statut_confirmation VARCHAR(25) NOT NULL,
    motif_refus TEXT,
    confirme_par BIGINT,
    cree_par BIGINT NOT NULL,
    observation TEXT,
    CONSTRAINT fk_expedition_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT fk_expedition_client FOREIGN KEY (id_client) REFERENCES CLIENT(id_client),
    CONSTRAINT fk_expedition_confirme FOREIGN KEY (confirme_par) REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT fk_expedition_createur FOREIGN KEY (cree_par) REFERENCES UTILISATEUR(id_utilisateur)
);

CREATE TABLE PAIEMENT_EXPEDITION (
    id_paiement BIGSERIAL PRIMARY KEY,
    id_expedition BIGINT NOT NULL,
    montant_paye NUMERIC(12,2) NOT NULL CHECK (montant_paye > 0),
    date_paiement DATE NOT NULL,
    mode_paiement VARCHAR(30),
    reference VARCHAR(100),
    enregistre_par BIGINT,
    CONSTRAINT fk_paiement_expedition FOREIGN KEY (id_expedition) REFERENCES EXPEDITION(id_expedition),
    CONSTRAINT fk_paiement_expedition_user FOREIGN KEY (enregistre_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- DEPENSES ----
CREATE TABLE DEMANDE_DEPENSE (
    id_demande BIGSERIAL PRIMARY KEY,
    id_ferme BIGINT NOT NULL,
    reference VARCHAR(40) NOT NULL UNIQUE,
    sujet VARCHAR(150) NOT NULL,
    categorie VARCHAR(80),
    montant_estime NUMERIC(12,2) CHECK (montant_estime >= 0),
    description TEXT,
    justification TEXT,
    statut VARCHAR(20) NOT NULL,
    cree_par BIGINT NOT NULL,
    traitee_par BIGINT,
    commentaire_comptable TEXT,
    CONSTRAINT fk_demande_depense_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT fk_demande_depense_createur FOREIGN KEY (cree_par) REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT fk_demande_depense_traitement FOREIGN KEY (traitee_par) REFERENCES UTILISATEUR(id_utilisateur)
);

CREATE TABLE DEPENSE (
    id_depense BIGSERIAL PRIMARY KEY,
    id_ferme BIGINT NOT NULL,
    id_demande BIGINT,
    reference VARCHAR(40) NOT NULL UNIQUE,
    categorie VARCHAR(80),
    description TEXT,
    montant NUMERIC(12,2) NOT NULL CHECK (montant >= 0),
    date_depense DATE NOT NULL,
    mode_paiement VARCHAR(30),
    statut VARCHAR(20),
    enregistre_par BIGINT,
    CONSTRAINT fk_depense_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme),
    CONSTRAINT fk_depense_demande FOREIGN KEY (id_demande) REFERENCES DEMANDE_DEPENSE(id_demande),
    CONSTRAINT fk_depense_user FOREIGN KEY (enregistre_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- NOTIFICATIONS ----
CREATE TABLE NOTIFICATION (
    id_notification BIGSERIAL PRIMARY KEY,
    id_utilisateur BIGINT NOT NULL,
    titre VARCHAR(150) NOT NULL,
    message TEXT NOT NULL,
    type_notification VARCHAR(50),
    lu BOOLEAN NOT NULL DEFAULT FALSE,
    date_creation TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notification_user FOREIGN KEY (id_utilisateur) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- JOURNAL ACTION ----
CREATE TABLE JOURNAL_ACTION (
    id_action BIGSERIAL PRIMARY KEY,
    id_utilisateur BIGINT NOT NULL,
    id_ferme BIGINT,
    action VARCHAR(100) NOT NULL,
    type_operation VARCHAR(50),
    id_operation BIGINT,
    description TEXT,
    date_action TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_journal_user FOREIGN KEY (id_utilisateur) REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT fk_journal_ferme FOREIGN KEY (id_ferme) REFERENCES FERME(id_ferme)
);

-- ---- PARAMETRES SYSTEME ----
CREATE TABLE PARAMETRE_SYSTEME (
    id_parametre BIGSERIAL PRIMARY KEY,
    cle VARCHAR(100) NOT NULL UNIQUE,
    valeur TEXT,
    description TEXT,
    modifie_par BIGINT,
    CONSTRAINT fk_parametre_user FOREIGN KEY (modifie_par) REFERENCES UTILISATEUR(id_utilisateur)
);

-- ---- INDEX DE BASE ----
CREATE INDEX idx_utilisateur_role ON UTILISATEUR(id_role);
CREATE INDEX idx_utilisateur_ferme ON UTILISATEUR(id_ferme);
CREATE INDEX idx_presence_fiche ON PRESENCE(id_fiche);
CREATE INDEX idx_recolte_parcelle ON RECOLTE(id_parcelle);
CREATE INDEX idx_expedition_ferme ON EXPEDITION(id_ferme);
CREATE INDEX idx_expedition_client ON EXPEDITION(id_client);
CREATE INDEX idx_notification_user ON NOTIFICATION(id_utilisateur);
CREATE INDEX idx_journal_user ON JOURNAL_ACTION(id_utilisateur);

-- =====================================================
-- ===== V002 : UTILISATEUR (auth + photo) =============
-- =====================================================

-- Renommer mot_de_passe -> mot_de_passe_hash
ALTER TABLE UTILISATEUR RENAME COLUMN mot_de_passe TO mot_de_passe_hash;

-- Photo de profil (PDF Admin §4)
ALTER TABLE UTILISATEUR ADD COLUMN photo_path TEXT NULL;

-- CHECK statut
ALTER TABLE UTILISATEUR ADD CONSTRAINT chk_utilisateur_statut
    CHECK (statut IN ('ACTIF','DESACTIVE','SUSPENDU'));

-- CHECK code_acces_hash : trigger car subquery interdit dans CHECK
CREATE OR REPLACE FUNCTION fn_utilisateur_validate()
RETURNS TRIGGER AS $$
DECLARE
    v_admin_role_id BIGINT;
    v_resp_role_id BIGINT;
BEGIN
    SELECT id_role INTO v_admin_role_id FROM ROLE WHERE nom_role = 'ADMINISTRATEUR';
    SELECT id_role INTO v_resp_role_id  FROM ROLE WHERE nom_role = 'RESPONSABLE';

    IF NEW.id_role = v_admin_role_id AND NEW.code_acces_hash IS NULL THEN
        RAISE EXCEPTION 'code_acces_hash obligatoire pour ADMINISTRATEUR';
    END IF;

    IF NEW.id_role <> v_admin_role_id AND NEW.code_acces_hash IS NOT NULL THEN
        RAISE EXCEPTION 'code_acces_hash doit etre NULL pour non-ADMINISTRATEUR';
    END IF;

    IF NEW.id_role = v_resp_role_id AND NEW.id_ferme IS NULL THEN
        RAISE EXCEPTION 'id_ferme obligatoire pour RESPONSABLE';
    END IF;

    IF NEW.id_role <> v_resp_role_id AND NEW.id_ferme IS NOT NULL THEN
        RAISE EXCEPTION 'id_ferme doit etre NULL pour non-RESPONSABLE';
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_utilisateur_validate
    BEFORE INSERT OR UPDATE ON UTILISATEUR
    FOR EACH ROW EXECUTE FUNCTION fn_utilisateur_validate();

-- =====================================================
-- ===== V003 : EXPEDITION (statut unifie + versions) ===
-- =====================================================

-- Colonne unifiee statut
ALTER TABLE EXPEDITION ADD COLUMN statut VARCHAR(30) NULL;

-- Migration des donnees existantes : fusionner les 2 anciens statuts
UPDATE EXPEDITION SET statut = CASE
    WHEN statut_expedition = 'BROUILLON'                          THEN 'BROUILLON'
    WHEN statut_expedition = 'EN_ATTENTE_CONFIRMATION'
         AND statut_confirmation = 'EN_ATTENTE'                   THEN 'EN_ATTENTE_CONFIRMATION'
    WHEN statut_expedition = 'EN_ATTENTE_CONFIRMATION'
         AND statut_confirmation = 'CONFIRMEE'                    THEN 'CONFIRMEE'
    WHEN statut_expedition = 'EN_ATTENTE_CONFIRMATION'
         AND statut_confirmation = 'REFUSEE'                      THEN 'REFUSEE'
    WHEN statut_expedition = 'CONFIRMEE'                          THEN 'CONFIRMEE'
    WHEN statut_expedition = 'ANNULEE'                            THEN 'ANNULEE'
    ELSE 'BROUILLON'
END;

-- Rendre statut obligatoire et supprimer anciennes colonnes
ALTER TABLE EXPEDITION ALTER COLUMN statut SET NOT NULL;
ALTER TABLE EXPEDITION ALTER COLUMN statut SET DEFAULT 'BROUILLON';
ALTER TABLE EXPEDITION DROP COLUMN statut_expedition;
ALTER TABLE EXPEDITION DROP COLUMN statut_confirmation;

-- CHECK sur les 7 valeurs
ALTER TABLE EXPEDITION ADD CONSTRAINT chk_expedition_statut
    CHECK (statut IN (
        'BROUILLON','EN_ATTENTE_CONFIRMATION','CONFIRMEE','REFUSEE',
        'REVISION_EN_ATTENTE','ANNULATION_EN_ATTENTE','ANNULEE'
    ));

-- Historique des versions
ALTER TABLE EXPEDITION ADD COLUMN version INT NOT NULL DEFAULT 1;
ALTER TABLE EXPEDITION ADD COLUMN is_current BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE EXPEDITION ADD COLUMN id_version_precedente BIGINT NULL
    REFERENCES EXPEDITION(id_expedition);
ALTER TABLE EXPEDITION ADD COLUMN date_creation TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE EXPEDITION ADD COLUMN date_modification TIMESTAMPTZ NULL;

-- Index : une seule version courante par reference
CREATE UNIQUE INDEX ux_expedition_current
    ON EXPEDITION(reference) WHERE is_current = TRUE;

-- =====================================================
-- ===== V004 : PAIEMENT_EXPEDITION ====================
-- =====================================================

ALTER TABLE PAIEMENT_EXPEDITION RENAME COLUMN montant_paye TO montant;

ALTER TABLE PAIEMENT_EXPEDITION ADD COLUMN type_operation VARCHAR(30) NOT NULL DEFAULT 'PAIEMENT';
ALTER TABLE PAIEMENT_EXPEDITION ADD CONSTRAINT chk_paiement_type
    CHECK (type_operation IN ('PAIEMENT','REMBOURSEMENT','ANNULATION_FINANCIERE'));

ALTER TABLE PAIEMENT_EXPEDITION ADD CONSTRAINT chk_paiement_montant
    CHECK (montant > 0);

ALTER TABLE PAIEMENT_EXPEDITION ADD COLUMN observation TEXT NULL;

-- Reference obligatoire et unique
-- (si donnees existantes sans reference, on genere une valeur unique)
UPDATE PAIEMENT_EXPEDITION
SET reference = 'PAI-AUTO-' || id_paiement
WHERE reference IS NULL;

ALTER TABLE PAIEMENT_EXPEDITION ALTER COLUMN reference SET NOT NULL;
ALTER TABLE PAIEMENT_EXPEDITION ADD CONSTRAINT uk_paiement_reference UNIQUE (reference);

-- =====================================================
-- ===== V005 : RECOLTE ================================
-- =====================================================

ALTER TABLE RECOLTE ADD COLUMN motif_annulation TEXT NULL;
ALTER TABLE RECOLTE ADD COLUMN annule_par BIGINT NULL REFERENCES UTILISATEUR(id_utilisateur);
ALTER TABLE RECOLTE ADD COLUMN date_annulation TIMESTAMPTZ NULL;

ALTER TABLE RECOLTE ADD CONSTRAINT chk_recolte_statut
    CHECK (statut IN ('ENREGISTREE','ANNULEE'));

ALTER TABLE RECOLTE ADD CONSTRAINT chk_recolte_motif
    CHECK ((statut = 'ANNULEE' AND motif_annulation IS NOT NULL) OR statut = 'ENREGISTREE');

-- =====================================================
-- ===== V006 : FICHE_PRESENCE =========================
-- =====================================================

-- Migration donnees existantes : A_CORRIGER -> RETOURNEE
UPDATE FICHE_PRESENCE SET statut = 'RETOURNEE' WHERE statut = 'A_CORRIGER';

ALTER TABLE FICHE_PRESENCE ADD CONSTRAINT chk_fiche_statut
    CHECK (statut IN ('BROUILLON','TRANSMISE','EN_TRAITEMENT','VALIDEE','RETOURNEE'));

-- =====================================================
-- ===== V007 : DEMANDE_DEPENSE ========================
-- =====================================================

ALTER TABLE DEMANDE_DEPENSE ADD COLUMN motif_refus TEXT NULL;
ALTER TABLE DEMANDE_DEPENSE ADD COLUMN date_demande TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE DEMANDE_DEPENSE ADD COLUMN date_decision TIMESTAMPTZ NULL;

ALTER TABLE DEMANDE_DEPENSE ADD CONSTRAINT chk_demande_statut
    CHECK (statut IN ('EN_ATTENTE','ACCEPTEE','REFUSEE','ANNULEE'));

ALTER TABLE DEMANDE_DEPENSE ADD CONSTRAINT chk_motif_refus
    CHECK ((statut = 'REFUSEE' AND motif_refus IS NOT NULL) OR statut <> 'REFUSEE');

-- =====================================================
-- ===== V008 : DEPENSE ================================
-- =====================================================

ALTER TABLE DEPENSE ADD COLUMN fournisseur VARCHAR(150) NULL;
ALTER TABLE DEPENSE ADD COLUMN motif_annulation TEXT NULL;
ALTER TABLE DEPENSE ADD COLUMN annule_par BIGINT NULL REFERENCES UTILISATEUR(id_utilisateur);
ALTER TABLE DEPENSE ADD COLUMN date_annulation TIMESTAMPTZ NULL;

-- Si statut est NULL, on force ENREGISTREE pour permettre le CHECK
UPDATE DEPENSE SET statut = 'ENREGISTREE' WHERE statut IS NULL;
ALTER TABLE DEPENSE ALTER COLUMN statut SET NOT NULL;

ALTER TABLE DEPENSE ADD CONSTRAINT chk_depense_statut
    CHECK (statut IN ('ENREGISTREE','ANNULEE'));

ALTER TABLE DEPENSE ADD CONSTRAINT chk_depense_motif_annulation
    CHECK ((statut = 'ANNULEE' AND motif_annulation IS NOT NULL) OR statut <> 'ANNULEE');

-- =====================================================
-- ===== V009 : OUVRIER (champs RH critiques) ==========
-- =====================================================

-- Etape 1 : ajouter colonnes en NULLABLE (pour compatibilite donnees)
ALTER TABLE OUVRIER ADD COLUMN cin VARCHAR(20) NULL;
ALTER TABLE OUVRIER ADD COLUMN date_naissance DATE NULL;
ALTER TABLE OUVRIER ADD COLUMN poste VARCHAR(100) NULL;
ALTER TABLE OUVRIER ADD COLUMN type_contrat VARCHAR(20) NOT NULL DEFAULT 'PERMANENT';

-- Etape 2 : remplir CIN et poste si donnees existantes
UPDATE OUVRIER
SET cin = 'TEMP-' || LPAD(id_ouvrier::TEXT, 6, '0')
WHERE cin IS NULL;

UPDATE OUVRIER
SET poste = 'Ouvrier'
WHERE poste IS NULL;

-- Etape 3 : rendre obligatoires
ALTER TABLE OUVRIER ALTER COLUMN cin SET NOT NULL;
ALTER TABLE OUVRIER ALTER COLUMN poste SET NOT NULL;

-- Etape 4 : unicite CIN
ALTER TABLE OUVRIER ADD CONSTRAINT uk_ouvrier_cin UNIQUE (cin);

-- Etape 5 : CHECKs
ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_contrat
    CHECK (type_contrat IN ('JOURNALIER','TEMPORAIRE','PERMANENT'));

ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_categorie
    CHECK (categorie_ouvrier IN ('NORMAL','CABRAN','NAIB'));

ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_statut
    CHECK (statut IN ('ACTIF','INACTIF'));

ALTER TABLE OUVRIER ADD CONSTRAINT chk_ouvrier_age
    CHECK (date_naissance IS NULL OR date_naissance <= CURRENT_DATE - INTERVAL '16 years');

-- =====================================================
-- ===== V010 : SALAIRE + PAIEMENT_SALAIRE =============
-- =====================================================

-- Unicite : un seul salaire par (ouvrier, periode)
ALTER TABLE SALAIRE ADD CONSTRAINT uk_salaire_periode
    UNIQUE (id_ouvrier, periode_debut, periode_fin);

-- Observation sur paiement salaire
ALTER TABLE PAIEMENT_SALAIRE ADD COLUMN observation TEXT NULL;

ALTER TABLE PAIEMENT_SALAIRE ADD CONSTRAINT chk_paiement_salaire_montant
    CHECK (montant_paye > 0);

-- =====================================================
-- ===== V011 : PARAMETRE_SYSTEME ======================
-- =====================================================

ALTER TABLE PARAMETRE_SYSTEME ADD COLUMN date_modification TIMESTAMPTZ NOT NULL DEFAULT NOW();

-- Parametre backup directory
INSERT INTO PARAMETRE_SYSTEME (cle, valeur, description)
VALUES ('BACKUP_DIRECTORY', '~/Orangia/backups/', 'Repertoire des sauvegardes');

-- =====================================================
-- ===== V012 : JOURNAL_ACTION =========================
-- =====================================================

ALTER TABLE JOURNAL_ACTION ADD COLUMN anciennes_valeurs JSONB NULL;
ALTER TABLE JOURNAL_ACTION ADD COLUMN nouvelles_valeurs JSONB NULL;
ALTER TABLE JOURNAL_ACTION ADD COLUMN resultat VARCHAR(20) NULL;
ALTER TABLE JOURNAL_ACTION ADD COLUMN motif TEXT NULL;
ALTER TABLE JOURNAL_ACTION ADD COLUMN identifiant_tente VARCHAR(100) NULL;

-- id_utilisateur devient nullable (echec login avec identifiant inconnu)
ALTER TABLE JOURNAL_ACTION ALTER COLUMN id_utilisateur DROP NOT NULL;

ALTER TABLE JOURNAL_ACTION ADD CONSTRAINT chk_journal_resultat
    CHECK (resultat IS NULL OR resultat IN ('SUCCES','ECHEC'));

ALTER TABLE JOURNAL_ACTION ADD CONSTRAINT chk_journal_user_ou_tente
    CHECK (id_utilisateur IS NOT NULL OR identifiant_tente IS NOT NULL);

-- =====================================================
-- ===== V013 : SAUVEGARDE (table manquante) ===========
-- =====================================================

CREATE TABLE SAUVEGARDE (
    id_sauvegarde BIGSERIAL PRIMARY KEY,
    nom_fichier VARCHAR(255) NOT NULL,
    chemin_fichier TEXT NOT NULL,
    type_sauvegarde VARCHAR(20) NOT NULL,
    etat VARCHAR(20) NOT NULL,
    taille_octets BIGINT,
    date_debut TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    date_fin TIMESTAMPTZ,
    message_erreur TEXT,
    declenchee_par BIGINT NULL REFERENCES UTILISATEUR(id_utilisateur),
    CONSTRAINT chk_sauvegarde_type
        CHECK (type_sauvegarde IN ('AUTOMATIQUE','MANUELLE')),
    CONSTRAINT chk_sauvegarde_etat
        CHECK (etat IN ('EN_COURS','REUSSIE','ECHOUEE'))
);

CREATE INDEX idx_sauvegarde_date ON SAUVEGARDE(date_debut DESC);
CREATE INDEX idx_sauvegarde_etat ON SAUVEGARDE(etat);

-- =====================================================
-- ===== V014 : TENTATIVE_CONNEXION ====================
-- =====================================================

CREATE TABLE TENTATIVE_CONNEXION (
    id_tentative BIGSERIAL PRIMARY KEY,
    identifiant VARCHAR(100) NOT NULL,
    adresse_ip VARCHAR(45),
    user_agent TEXT,
    succes BOOLEAN NOT NULL,
    motif_echec VARCHAR(50),
    date_tentative TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_tentative_identifiant_date
    ON TENTATIVE_CONNEXION(identifiant, date_tentative DESC);

CREATE INDEX idx_tentative_ip_date
    ON TENTATIVE_CONNEXION(adresse_ip, date_tentative DESC);

-- =====================================================
-- ===== V015 : CLIENT =================================
-- =====================================================

ALTER TABLE CLIENT ADD COLUMN notes TEXT NULL;

ALTER TABLE CLIENT ADD CONSTRAINT chk_client_statut
    CHECK (statut IN ('ACTIF','INACTIF'));

ALTER TABLE CLIENT ADD CONSTRAINT chk_client_email
    CHECK (email IS NULL OR email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$');

-- =====================================================
-- ===== V016 : CHECKs enum (toutes les tables) ========
-- =====================================================

ALTER TABLE ROLE ADD CONSTRAINT chk_role_nom
    CHECK (nom_role IN ('ADMINISTRATEUR','RESPONSABLE','RH','COMPTABLE'));

ALTER TABLE FERME ADD CONSTRAINT chk_ferme_statut
    CHECK (statut IN ('ACTIVE','INACTIVE'));

ALTER TABLE PARCELLE ADD CONSTRAINT chk_parcelle_statut
    CHECK (statut IN ('ACTIVE','INACTIVE'));

ALTER TABLE PRESENCE ADD CONSTRAINT chk_presence_statut
    CHECK (statut_presence IN ('PRESENT','ABSENT','RETARD','PARTIEL','CONGE'));

ALTER TABLE DEMANDE_CORRECTION ADD CONSTRAINT chk_correction_statut
    CHECK (statut IN ('EN_ATTENTE','ACCEPTEE','REFUSEE'));

ALTER TABLE TARIF_OUVRIER ADD CONSTRAINT chk_tarif_mode
    CHECK (mode_remuneration IN ('HORAIRE','JOURNALIER','MENSUEL'));

ALTER TABLE DEPENSE ADD CONSTRAINT chk_depense_categorie
    CHECK (categorie IS NULL OR categorie IN (
        'MAIN_OEUVRE','MATERIEL','CARBURANT','ENTRETIEN',
        'IRRIGATION','ENGRAIS','ELECTRICITE','AUTRES'
    ));

-- =====================================================
-- ===== V017 : INDEX DOCUMENT polymorphe ==============
-- =====================================================

CREATE INDEX idx_document_operation
    ON DOCUMENT(type_operation, id_operation);

ALTER TABLE DOCUMENT ADD CONSTRAINT chk_document_type_operation
    CHECK (type_operation IS NULL OR type_operation IN (
        'EXPEDITION','FICHE_PRESENCE','DEMANDE_CORRECTION',
        'DEMANDE_DEPENSE','DEPENSE','PAIEMENT_EXPEDITION',
        'PAIEMENT_SALAIRE','CIN_OUVRIER','CONTRAT_OUVRIER',
        'PHOTO_PROFIL','RAPPORT_GENERE'
    ));

ALTER TABLE DOCUMENT ADD CONSTRAINT chk_document_extension
    CHECK (extension IS NULL OR extension IN ('pdf','png','jpg','jpeg','csv'));

-- =====================================================
-- FIN DES MIGRATIONS V001 → V017
-- =====================================================

COMMIT;