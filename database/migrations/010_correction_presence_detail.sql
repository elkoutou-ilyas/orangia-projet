-- Extend correction requests with the values RH may apply to a presence.
-- This migration is intentionally not executed by this code change.
ALTER TABLE DEMANDE_CORRECTION
    ADD COLUMN IF NOT EXISTS statut_presence_demande VARCHAR(20),
    ADD COLUMN IF NOT EXISTS heure_arrivee_demandee TIME,
    ADD COLUMN IF NOT EXISTS heure_depart_demandee TIME,
    ADD COLUMN IF NOT EXISTS statut_presence_initial VARCHAR(20),
    ADD COLUMN IF NOT EXISTS heure_arrivee_initiale TIME,
    ADD COLUMN IF NOT EXISTS heure_depart_initiale TIME;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_correction_statut_presence_demande'
    ) THEN
        ALTER TABLE DEMANDE_CORRECTION
            ADD CONSTRAINT chk_correction_statut_presence_demande
            CHECK (statut_presence_demande IS NULL OR statut_presence_demande IN
                ('PRESENT','ABSENT','RETARD','PARTIEL','CONGE'));
    END IF;
END $$;
