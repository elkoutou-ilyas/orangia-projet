-- Audit restoration attempts separately from backup files.
-- This migration is intentionally not executed by this code change.
CREATE TABLE IF NOT EXISTS RESTAURATION_SAUVEGARDE (
    id_restauration BIGSERIAL PRIMARY KEY,
    id_sauvegarde BIGINT NOT NULL REFERENCES SAUVEGARDE(id_sauvegarde),
    id_utilisateur BIGINT NOT NULL REFERENCES UTILISATEUR(id_utilisateur),
    etat VARCHAR(20) NOT NULL,
    date_debut TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    date_fin TIMESTAMPTZ,
    message_erreur TEXT,
    CONSTRAINT chk_restauration_etat CHECK (etat IN ('EN_COURS','REUSSIE','ECHOUEE'))
);
CREATE INDEX IF NOT EXISTS idx_restauration_date ON RESTAURATION_SAUVEGARDE(date_debut DESC);
